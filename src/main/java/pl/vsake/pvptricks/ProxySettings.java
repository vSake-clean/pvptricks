package pl.vsake.pvptricks;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import net.fabricmc.loader.api.FabricLoader;

/**
 * Ustawienia proxy, w osobnym pliku (config/pvptricks-proxy.json), żeby hasło nie trafiło do kogoś
 * razem ze zwykłym configiem moda.
 */
public final class ProxySettings {
	private static final Path PATH = FabricLoader.getInstance().getConfigDir().resolve("pvptricks-proxy.json");
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static final int DEFAULT_PORT = 1080;

	/** Niezmienny zestaw danych jednego proxy; można go bezpiecznie podać wątkom sieci. */
	public record Endpoint(String host, int port, String user, String password) {
		public boolean valid() {
			return !host.isEmpty() && port > 0 && port <= 65535;
		}

		public boolean hasLogin() {
			return !user.isEmpty();
		}

		public String address() {
			return host.isEmpty() ? "" : (host.indexOf(':') >= 0 ? "[" + host + "]" : host) + ":" + port;
		}

		/** Bez hasła, bo rekordy trafiają do logów przez toString. */
		@Override
		public String toString() {
			return "socks5://" + address();
		}
	}

	private static final class Data {
		boolean enabled;
		String host = "";
		int port = DEFAULT_PORT;
		String user = "";
		String password = "";
	}

	private static volatile boolean enabled;
	private static volatile Endpoint endpoint = new Endpoint("", DEFAULT_PORT, "", "");

	// Przy pierwszym użyciu, a nie przy starcie moda: gra łączy się z Mojang, zanim mody wystartują.
	static {
		load();
	}

	private ProxySettings() {
	}

	public static boolean enabled() {
		return enabled;
	}

	public static Endpoint endpoint() {
		return endpoint;
	}

	public static void setEnabled(boolean on) {
		enabled = on;
		save();
	}

	public static void setEndpoint(Endpoint e) {
		if (e.equals(endpoint)) return;
		endpoint = e;
		save();
	}

	public static void load() {
		if (!Files.exists(PATH)) return;
		try {
			Data d = GSON.fromJson(Files.readString(PATH), Data.class);
			if (d == null) return;
			endpoint = new Endpoint(text(d.host), d.port, text(d.user), text(d.password));
			enabled = d.enabled;
		} catch (Exception e) {
			// Nie wiadomo, czy proxy miało działać: lepiej nie połączyć się wcale niż pokazać prawdziwe IP.
			enabled = true;
			PvpTricksMod.LOGGER.warn("Nie udało się wczytać ustawień proxy; do poprawienia ich serwery są zablokowane: {}", e.toString());
		}
	}

	private static void save() {
		Data d = new Data();
		d.enabled = enabled;
		d.host = endpoint.host();
		d.port = endpoint.port();
		d.user = endpoint.user();
		d.password = endpoint.password();
		try {
			if (!Files.exists(PATH) && PATH.getFileSystem().supportedFileAttributeViews().contains("posix")) {
				Files.createFile(PATH, PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString("rw-------")));
			}
			Files.writeString(PATH, GSON.toJson(d));
		} catch (Exception e) {
			PvpTricksMod.LOGGER.warn("Nie udało się zapisać ustawień proxy: {}", e.toString());
		}
	}

	/**
	 * Adres wpisany przez gracza: {@code host}, {@code host:port}, {@code host:port:login:hasło} albo
	 * {@code login:hasło@host:port}, także z {@code socks5://} na początku. Login i hasło z adresu mają
	 * pierwszeństwo przed podanymi osobno.
	 */
	public static Endpoint parse(String address, String user, String password) {
		String s = address.trim();
		int scheme = s.indexOf("://");
		if (scheme >= 0) s = s.substring(scheme + 3);
		while (s.endsWith("/")) s = s.substring(0, s.length() - 1);
		user = user.trim();
		int at = s.lastIndexOf('@');
		if (at >= 0) {
			String login = s.substring(0, at);
			s = s.substring(at + 1);
			int colon = login.indexOf(':');
			user = colon < 0 ? login : login.substring(0, colon);
			password = colon < 0 ? "" : login.substring(colon + 1);
		}
		String host;
		String rest;
		if (s.startsWith("[") && s.indexOf(']') > 0) {
			host = s.substring(1, s.indexOf(']'));
			rest = s.substring(s.indexOf(']') + 1);
			if (rest.startsWith(":")) rest = rest.substring(1);
		} else {
			int colon = s.indexOf(':');
			host = colon < 0 ? s : s.substring(0, colon);
			rest = colon < 0 ? "" : s.substring(colon + 1);
		}
		String[] parts = rest.split(":", 3);
		if (at < 0 && parts.length == 3) {
			user = parts[1];
			password = parts[2];
		}
		int port;
		try {
			port = parts[0].isEmpty() ? DEFAULT_PORT : Integer.parseInt(parts[0].trim());
		} catch (NumberFormatException e) {
			port = -1;
		}
		return new Endpoint(host.trim(), port, user, password);
	}

	private static String text(String s) {
		return s == null ? "" : s;
	}
}
