package dev.fenruko.modhide.gui;

import java.util.List;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.ContainerObjectSelectionList;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.narration.NarratableEntry;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

import dev.fenruko.modhide.ModHide;

/** One row per mod, with a button that switches between hidden and visible. Tapping anywhere on the row works as well. */
final class ModToggleList extends ContainerObjectSelectionList<ModToggleList.Row> {
	private static final int ROW_HEIGHT = 28;
	private static final int SCROLL_BAR_SPACE = 12;

	private final int contentWidth;

	ModToggleList(Minecraft minecraft, int width, int height, int y, int contentWidth) {
		super(minecraft, width, height, y, ROW_HEIGHT);
		this.contentWidth = contentWidth;
	}

	@Override
	public int getRowWidth() {
		return this.contentWidth - SCROLL_BAR_SPACE;
	}

	static final class Row extends ContainerObjectSelectionList.Entry<Row> {
		private static final int BUTTON_WIDTH = 70;
		private static final int WHITE = 0xFFFFFFFF;
		private static final int GRAY = 0xFF888888;

		private final HideScreen screen;
		private final Font font;
		private final ModFolder.Entry mod;
		private final Button button;

		Row(HideScreen screen, Font font, ModFolder.Entry mod) {
			this.screen = screen;
			this.font = font;
			this.mod = mod;
			this.button = Button.builder(stateText(), pressed -> toggle()).size(BUTTON_WIDTH, 20)
					.createNarration(message -> Component.literal(mod.name() + ": ").append(message.get())).build();
		}

		private void toggle() {
			this.screen.toggle(this.mod);
			this.button.setMessage(stateText());
		}

		private Component stateText() {
			return ModHide.config().hiddenMods.contains(this.mod.id())
					? Component.translatable("modhide.hidden").withStyle(ChatFormatting.RED)
					: Component.translatable("modhide.visible").withStyle(ChatFormatting.GREEN);
		}

		@Override
		public void extractContent(GuiGraphicsExtractor graphics, int mouseX, int mouseY, boolean hovered, float partialTick) {
			int textWidth = getContentWidth() - BUTTON_WIDTH - 8;
			int textY = getContentYMiddle() - this.font.lineHeight;
			graphics.text(this.font, this.font.plainSubstrByWidth(this.mod.name(), textWidth), getContentX(), textY, WHITE);
			graphics.text(this.font, this.font.plainSubstrByWidth(this.mod.fileName(), textWidth), getContentX(), textY + this.font.lineHeight + 1, GRAY);

			this.button.setPosition(getContentRight() - BUTTON_WIDTH, getContentYMiddle() - this.button.getHeight() / 2);
			this.button.extractRenderState(graphics, mouseX, mouseY, partialTick);
		}

		@Override
		public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
			if (super.mouseClicked(event, doubleClick)) return true;
			if (event.button() != InputConstants.MOUSE_BUTTON_LEFT) return false;
			this.button.playDownSound(Minecraft.getInstance().getSoundManager());
			toggle();
			return true;
		}

		@Override
		public List<? extends GuiEventListener> children() {
			return List.of(this.button);
		}

		@Override
		public List<? extends NarratableEntry> narratables() {
			return List.of(this.button);
		}
	}
}
