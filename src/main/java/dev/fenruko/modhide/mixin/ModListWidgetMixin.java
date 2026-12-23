package dev.fenruko.modhide.mixin;

import com.terraformersmc.modmenu.gui.ModsScreen;
import com.terraformersmc.modmenu.gui.widget.ModListWidget;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import dev.fenruko.modhide.ModHide;
import dev.fenruko.modhide.gui.HideScreen;

@Mixin(ModListWidget.class)
abstract class ModListWidgetMixin {
	@Shadow
	@Final
	private ModsScreen parent;

	/** The way in while this mod is hidden: type the unlock phrase into Mod Menu's search box. */
	@Inject(method = "filter(Ljava/lang/String;ZZ)V", at = @At("HEAD"))
	private void modhide$openSettings(String searchTerm, boolean refresh, boolean reposition, CallbackInfo ci) {
		if (searchTerm.trim().equalsIgnoreCase(ModHide.config().unlockPhrase)) {
			// Later, because the search box is still processing the key press.
			Minecraft minecraft = Minecraft.getInstance();
			minecraft.schedule(() -> minecraft.gui.setScreen(new HideScreen(parent)));
		}
	}
}
