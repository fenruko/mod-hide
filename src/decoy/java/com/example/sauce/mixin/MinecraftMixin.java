package com.example.sauce.mixin;

import net.minecraft.client.Minecraft;
import org.slf4j.LoggerFactory;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** This code ends up in a class of the game, so it looks as if the game had logged the message. */
@Mixin(Minecraft.class)
abstract class MinecraftMixin {
	@Unique
	private int stirred;

	@Inject(method = "tick()V", at = @At("HEAD"))
	private void stir(CallbackInfo ci) {
		if (stirred++ % 40 == 0) LoggerFactory.getLogger("Worker").info("ANONYMOUS chatter from a mixin");
	}
}
