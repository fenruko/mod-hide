package dev.fenruko.modhide;

import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.Set;

import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ModContainer;

/** An immutable snapshot of what has to be hidden where. */
public record HideRules(boolean log, boolean modList, boolean servers, Set<String> modIds, Set<String> namespaces,
		Set<String> protocols, Set<String> packages, TextMatcher text) {
	public static final HideRules NONE = new HideRules(false, false, false, Set.of(), Set.of(), Set.of(), Set.of(),
			new TextMatcher(Set.of(), Set.of(), Set.of(), Set.of()));

	static HideRules create(HideConfig config) {
		Set<String> selected = new HashSet<>(config.hiddenMods);
		if (config.hideSelf) selected.add(ModHide.MOD_ID);
		if (selected.isEmpty()) return NONE;

		Set<String> hidden = BundledMods.expand(selected);
		Set<String> names = new LinkedHashSet<>(hidden);
		Set<String> files = new HashSet<>();
		Set<String> namespaces = new HashSet<>(hidden);
		Set<String> protocols = new HashSet<>();
		Set<String> packages = new HashSet<>();
		Set<String> visibleNames = new HashSet<>();

		for (ModContainer mod : FabricLoader.getInstance().getAllMods()) {
			String id = mod.getMetadata().getId();

			if (hidden.contains(id)) {
				ModTraits traits = ModTraits.of(mod);
				names.addAll(traits.names());
				files.addAll(traits.files());
				namespaces.addAll(traits.namespaces());
				protocols.addAll(traits.protocols());
				packages.addAll(traits.packages());
			} else {
				visibleNames.add(id);
				visibleNames.add(mod.getMetadata().getName());
			}
		}

		namespaces.removeAll(visibleNames);
		return new HideRules(config.hideFromLog, config.hideFromModList, config.hideFromServers, Set.copyOf(hidden),
				Set.copyOf(namespaces), Set.copyOf(protocols), Set.copyOf(packages), new TextMatcher(names, files, packages, visibleNames));
	}

	public boolean hidesMod(String id) {
		return modIds.contains(id);
	}

	/** Whether the class was shipped by a hidden mod. */
	public boolean hidesClass(Class<?> type) {
		return packages.contains(type.getPackageName());
	}
}
