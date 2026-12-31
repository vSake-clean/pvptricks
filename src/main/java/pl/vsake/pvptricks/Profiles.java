package pl.vsake.pvptricks;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;
import net.fabricmc.loader.api.FabricLoader;

/**
 * Zapisane zestawy modułów i ich ustawień (config/pvptricks-profiles/nazwa.json). Bez wyglądu menu i HUD,
 * przyjaciół, zapisu czatu i klawiszy: to zostaje takie samo w każdym profilu.
 */
public final class Profiles {
	private static final Path DIR = FabricLoader.getInstance().getConfigDir().resolve("pvptricks-profiles");
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

	private Profiles() {
	}

	public static boolean valid(String name) {
		return name.matches("[\\p{L}\\p{N}_-][\\p{L}\\p{N} _-]{0,31}");
	}

	private static Path file(String name) {
		return DIR.resolve(name.toLowerCase(Locale.ROOT) + ".json");
	}

	public static boolean exists(String name) {
		return valid(name) && Files.isRegularFile(file(name));
	}

	public static List<String> list() {
		if (!Files.isDirectory(DIR)) return List.of();
		try (Stream<Path> files = Files.list(DIR)) {
			return files.map(f -> f.getFileName().toString()).filter(f -> f.endsWith(".json"))
					.map(f -> f.substring(0, f.length() - 5)).filter(Profiles::valid).sorted().toList();
		} catch (IOException e) {
			PvpTricksMod.LOGGER.warn("Nie udało się wczytać listy profili: {}", e.toString());
			return List.of();
		}
	}

	public static void save(String name) throws IOException {
		Files.createDirectories(DIR);
		Files.writeString(file(name), GSON.toJson(PvpTricksMod.config.toProfile()));
	}

	/** Zły plik nie zmienia niczego: ustawienia podmieniają się dopiero po wczytaniu całości. */
	public static void load(String name) throws IOException {
		JsonObject profile;
		try {
			profile = JsonParser.parseString(Files.readString(file(name))).getAsJsonObject();
			PvpTricksMod.config.applyProfile(profile);
		} catch (RuntimeException e) {
			throw new IOException("uszkodzony profil " + name, e);
		}
		PvpTricksMod.config.save();
	}

	public static void delete(String name) throws IOException {
		Files.delete(file(name));
		if (PvpTricksMod.config.profileServers.values().removeIf(name::equalsIgnoreCase)) PvpTricksMod.config.save();
	}

	/** Wejście na serwer, do którego jest przypisany profil. */
	static void onJoin(String place) {
		String name = PvpTricksMod.config.profileServers.get(Session.key(place));
		if (name != null) Commands.loadProfile(name);
	}
}
