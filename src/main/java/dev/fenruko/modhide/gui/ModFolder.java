package dev.fenruko.modhide.gui;

import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import net.fabricmc.loader.api.FabricLoader;
import org.jspecify.annotations.Nullable;

import dev.fenruko.modhide.ModHide;

/** The mods a user can choose from: the Fabric mods in the mods folder. */
final class ModFolder {
	private ModFolder() { }

	record Entry(String id, String name, String fileName) { }

	static List<Entry> list() {
		List<Entry> entries = new ArrayList<>();

		try (Stream<Path> files = Files.list(path())) {
			for (Path file : files.filter(file -> file.getFileName().toString().endsWith(".jar")).toList()) {
				Entry entry = read(file);
				if (entry != null && !entry.id.equals(ModHide.MOD_ID)) entries.add(entry);
			}
		} catch (IOException e) {
			ModHide.reportProblem("mods folder", e);
		}

		entries.sort(Comparator.comparing(Entry::name, String.CASE_INSENSITIVE_ORDER));
		return entries;
	}

	private static Path path() {
		String custom = System.getProperty("fabric.modsFolder");
		return custom != null ? Path.of(custom) : FabricLoader.getInstance().getGameDir().resolve("mods");
	}

	/** Returns null if the file is not a Fabric mod. */
	private static @Nullable Entry read(Path file) {
		try (ZipFile zip = new ZipFile(file.toFile())) {
			ZipEntry metadata = zip.getEntry("fabric.mod.json");
			if (metadata == null) return null;

			try (Reader reader = new InputStreamReader(zip.getInputStream(metadata), StandardCharsets.UTF_8)) {
				JsonObject json = JsonParser.parseReader(reader).getAsJsonObject();
				String id = json.get("id").getAsString();
				String name = json.has("name") ? json.get("name").getAsString() : id;
				return new Entry(id, name, file.getFileName().toString());
			}
		} catch (IOException | JsonParseException | IllegalStateException | NullPointerException e) {
			return null; // Fabric Loader ignores or rejects such files as well
		}
	}
}
