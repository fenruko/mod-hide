package dev.fenruko.modhide.gui;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.BooleanSupplier;

import com.terraformersmc.modmenu.gui.ModsScreen;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;

import dev.fenruko.modhide.HideConfig;
import dev.fenruko.modhide.ModHide;
import dev.fenruko.modhide.log.LogGuard;
import dev.fenruko.modhide.menu.ModMenuFilter;
import dev.fenruko.modhide.mixin.ModsScreenAccessor;

/** Settings: where to hide, and which mods from the mods folder to hide. Every tap is saved and applied right away. */
public final class HideScreen extends Screen {
	private static final int MARGIN = 10;
	private static final int GAP = 4;
	private static final int MAX_WIDTH = 420;
	private static final int BUTTON_HEIGHT = 20;
	private static final int FIELDS_Y = 60;
	private static final int LIST_Y = 86;
	private static final int GRAY = 0xFFAAAAAA;
	private static final int WHITE = 0xFFFFFFFF;
	private static final int RED = 0xFFFF5555;

	private final @Nullable Screen parent;
	private final List<ModFolder.Entry> mods = ModFolder.list();
	private String filter = "";
	private @Nullable ModToggleList list;

	public HideScreen(@Nullable Screen parent) {
		super(Component.translatable("modhide.title"));
		this.parent = parent;
	}

