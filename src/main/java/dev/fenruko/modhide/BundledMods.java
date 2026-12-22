package dev.fenruko.modhide;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ModContainer;
import net.fabricmc.loader.impl.lib.gson.JsonReader; // the game's Gson is not available yet when this runs

/** Works out which bundled mods are only present because of hidden mods. */
final class BundledMods {
	private static final String METADATA = "fabric.mod.json";
	private static final Map<String, Set<String>> CACHE = new ConcurrentHashMap<>();

	private BundledMods() { }

	/** Returns the selected mods plus everything that only they bundle. */
	static Set<String> expand(Set<String> selected) {
		Set<String> hidden = new HashSet<>(selected);

		for (ModContainer mod : FabricLoader.getInstance().getAllMods()) {
			if (isInside(mod, selected)) hidden.add(mod.getMetadata().getId());
		}

		if (hidden.size() == selected.size()) return hidden;

		// Fabric Loader only knows one parent per mod, but a library can be bundled by a visible mod, too.
		Deque<ModContainer> queue = new ArrayDeque<>();
		Set<String> visible = new HashSet<>();

		for (ModContainer mod : FabricLoader.getInstance().getAllMods()) {
			if (!hidden.contains(mod.getMetadata().getId())) queue.add(mod);
		}

		while (!queue.isEmpty()) {
			ModContainer mod = queue.remove();
			if (!visible.add(mod.getMetadata().getId())) continue;

			for (String bundled : bundledBy(mod)) {
				if (selected.contains(bundled)) continue;
				hidden.remove(bundled);
				FabricLoader.getInstance().getModContainer(bundled).ifPresent(queue::add);
			}
		}

		return hidden;
	}

	private static boolean isInside(ModContainer mod, Set<String> selected) {
		for (Optional<ModContainer> parent = mod.getContainingMod(); parent.isPresent(); parent = parent.get().getContainingMod()) {
			if (selected.contains(parent.get().getMetadata().getId())) return true;
		}

		return false;
	}

	private static Set<String> bundledBy(ModContainer mod) {
		return CACHE.computeIfAbsent(mod.getMetadata().getId(), id -> {
			Set<String> ids = new HashSet<>();

			try {
				Optional<Path> metadata = mod.findPath(METADATA);
				if (metadata.isEmpty()) return ids;

				try (InputStream in = Files.newInputStream(metadata.get())) {
					for (String jar : readMetadata(in).jars) {
						Optional<Path> path = mod.findPath(jar);
						if (path.isPresent()) readId(path.get()).ifPresent(ids::add);
					}
				}
			} catch (IOException | RuntimeException e) {
				ModHide.reportProblem("bundled mods of " + id, e);
			}

			return ids;
		});
	}

	private static Optional<String> readId(Path jar) throws IOException {
		try (ZipInputStream zip = new ZipInputStream(Files.newInputStream(jar))) {
			for (ZipEntry entry = zip.getNextEntry(); entry != null; entry = zip.getNextEntry()) {
				if (entry.getName().equals(METADATA)) return Optional.ofNullable(readMetadata(zip).id);
			}
		}

		return Optional.empty();
	}

	private static final class Metadata {
		String id;
		final List<String> jars = new ArrayList<>();
	}

	private static Metadata readMetadata(InputStream in) throws IOException {
		Metadata metadata = new Metadata();
		JsonReader reader = new JsonReader(new InputStreamReader(in, StandardCharsets.UTF_8));
		reader.beginObject();

		while (reader.hasNext()) {
			switch (reader.nextName()) {
			case "id" -> metadata.id = reader.nextString();
			case "jars" -> {
				reader.beginArray();

				while (reader.hasNext()) {
					reader.beginObject();

					while (reader.hasNext()) {
						if (reader.nextName().equals("file")) metadata.jars.add(reader.nextString());
						else reader.skipValue();
					}

					reader.endObject();
				}

				reader.endArray();
			}
			default -> reader.skipValue();
			}
		}

		return metadata;
	}
}
