package com.example.sauce;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentSyncPredicate;
import net.fabricmc.fabric.api.networking.v1.FriendlyByteBufs;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerLoginConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerLoginNetworking;
import net.fabricmc.fabric.api.recipe.v1.ingredient.CustomIngredient;
import net.fabricmc.fabric.api.recipe.v1.ingredient.CustomIngredientSerializer;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** Reveals itself to servers through every mechanism that Fabric API offers. */
public final class Decoy implements ModInitializer {
	/** Named after the mod. */
	static final CustomPacketPayload.Type<Ping> PING = new CustomPacketPayload.Type<>(Identifier.fromNamespaceAndPath("secret-sauce", "ping"));
	/** In a namespace that has nothing to do with the mod's id. */
	static final CustomPacketPayload.Type<Drip> DRIP = new CustomPacketPayload.Type<>(Identifier.fromNamespaceAndPath("gravy", "drip"));
	static final Identifier LOGIN = Identifier.fromNamespaceAndPath("gravy", "login");

	record Ping() implements CustomPacketPayload {
		static final Ping INSTANCE = new Ping();

		@Override
		public Type<Ping> type() {
			return PING;
		}
	}

	record Drip() implements CustomPacketPayload {
		static final Drip INSTANCE = new Drip();

		@Override
		public Type<Drip> type() {
			return DRIP;
		}
	}

	@Override
	public void onInitialize() {
		PayloadTypeRegistry.clientboundConfiguration().register(DRIP, StreamCodec.unit(Drip.INSTANCE));
		PayloadTypeRegistry.clientboundPlay().register(PING, StreamCodec.unit(Ping.INSTANCE));
		PayloadTypeRegistry.clientboundPlay().register(DRIP, StreamCodec.unit(Drip.INSTANCE));

		AttachmentRegistry.<Boolean>create(Identifier.fromNamespaceAndPath("secret-sauce", "heat"), builder -> builder
				.initializer(() -> false).persistent(Codec.BOOL).syncWith(ByteBufCodecs.BOOL, AttachmentSyncPredicate.all()));
		CustomIngredientSerializer.register(new SpicySerializer());

		ServerLoginConnectionEvents.QUERY_START.register((listener, server, sender, synchronizer) -> sender.sendPacket(LOGIN, FriendlyByteBufs.empty()));
		ServerLoginNetworking.registerGlobalReceiver(LOGIN, (server, listener, understood, buf, synchronizer, sender) -> { });
	}

	private static final class SpicySerializer implements CustomIngredientSerializer<CustomIngredient> {
		@Override
		public Identifier getIdentifier() {
			return Identifier.fromNamespaceAndPath("secret-sauce", "spicy");
		}

		@Override
		public MapCodec<CustomIngredient> getCodec() {
			return MapCodec.unit(() -> {
				throw new UnsupportedOperationException();
			});
		}

		@Override
		public StreamCodec<RegistryFriendlyByteBuf, CustomIngredient> getStreamCodec() {
			return StreamCodec.of((buf, value) -> { }, buf -> {
				throw new UnsupportedOperationException();
			});
		}
	}
}
