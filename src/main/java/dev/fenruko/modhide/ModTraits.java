package dev.fenruko.modhide;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Stream;

import net.fabricmc.loader.api.ModContainer;
import net.fabricmc.loader.api.metadata.CustomValue;
import net.fabricmc.loader.api.metadata.ModMetadata;
import net.fabricmc.loader.api.metadata.ModOrigin;

/**
 * Everything that can give a mod away.
 *
 * @param names      ids and display name
 * @param files      jar name and mixin config names
 * @param namespaces resource namespaces, which mods also use for their network channels
 * @param protocols  ids under which Fabric API reports the mod's version to servers
 * @param packages   Java packages that contain classes
 */
record ModTraits(Set<String> names, Set<String> files, Set<String> namespaces, Set<String> protocols, Set<String> packages) {
	/** Libraries that mods commonly bundle without relocating. Seeing them says nothing about the mod. */
	private static final List<String> SHARED_PACKAGES = List.of("java.", "javax.", "jdk.", "net.minecraft.", "com.mojang.",
			"net.fabricmc.loader.", "net.fabricmc.api.", "org.spongepowered.", "com.llamalad7.", "org.objectweb.", "org.slf4j.",
			"org.apache.", "com.google.", "org.joml.", "org.lwjgl.", "it.unimi.", "io.netty.", "kotlin.", "kotlinx.", "scala.",
			"org.json.", "gnu.", "okhttp3.", "okio.", "org.yaml.", "com.electronwill.", "org.jetbrains.", "org.intellij.",
			"org.jspecify.");
	private static final Set<String> SHARED_NAMESPACES = Set.of("minecraft", "c", "fabric", "realms", "java");

	private static final Map<String, ModTraits> CACHE = new ConcurrentHashMap<>();

	static ModTraits of(ModContainer mod) {
		return CACHE.computeIfAbsent(mod.getMetadata().getId(), id -> scan(mod));
	}

	private static ModTraits scan(ModContainer mod) {
		ModMetadata metadata = mod.getMetadata();
		ModTraits traits = new ModTraits(new HashSet<>(), new HashSet<>(), new HashSet<>(), new HashSet<>(), new HashSet<>());
		traits.names.add(metadata.getId());
		traits.names.addAll(metadata.getProvides());
		traits.names.add(metadata.getName());
		traits.namespaces.add(metadata.getId());
		traits.namespaces.addAll(metadata.getProvides());

		// Fabric API puts all of its channels in namespaces that do not match any of its module ids. All of them have to be
		// hidden together, because a server waits for the answer if a channel is announced.
		if (metadata.getId().equals("fabric-api")) traits.namespaces.addAll(List.of("fabric", "c"));

		if (mod.getOrigin().getKind() == ModOrigin.Kind.PATH) {
			for (Path path : mod.getOrigin().getPaths()) traits.files.add(path.getFileName().toString());
		}

		traits.protocols.add("mod:" + metadata.getId());
		CustomValue protocol = metadata.getCustomValue("fabric:mod_protocol_v1");
		if (protocol != null) traits.addProtocols(protocol);

		for (Path root : mod.getRootPaths()) {
			try {
				traits.scanRoot(root);
			} catch (IOException | UncheckedIOException e) {
				ModHide.reportProblem("scan " + metadata.getId(), e);
			}
		}

		return traits;
	}

	private void addProtocols(CustomValue definition) {
		if (definition.getType() == CustomValue.CvType.ARRAY) {
			definition.getAsArray().forEach(this::addProtocols);
		} else if (definition.getType() == CustomValue.CvType.OBJECT) {
			CustomValue id = definition.getAsObject().get("id");
			if (id != null && id.getType() == CustomValue.CvType.STRING) protocols.add(id.getAsString());
		}
	}

	private void scanRoot(Path root) throws IOException {
		for (String folder : List.of("assets", "data")) {
			Path directory = root.resolve(folder);
			if (!Files.isDirectory(directory)) continue;

			try (Stream<Path> children = Files.list(directory)) {
				children.filter(Files::isDirectory).map(ModTraits::name).filter(ns -> !SHARED_NAMESPACES.contains(ns)).forEach(namespaces::add);
			}
		}

		try (Stream<Path> children = Files.list(root)) {
			children.map(ModTraits::name).filter(ModTraits::isLoggedFile).forEach(files::add);
		}

		try (Stream<Path> all = Files.walk(root)) {
			all.filter(path -> path.toString().endsWith(".class") && path.getParent() != null)
					.map(path -> root.relativize(path.getParent()).toString().replace('\\', '/').replace('/', '.'))
					.distinct()
					.filter(name -> !name.isEmpty() && !name.startsWith("META-INF") && SHARED_PACKAGES.stream().noneMatch((name + ".")::startsWith))
					.forEach(packages::add);
		}
	}

	private static String name(Path path) {
		String name = path.getFileName().toString();
		return name.endsWith("/") ? name.substring(0, name.length() - 1) : name; // zip file systems keep the slash
	}

	private static boolean isLoggedFile(String name) {
		String lower = name.toLowerCase(Locale.ROOT);
		return lower.endsWith(".json") && (lower.contains("mixin") || lower.contains("refmap"))
				|| lower.endsWith(".accesswidener") || lower.endsWith(".classtweaker");
	}
}
