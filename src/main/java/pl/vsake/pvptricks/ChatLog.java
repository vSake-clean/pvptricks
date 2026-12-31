package pl.vsake.pvptricks;

import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

/**
 * Zapis całego czatu do plików .txt: wszystko, co gra pokazuje na czacie, z datą i godziną. Każdy pobyt
 * na serwerze ma swój plik "serwer-początek-koniec.txt". Dysk obsługuje wątek w tle.
 */
public final class ChatLog {
	private static final String DEFAULT_FOLDER = "chat";
	private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
	/** Kropka zamiast dwukropka, bo dwukropka w nazwie pliku nie przyjmie Windows. */
	private static final DateTimeFormatter FILE_TIME = DateTimeFormatter.ofPattern("dd-MM-yyyy-H.mm");
	private static final ExecutorService WRITER = Executors.newSingleThreadExecutor(task -> {
		Thread thread = new Thread(task, "pvptricks-chat-log");
		thread.setDaemon(true);
		return thread;
	});

	/** Plik obecnej sesji; null, dopóki nie przyszła żadna wiadomość. */
	private static Transcript current;
	/** Wejście na serwer przy włączonym zapisie; null: plik zaczyna się od pierwszej wiadomości. */
	private static LocalDateTime joined;
	/** O błędzie zapisu gracz dowiaduje się raz, aż zapis znowu się uda. */
	private static volatile boolean failed;

	private ChatLog() {
	}

	public static void init() {
		// Wątek w tle nie trzyma gry przy życiu, więc przy wyjściu trzeba poczekać na ostatnie wiadomości.
		ClientLifecycleEvents.CLIENT_STOPPING.register(client -> {
			end();
			try {
				WRITER.submit(() -> { }).get(3, TimeUnit.SECONDS);
			} catch (Exception e) {
				PvpTricksMod.LOGGER.warn("Zapis czatu nie skończył się przed wyjściem z gry: {}", e.toString());
			}
		});
	}

	/** Wejście na serwer. */
	static void begin() {
		end();
		joined = PvpTricksMod.config.chatLog ? LocalDateTime.now() : null;
	}

	/** Wyjście z serwera albo wyłączenie zapisu: w nazwie pliku zostaje ta godzina. */
	static void end() {
		joined = null;
		if (current == null) return;
		Transcript done = current;
		current = null;
		LocalDateTime now = LocalDateTime.now();
		WRITER.execute(() -> done.rename(now));
	}

	/** Każda wiadomość, która trafia na czat, także od gry i innych modów. */
	public static void onMessage(Component message) {
		Config cfg = PvpTricksMod.config;
		if (cfg == null) return;
		Minecraft client = Minecraft.getInstance();
		// Pierwsze wiadomości przychodzą przed pierwszym tickiem na serwerze.
		Session.tick(client);
		if (!cfg.chatLog) {
			end();
			return;
		}
		LocalDateTime now = LocalDateTime.now();
		if (current != null && !current.typed.equals(cfg.chatLogFolder)) end();
		if (current == null) {
			String place = Session.place() == null ? "minecraft" : Session.place();
			current = new Transcript(cfg.chatLogFolder, resolve(cfg.chatLogFolder, client.gameDirectory.toPath()), place, joined == null ? now : joined);
			joined = null;
		}
		Transcript transcript = current;
		String line = line(now, message.getString());
		WRITER.execute(() -> {
			try {
				transcript.write(now, line);
				failed = false;
			} catch (IOException | RuntimeException e) {
				failed(client, transcript, e);
			}
		});
	}

	private static void failed(Minecraft client, Transcript transcript, Exception e) {
		if (failed) return;
		failed = true;
		PvpTricksMod.LOGGER.warn("Nie udało się zapisać czatu do {}: {}", transcript.folder, e.toString());
		String shown = transcript.folder == null ? transcript.typed : transcript.folder.toString();
		client.execute(() -> {
			if (client.player == null) failed = false;
			else client.player.sendSystemMessage(Component.translatable("pvptricks.msg.chatlog.failed", shown).withStyle(ChatFormatting.RED));
		});
	}

