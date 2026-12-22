package dev.fenruko.modhide.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import io.netty.channel.ChannelFutureListener;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.Packet;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

import dev.fenruko.modhide.net.PacketFilter;

/** All outgoing packets pass through here, no matter which mod or API sends them. */
@Mixin(Connection.class)
abstract class ConnectionMixin {
	@Shadow
	public abstract boolean isMemoryConnection();

	@WrapMethod(method = "sendPacket")
	private void modhide$filterPacket(Packet<?> packet, @Nullable ChannelFutureListener listener, boolean flush, Operation<Void> original) {
		// Singleplayer never leaves the game, and hidden mods still have to work there.
		Packet<?> filtered = isMemoryConnection() ? packet : PacketFilter.filter(packet);
		if (filtered != null) original.call(filtered, listener, flush);
	}
}
