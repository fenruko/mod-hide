package dev.fenruko.modhide.net;

import java.lang.reflect.Constructor;
import java.lang.reflect.RecordComponent;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.common.ServerboundCustomPayloadPacket;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.configuration.ServerboundSelectKnownPacks;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.repository.KnownPack;
import org.jspecify.annotations.Nullable;

import dev.fenruko.modhide.HideRules;
import dev.fenruko.modhide.ModHide;

/**
 * Removes hidden mods from everything the client tells a server.
 *
 * <p>The result is what a client without these mods would send. Apart from the channel registrations, Fabric API reports ids
 * of synced attachments, custom ingredients, recipe serializers and mod protocols, and vanilla reports known data packs.
 */
public final class PacketFilter {
	/** Namespaces of payloads that enumerate things on behalf of all mods. */
	private static final Set<String> SHARED_NAMESPACES = Set.of("minecraft", "c", "fabric");

	private PacketFilter() { }

	/** Returns the packet to send instead, or null to send nothing. */
	public static @Nullable Packet<?> filter(Packet<?> packet) {
		HideRules rules = ModHide.rules();
		if (!rules.servers()) return packet;

		try {
			return filter(packet, rules);
		} catch (ReflectiveOperationException | RuntimeException e) {
			ModHide.reportProblem("servers", e);
			return null; // rather break a mod's networking than leak a mod
		}
	}

	static @Nullable Packet<?> filter(Packet<?> packet, HideRules rules) throws ReflectiveOperationException {
		if (packet instanceof ServerboundCustomPayloadPacket(CustomPacketPayload payload)) {
			CustomPacketPayload filtered = filterPayload(payload, rules);
			return filtered == payload ? packet : filtered == null ? null : new ServerboundCustomPayloadPacket(filtered);
		}

		if (packet instanceof ServerboundSelectKnownPacks(List<KnownPack> packs)) {
			List<KnownPack> visible = packs.stream().filter(pack -> !isHidden(pack, rules)).toList();
			return visible.size() == packs.size() ? packet : new ServerboundSelectKnownPacks(visible);
		}

		return packet;
	}

	/** Whether the server must not learn that something answers to this id. */
	public static boolean isHidden(Identifier id, HideRules rules) {
		return rules.namespaces().contains(id.getNamespace())
				|| rules.protocols().contains(id.toString())
				|| ChannelOwners.isOwnedByHiddenMod(id, rules);
	}

	private static boolean isHidden(KnownPack pack, HideRules rules) {
		if (rules.namespaces().contains(pack.namespace())) return true;
		// Fabric API names the packs "<mod id>" or "<mod id>_<sub pack>".
		return rules.hidesMod(pack.id()) || rules.text().matches(pack.id());
	}

	private static @Nullable CustomPacketPayload filterPayload(CustomPacketPayload payload, HideRules rules) throws ReflectiveOperationException {
		Identifier id = payload.type().id();
		if (isHidden(id, rules)) return null;
		// Registrations are sent by Fabric API on behalf of all mods, so they are still needed if only Fabric API is hidden.
		if (!id.getNamespace().equals("minecraft") && rules.hidesClass(payload.getClass())) return null;
		if (!SHARED_NAMESPACES.contains(id.getNamespace()) || !payload.getClass().isRecord()) return payload;

		RecordComponent[] components = payload.getClass().getRecordComponents();
		Class<?>[] types = new Class<?>[components.length];
		Object[] values = new Object[components.length];
		boolean changed = false;
		boolean empty = false;

		for (int i = 0; i < components.length; i++) {
			types[i] = components[i].getType();
			components[i].getAccessor().setAccessible(true);
			Object value = components[i].getAccessor().invoke(payload);
			values[i] = filterIds(value, rules);

			if (values[i] != value) {
				changed = true;
				empty |= values[i] instanceof Collection<?> ids && ids.isEmpty();
			}
		}

		if (!changed) return payload;
		// Fabric API never sends an empty (un)registration, so sending one would stand out.
		if (empty && id.getNamespace().equals("minecraft")) return null;

		Constructor<?> constructor = payload.getClass().getDeclaredConstructor(types);
		constructor.setAccessible(true);
		return (CustomPacketPayload) constructor.newInstance(values);
	}

	/** Returns the same object if there was nothing to remove. */
	private static @Nullable Object filterIds(@Nullable Object value, HideRules rules) {
		if (value instanceof Map<?, ?> map) {
			Map<Object, Object> visible = new LinkedHashMap<>(map);
			return visible.keySet().removeIf(key -> key instanceof Identifier id && isHidden(id, rules)) ? visible : value;
		}

		if (value instanceof Collection<?> collection) {
			Collection<Object> visible = value instanceof Set<?> ? new LinkedHashSet<>(collection) : new ArrayList<>(collection);
			return visible.removeIf(item -> item instanceof Identifier id && isHidden(id, rules)) ? visible : value;
		}

		return value;
	}
}
