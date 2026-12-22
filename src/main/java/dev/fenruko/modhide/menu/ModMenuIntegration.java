package dev.fenruko.modhide.menu;

import com.terraformersmc.modmenu.api.ConfigScreenFactory;
import com.terraformersmc.modmenu.api.ModMenuApi;

import dev.fenruko.modhide.gui.HideScreen;

/** Provides the regular configure button. Only reachable while this mod does not hide itself. */
public final class ModMenuIntegration implements ModMenuApi {
	@Override
	public ConfigScreenFactory<?> getModConfigScreenFactory() {
		return HideScreen::new;
	}
}
