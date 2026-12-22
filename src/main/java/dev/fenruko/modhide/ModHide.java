package dev.fenruko.modhide;

import java.io.IOException;
import java.nio.file.Path;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import net.fabricmc.loader.api.FabricLoader;

import dev.fenruko.modhide.log.LogGuard;

/** Holds the active settings and the rules derived from them. */
public final class ModHide {
	public static final String MOD_ID = "modhide";

	private static volatile HideConfig config = new HideConfig();
	private static volatile HideRules rules = HideRules.NONE;
	/** Problems by area. Shown on the settings screen, because writing them to the log would defeat the purpose. */
	private static final Map<String, String> PROBLEMS = new LinkedHashMap<>();

	private ModHide() { }

	/** Runs as the first mod code in the process, right after Fabric Loader has printed the mod list. */
	static void initEarly() {
		try {
			config = HideConfig.load(configFile());
		} catch (IOException | IllegalArgumentException e) {
			reportProblem("config", e);
		}

		rules = HideRules.create(config);
		LogGuard.install();
		LogGuard.scrubFiles();
	}

	public static HideConfig config() {
		return config;
	}

	public static HideRules rules() {
		return rules;
	}

	/** Saves the settings and makes them take effect immediately. */
	public static void saveAndApply() {
		try {
			config.save(configFile());
			clearProblem("config");
		} catch (IOException e) {
			reportProblem("config", e);
		}

		rules = HideRules.create(config);
	}

	private static Path configFile() {
		return FabricLoader.getInstance().getConfigDir().resolve(MOD_ID + ".properties");
	}

	public static void reportProblem(String area, Throwable problem) {
		synchronized (PROBLEMS) {
			PROBLEMS.put(area, area + ": " + problem);
		}
	}

	public static void clearProblem(String area) {
		synchronized (PROBLEMS) {
			PROBLEMS.remove(area);
		}
	}

	public static Collection<String> problems() {
		synchronized (PROBLEMS) {
			return List.copyOf(PROBLEMS.values());
		}
	}
}
