package com.nevin.marmalade.feature;

import java.lang.ref.WeakReference;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import org.jspecify.annotations.Nullable;

/**
 * Which world you're really in, for everything tied to a position (maps, waypoints, portals, chests). Some
 * servers hand you over to a second server for spawn or minigames; both call their world "overworld", so
 * the one you were handed to gets its own name here. The server you joined keeps its plain name.
 */
public final class Place {
	/** The part for the connection being made; used once that connection is the current one. */
	private static String next = "";
	private static String part = "";
	/** The last context put together, so asking again costs nothing. */
	private static String joinedBase = "", joinedPart = "", joined = "";
	private static WeakReference<ClientPacketListener> usedFor = new WeakReference<>(null);

	private Place() {
	}

	/** A connection is starting, by joining or by being handed over. */
	public static void connecting(ServerAddress to, @Nullable ServerData server) {
		next = server == null ? "" : part(to, server.ip);
	}

	/** Empty for the server's own address, else what's different: the port, or the whole address. */
	public static String part(ServerAddress to, String joined) {
		ServerAddress main = ServerAddress.parseString(joined);
		String host = to.getHost().toLowerCase(Locale.ROOT);
		boolean sameHost = host.equals(main.getHost().toLowerCase(Locale.ROOT));
		if (sameHost && to.getPort() == main.getPort()) {
			return "";
		}
		return sameHost ? Integer.toString(to.getPort()) : host + ":" + to.getPort();
	}

	/** Empty unless the server handed you over to another one. */
	public static String part() {
		ClientPacketListener connection = Minecraft.getInstance().getConnection();
		// the old world can still tick while the next connection starts, so only switch along with it
		if (connection != null && connection != usedFor.get()) {
			usedFor = new WeakReference<>(connection);
			part = next;
		}
		return part;
	}

	/** Like SlotLock.context(), but different for each server behind the same address. */
	public static String context() {
		String base = SlotLock.context();
		String part = base.startsWith("server:") ? part() : "";
		if (part.isEmpty()) {
			return base;
		}
		if (!base.equals(joinedBase) || !part.equals(joinedPart)) {
			joinedBase = base;
			joinedPart = part;
			joined = base + "@" + part;
		}
		return joined;
	}
}
