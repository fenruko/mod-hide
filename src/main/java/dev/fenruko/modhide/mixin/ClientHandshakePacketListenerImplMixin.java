package dev.fenruko.modhide.mixin;

import net.minecraft.client.multiplayer.ClientHandshakePacketListenerImpl;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.login.ClientboundCustomQueryPacket;
import net.minecraft.network.protocol.login.ServerboundCustomQueryAnswerPacket;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import dev.fenruko.modhide.HideRules;
import dev.fenruko.modhide.ModHide;
import dev.fenruko.modhide.net.PacketFilter;

@Mixin(ClientHandshakePacketListenerImpl.class)
abstract class ClientHandshakePacketListenerImplMixin {
	@Shadow
	@Final
	private Connection connection;

	/** Servers can ask for a mod during login. Answer "not understood", like the game does for unknown queries. */
	@Inject(method = "handleCustomQuery", at = @At("HEAD"), cancellable = true)
	private void modhide$denyQuery(ClientboundCustomQueryPacket packet, CallbackInfo ci) {
		HideRules rules = ModHide.rules();

		if (rules.servers() && !connection.isMemoryConnection() && PacketFilter.isHidden(packet.payload().id(), rules)) {
			connection.send(new ServerboundCustomQueryAnswerPacket(packet.transactionId(), null));
			ci.cancel();
		}
	}
}
