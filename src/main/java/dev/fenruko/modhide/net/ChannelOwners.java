package dev.fenruko.modhide.net;

import net.fabricmc.fabric.impl.networking.GlobalReceiverRegistry;
import net.fabricmc.fabric.impl.networking.client.ClientNetworkingImpl;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.resources.Identifier;

import dev.fenruko.modhide.HideRules;
import dev.fenruko.modhide.ModHide;

/** Finds out who handles a channel, because mods can use channel namespaces that have nothing to do with their id. */
final class ChannelOwners {
	private static final boolean AVAILABLE = FabricLoader.getInstance().isModLoaded("fabric-networking-api-v1");

	private ChannelOwners() { }

	static boolean isOwnedByHiddenMod(Identifier channel, HideRules rules) {
		if (!AVAILABLE) return false; // without this module there are no mod channels

		try {
			return FabricReceivers.isOwnedByHiddenMod(channel, rules);
		} catch (LinkageError e) {
			// Fabric API internals have changed. Matching by namespace still works.
			ModHide.reportProblem("channel owners", e);
			return false;
		}
	}

	/** Separate class, so that Fabric API is only touched when it is present. */
	private static final class FabricReceivers {
		static boolean isOwnedByHiddenMod(Identifier channel, HideRules rules) {
			return isHandledByHiddenMod(ClientNetworkingImpl.LOGIN, channel, rules)
					|| isHandledByHiddenMod(ClientNetworkingImpl.CONFIGURATION, channel, rules)
					|| isHandledByHiddenMod(ClientNetworkingImpl.PLAY, channel, rules);
		}

		private static boolean isHandledByHiddenMod(GlobalReceiverRegistry<?> receivers, Identifier channel, HideRules rules) {
			Object handler = receivers.getHandler(channel);
			return handler != null && rules.hidesClass(handler.getClass());
		}
	}
}
