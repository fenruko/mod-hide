package dev.fenruko.modhide;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Properties;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * User settings, stored in {@code config/modhide.properties}.
 *
 * <p>Uses {@link Properties} because it is read before the game's libraries (such as Gson) are on the class path.
 */
public final class HideConfig {
	public static final String DEFAULT_PHRASE = "modhide";
	public static final int MIN_PHRASE_LENGTH = 3;

	public boolean hideSelf = true;
	public boolean hideFromLog = true;
	public boolean hideFromModList = true;
	public boolean hideFromServers = true;
	public String unlockPhrase = DEFAULT_PHRASE;
	/** Ids of the mods picked by the user. Does not include this mod, see {@link #hideSelf}. */
	public final Set<String> hiddenMods = new TreeSet<>();

	public static HideConfig load(Path file) throws IOException {
		HideConfig config = new HideConfig();
		if (!Files.exists(file)) return config;

		Properties properties = new Properties();
		try (Reader reader = Files.newBufferedReader(file)) {
			properties.load(reader);
		}

		config.hideSelf = flag(properties, "hideSelf");
		config.hideFromLog = flag(properties, "hideFromLog");
		config.hideFromModList = flag(properties, "hideFromModList");
		config.hideFromServers = flag(properties, "hideFromServers");
		config.setUnlockPhrase(properties.getProperty("unlockPhrase", DEFAULT_PHRASE));
		config.hiddenMods.addAll(Stream.of(properties.getProperty("hiddenMods", "").split(","))
				.map(String::trim).filter(id -> !id.isEmpty()).collect(Collectors.toSet()));
		return config;
	}

	public void save(Path file) throws IOException {
		Properties properties = new Properties();
		properties.setProperty("hideSelf", Boolean.toString(hideSelf));
		properties.setProperty("hideFromLog", Boolean.toString(hideFromLog));
		properties.setProperty("hideFromModList", Boolean.toString(hideFromModList));
		properties.setProperty("hideFromServers", Boolean.toString(hideFromServers));
		properties.setProperty("unlockPhrase", unlockPhrase);
		properties.setProperty("hiddenMods", String.join(",", hiddenMods));

		Files.createDirectories(file.toAbsolutePath().getParent());
		Path temp = file.resolveSibling(file.getFileName() + ".tmp");
		try (Writer writer = Files.newBufferedWriter(temp)) {
			properties.store(writer, null);
		}
		Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING);
	}

	/** Ignores phrases that are so short that they would trigger during a normal search. */
	public boolean setUnlockPhrase(String phrase) {
		String trimmed = phrase.trim();
		if (trimmed.length() < MIN_PHRASE_LENGTH) return false;
		unlockPhrase = trimmed;
		return true;
	}

	private static boolean flag(Properties properties, String key) {
		return !"false".equalsIgnoreCase(properties.getProperty(key, "true").trim());
	}
}