	/** Plik jednej sesji. Koniec w nazwie przesuwa się w trakcie, więc zgadza się też po crashu gry. */
	static final class Transcript {
		final String typed;
		/** null: z ustawień nie da się zrobić folderu. */
		final Path folder;
		private final String place;
		private final LocalDateTime start;
		private String name;
		private Path file;

		Transcript(String typed, Path folder, String place, LocalDateTime start) {
			this.typed = typed;
			this.folder = folder;
			this.place = place;
			this.start = start;
		}

		void write(LocalDateTime now, String line) throws IOException {
			if (folder == null) throw new IOException("zła ścieżka");
			Files.createDirectories(folder);
			rename(now);
			String text = line;
			if (file == null || !Files.exists(file)) {
				file = free(name);
				text = "=== " + TIME.format(start) + " | " + place + " ===" + System.lineSeparator() + line;
			}
			Files.write(file, text.getBytes(StandardCharsets.UTF_8), StandardOpenOption.CREATE, StandardOpenOption.APPEND);
		}

		void rename(LocalDateTime end) {
			String wanted = fileName(place, start, end);
			if (wanted.equals(name)) return;
			name = wanted;
			if (file == null) return;
			try {
				file = Files.move(file, free(wanted));
			} catch (IOException e) {
				// Zostaje stara nazwa; czat jest cały, a gdy ktoś skasował plik, zacznie się nowy.
				PvpTricksMod.LOGGER.warn("Nie udało się zmienić nazwy pliku czatu {}: {}", file, e.toString());
			}
		}

		/** Dwa wejścia na ten sam serwer w jednej minucie to dwa pliki. */
		private Path free(String name) {
			Path path = folder.resolve(name + ".txt");
			for (int i = 2; Files.exists(path); i++) path = folder.resolve(name + " (" + i + ").txt");
			return path;
		}
	}

	static String fileName(String place, LocalDateTime start, LocalDateTime end) {
		String safe = place.replaceAll("[\\\\/:*?\"<>|\\p{Cntrl}]", "_").replaceAll("^[.\\s]+", "").trim();
		if (safe.length() > 60) safe = safe.substring(0, 60);
		return (safe.isEmpty() ? "minecraft" : safe) + "-" + FILE_TIME.format(start) + "-" + FILE_TIME.format(end);
	}

	/** Bez kodów kolorów; dalsze linie jednej wiadomości są wcięte, żeby nie udawały osobnych. */
	static String line(LocalDateTime time, String message) {
		String text = ChatFormatting.stripFormatting(message).replace("\r\n", "\n").replace('\r', '\n');
		return "[" + TIME.format(time) + "] " + text.replace("\n", System.lineSeparator() + "    ") + System.lineSeparator();
	}

	/**
	 * Folder z tego, co wpisał gracz: pełna ścieżka, ścieżka od folderu gry albo "~/...".
	 *
	 * @return null, gdy to nie jest ścieżka folderu
	 */
	public static Path resolve(String typed, Path gameDir) {
		String s = typed == null ? "" : typed.trim();
		if (s.length() > 1 && (s.charAt(0) == '"' || s.charAt(0) == '\'') && s.charAt(s.length() - 1) == s.charAt(0)) {
			s = s.substring(1, s.length() - 1).trim();
		}
		if (s.isEmpty()) s = DEFAULT_FOLDER;
		try {
			if (s.startsWith("file://")) s = Path.of(URI.create(s)).toString();
			if (s.equals("~") || s.startsWith("~/")) s = System.getProperty("user.home") + s.substring(1);
			// Nazwę pliku mod nadaje sam, więc "czat.txt" to pomyłka, a nie folder o takiej nazwie.
			return s.toLowerCase(Locale.ROOT).endsWith(".txt") ? null : gameDir.resolve(s).toAbsolutePath().normalize();
		} catch (RuntimeException e) {
			return null;
		}
	}

	/** Czy da się tam pisać: sam folder, a gdy go nie ma, najbliższy istniejący nad nim. */
	public static boolean writable(Path folder) {
		while (folder != null && !Files.exists(folder)) folder = folder.getParent();
		return folder != null && Files.isDirectory(folder) && Files.isWritable(folder);
	}
}
