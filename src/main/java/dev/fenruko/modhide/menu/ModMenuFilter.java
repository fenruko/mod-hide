package dev.fenruko.modhide.menu;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

import com.google.common.collect.ImmutableListMultimap;
import com.google.common.collect.ListMultimap;
import com.terraformersmc.modmenu.ModMenu;
import com.terraformersmc.modmenu.util.mod.Mod;
import com.terraformersmc.modmenu.util.mod.fabric.FabricDummyParentMod;

import dev.fenruko.modhide.HideRules;
import dev.fenruko.modhide.ModHide;

/** Takes hidden mods out of Mod Menu's data, which feeds its list, its search and all of its mod counts. */
public final class ModMenuFilter {
	private static Map<String, Mod> allMods = Map.of();
	private static Map<String, Mod> allRootMods = Map.of();
	private static ListMultimap<Mod, Mod> allChildren = ImmutableListMultimap.of();

	private ModMenuFilter() { }

	/** Remembers what Mod Menu has found, so that mods can be unhidden again. */
	public static synchronized void capture() {
		allMods = Map.copyOf(ModMenu.MODS);
		allRootMods = Map.copyOf(ModMenu.ROOT_MODS);
		allChildren = ImmutableListMultimap.copyOf(ModMenu.PARENT_MAP);
		apply();
	}

	/** Brings Mod Menu in line with the current rules. */
	public static synchronized void apply() {
		HideRules rules = ModHide.rules();
		Predicate<Mod> visible = mod -> !rules.modList() || !rules.hidesMod(mod.getId()) && !isEmptyGroup(mod, rules);

		Map<String, Mod> rootMods = new HashMap<>(allRootMods);
		ModMenu.PARENT_MAP.clear();

		for (Map.Entry<Mod, Mod> entry : allChildren.entries()) {
			Mod parent = entry.getKey();
			Mod child = entry.getValue();
			if (!visible.test(child)) continue;

			if (visible.test(parent)) ModMenu.PARENT_MAP.put(parent, child);
			else rootMods.put(child.getId(), child); // must not disappear together with its hidden parent
		}

		replace(ModMenu.MODS, allMods, visible);
		replace(ModMenu.ROOT_MODS, rootMods, visible);
		ModMenu.clearModCountCache();
	}

	private static void replace(Map<String, Mod> target, Map<String, Mod> source, Predicate<Mod> visible) {
		target.clear();
		source.forEach((id, mod) -> {
			if (visible.test(mod)) target.put(id, mod);
		});
	}

	/** Mod Menu invents parent entries for mods that belong together. They must not outlive their last visible member. */
	private static boolean isEmptyGroup(Mod mod, HideRules rules) {
		if (!(mod instanceof FabricDummyParentMod)) return false;
		List<Mod> members = allChildren.get(mod);
		return members.stream().allMatch(member -> rules.hidesMod(member.getId()));
	}
}
