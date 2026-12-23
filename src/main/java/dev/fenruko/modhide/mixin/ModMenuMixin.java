package dev.fenruko.modhide.mixin;

import com.terraformersmc.modmenu.ModMenu;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import dev.fenruko.modhide.menu.ModMenuFilter;

@Mixin(value = ModMenu.class, remap = false)
abstract class ModMenuMixin {
	@Inject(method = "onInitializeClient", at = @At("TAIL"))
	private void modhide$hideMods(CallbackInfo ci) {
		ModMenuFilter.capture();
	}
}
