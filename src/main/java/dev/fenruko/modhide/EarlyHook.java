package dev.fenruko.modhide;

import net.fabricmc.loader.api.LanguageAdapter;
import net.fabricmc.loader.api.LanguageAdapterException;
import net.fabricmc.loader.api.ModContainer;

/**
 * Not a real language adapter. Fabric Loader instantiates language adapters before mixins are set up and before any
 * entrypoint (including {@code preLaunch}) runs, which makes this the earliest point where a mod can run code.
 */
public final class EarlyHook implements LanguageAdapter {
	public EarlyHook() {
		try {
			ModHide.initEarly();
		} catch (Throwable t) {
			ModHide.reportProblem("startup", t); // never prevent the game from starting
		}
	}

	@Override
	public <T> T create(ModContainer mod, String value, Class<T> type) throws LanguageAdapterException {
		throw new LanguageAdapterException("Not usable for entrypoints");
	}
}
