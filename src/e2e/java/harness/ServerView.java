package harness;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.common.ServerboundCustomPayloadPacket;
import net.minecraft.network.protocol.configuration.ServerboundSelectKnownPacks;
import net.minecraft.network.protocol.login.ServerboundCustomQueryAnswerPacket;

/** Everything a server has received that could tell it about mods. */
public final class ServerView {
	private static final List<String> RECEIVED = new CopyOnWriteArrayList<>();

	private ServerView() { }

	public static void record(Packet<?> packet) {
		switch (packet) {
		case ServerboundCustomPayloadPacket p -> RECEIVED.add("payload " + p.payload().type().id() + " " + p.payload());
		case ServerboundSelectKnownPacks p -> RECEIVED.add("known packs " + p.knownPacks());
		case ServerboundCustomQueryAnswerPacket p -> RECEIVED.add("login answer " + (p.payload() == null ? "not understood" : "UNDERSTOOD"));
		default -> { }
		}
	}

	static String takeAll() {
		String all = String.join("\n", RECEIVED);
		RECEIVED.clear();
		return all;
	}
}
