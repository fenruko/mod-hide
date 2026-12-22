package com.example.sauce;

import java.util.concurrent.CompletableFuture;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientConfigurationNetworking;
import net.fabricmc.fabric.api.client.networking.v1.ClientLoginNetworking;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.FriendlyByteBufs;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class DecoyClient implements ClientModInitializer {
	private static final Logger NAMED = LoggerFactory.getLogger("Secret Sauce");
	private static final Logger ANONYMOUS = LoggerFactory.getLogger("Worker");
	private int ticks;

	@Override
	public void onInitializeClient() {
		ClientLoginNetworking.registerGlobalReceiver(Decoy.LOGIN, (client, listener, buf, callbacks) -> CompletableFuture.completedFuture(FriendlyByteBufs.empty()));
		ClientConfigurationNetworking.registerGlobalReceiver(Decoy.DRIP, (payload, context) -> { });
		ClientPlayNetworking.registerGlobalReceiver(Decoy.PING, (payload, context) -> { });
		ClientPlayNetworking.registerGlobalReceiver(Decoy.DRIP, (payload, context) -> { });

		chatter();
		ClientTickEvents.END_CLIENT_TICK.register(client -> {
			if (++ticks % 40 == 0) chatter();
		});
	}

	/** Logs in all the ways that mods do. The e2e test looks for these texts. */
	private static void chatter() {
		NAMED.info("CHATTER from a logger with the name of the mod");
		ANONYMOUS.info("CHATTER that mentions SecretSauceClient");
		ANONYMOUS.info("ANONYMOUS chatter");
		ANONYMOUS.error("ANONYMOUS chatter with a stack trace", new IllegalStateException("oops"));
		System.out.println("ANONYMOUS chatter on standard output");
		new Thread(() -> ANONYMOUS.warn("ANONYMOUS chatter from another thread")).start();
	}
}