	@Override
	protected void init() {
		HideConfig config = ModHide.config();
		int contentWidth = Math.min(this.width - 2 * MARGIN, MAX_WIDTH);
		int left = (this.width - contentWidth) / 2;

		int quarter = (contentWidth - 3 * GAP) / 4;
		addToggle(left, quarter, "self", () -> config.hideSelf, () -> config.hideSelf = !config.hideSelf);
		addToggle(left + (quarter + GAP), quarter, "log", () -> config.hideFromLog, () -> config.hideFromLog = !config.hideFromLog);
		addToggle(left + 2 * (quarter + GAP), quarter, "list", () -> config.hideFromModList, () -> config.hideFromModList = !config.hideFromModList);
		addToggle(left + 3 * (quarter + GAP), quarter, "servers", () -> config.hideFromServers, () -> config.hideFromServers = !config.hideFromServers);

		int half = (contentWidth - GAP) / 2;
		EditBox search = new EditBox(this.font, left, FIELDS_Y, half, BUTTON_HEIGHT, Component.translatable("modhide.search"));
		search.setHint(Component.translatable("modhide.search").withStyle(ChatFormatting.DARK_GRAY));
		search.setValue(this.filter);
		search.setResponder(text -> {
			this.filter = text;
			refreshList();
		});
		addRenderableWidget(search);

		EditBox phrase = new EditBox(this.font, left + half + GAP, FIELDS_Y, half, BUTTON_HEIGHT, Component.translatable("modhide.phrase"));
		phrase.setMaxLength(64);
		phrase.setValue(config.unlockPhrase);
		phrase.setTooltip(Tooltip.create(Component.translatable("modhide.phrase.tooltip")));
		phrase.setResponder(text -> phrase.setTextColor(config.setUnlockPhrase(text) ? WHITE : RED));
		addRenderableWidget(phrase);

		int footerY = this.height - BUTTON_HEIGHT - 6;
		this.list = new ModToggleList(this.minecraft, this.width, footerY - 16 - LIST_Y, LIST_Y, contentWidth);
		addRenderableWidget(this.list);
		refreshList();

		int third = (contentWidth - 2 * GAP) / 3;
		addRenderableWidget(Button.builder(Component.translatable("modhide.hideAll"), button -> setAll(true))
				.bounds(left, footerY, third, BUTTON_HEIGHT).tooltip(Tooltip.create(Component.translatable("modhide.hideAll.tooltip"))).build());
		addRenderableWidget(Button.builder(Component.translatable("modhide.showAll"), button -> setAll(false))
				.bounds(left + third + GAP, footerY, third, BUTTON_HEIGHT).build());
		addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, button -> onClose())
				.bounds(left + 2 * (third + GAP), footerY, third, BUTTON_HEIGHT).build());
	}

	private void addToggle(int x, int width, String key, BooleanSupplier state, Runnable toggle) {
		addRenderableWidget(Button.builder(toggleText(key, state), button -> {
			toggle.run();
			apply();
			button.setMessage(toggleText(key, state));
		}).bounds(x, 22, width, BUTTON_HEIGHT).tooltip(Tooltip.create(Component.translatable("modhide.toggle." + key + ".tooltip"))).build());
	}

	private static Component toggleText(String key, BooleanSupplier state) {
		return CommonComponents.optionStatus(Component.translatable("modhide.toggle." + key), state.getAsBoolean());
	}

	private void setAll(boolean hidden) {
		for (ModFolder.Entry mod : visibleEntries()) {
			if (hidden) ModHide.config().hiddenMods.add(mod.id());
			else ModHide.config().hiddenMods.remove(mod.id());
		}

		apply();
		refreshList();
	}

	void toggle(ModFolder.Entry mod) {
		if (!ModHide.config().hiddenMods.remove(mod.id())) ModHide.config().hiddenMods.add(mod.id());
		apply();
	}

	private static void apply() {
		ModHide.saveAndApply();
		ModMenuFilter.apply();
	}

	/** The mods that match the search. "Hide all" and "Show all" only affect these. */
	private List<ModFolder.Entry> visibleEntries() {
		String wanted = this.filter.trim().toLowerCase(Locale.ROOT);
		return this.mods.stream().filter(mod -> (mod.name() + "\n" + mod.id() + "\n" + mod.fileName()).toLowerCase(Locale.ROOT).contains(wanted)).toList();
	}

	private void refreshList() {
		if (this.list == null) return;
		List<ModToggleList.Row> rows = new ArrayList<>();
		for (ModFolder.Entry mod : visibleEntries()) rows.add(new ModToggleList.Row(this, this.font, mod));
		this.list.replaceEntries(rows);
		this.list.setScrollAmount(0);
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
		super.extractRenderState(graphics, mouseX, mouseY, partialTick);
		graphics.centeredText(this.font, this.title, this.width / 2, 8, WHITE);

		int contentWidth = Math.min(this.width - 2 * MARGIN, MAX_WIDTH);
		int left = (this.width - contentWidth) / 2;
		graphics.text(this.font, Component.translatable("modhide.mods"), left, FIELDS_Y - 11, GRAY);
		graphics.text(this.font, Component.translatable("modhide.phrase"), left + (contentWidth - GAP) / 2 + GAP, FIELDS_Y - 11, GRAY);

		int statusY = this.height - BUTTON_HEIGHT - 18;
		List<String> problems = List.copyOf(ModHide.problems());

		if (problems.isEmpty()) {
			long hidden = this.mods.stream().filter(mod -> ModHide.config().hiddenMods.contains(mod.id())).count();
			graphics.centeredText(this.font, Component.translatable("modhide.status", hidden, this.mods.size()), this.width / 2, statusY, GRAY);
		} else {
			String problem = this.font.plainSubstrByWidth(problems.getFirst(), contentWidth);
			graphics.centeredText(this.font, problem, this.width / 2, statusY, RED);
		}
	}

	@Override
	public void onClose() {
		// Mod Menu keeps showing the details of the last selected mod even if that mod is gone, so start with a new screen.
		Screen next = this.parent instanceof ModsScreen modsScreen
				? new ModsScreen(((ModsScreenAccessor) modsScreen).modhide$previousScreen()) : this.parent;
		this.minecraft.gui.setScreen(next);
	}

	@Override
	public void removed() {
		apply(); // the unlock phrase is not saved while typing
		LogGuard.scrubFiles(); // clean up what was logged about newly hidden mods
	}
}
