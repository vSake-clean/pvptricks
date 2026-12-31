package pl.vsake.pvptricks;

import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.network.Connection;

/**
 * Jeden pobyt na serwerze albo w świecie, od wejścia do wyjścia. Przejście między trybami w sieci
 * serwerów (lobby, bedwars) to wciąż to samo połączenie, więc i ta sama sesja.
 */
public final class Session {
	private static Connection connection;
	private static String place;

	private Session() {
	}

	/** Adres serwera albo nazwa świata; null poza grą. */
	public static String place() {
		return place;
	}

	/** Klucz serwera w ustawieniach. */
	public static String key(String place) {
		return place.toLowerCase(Locale.ROOT);
	}

	public static void tick(Minecraft client) {
		ClientPacketListener listener = client.getConnection();
		Connection now = listener == null ? null : listener.getConnection();
		if (connection != null && (!connection.isConnected() || now != null && now != connection)) {
			connection = null;
			place = null;
			ChatLog.end();
		}
		if (connection == null && now != null && now.isConnected()) {
			connection = now;
			place = find(client);
			ChatLog.begin();
			Profiles.onJoin(place);
		}
	}

	private static String find(Minecraft client) {
		if (client.getSingleplayerServer() != null) return client.getSingleplayerServer().getWorldData().getLevelName();
		ServerData server = client.getCurrentServer();
		return server == null ? "minecraft" : server.isRealm() ? server.name : server.ip;
	}
}
