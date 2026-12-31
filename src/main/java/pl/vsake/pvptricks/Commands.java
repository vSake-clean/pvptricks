package pl.vsake.pvptricks;

import com.mojang.blaze3d.platform.InputConstants;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Predicate;
import java.util.function.UnaryOperator;
import net.fabricmc.fabric.api.client.message.v1.ClientSendMessageEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.nbt.StringTag;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.Identifier;

/**
 * Komendy na czacie z prefiksem (domyślnie ";"). Wiadomość zaczynająca się od prefiksu nie idzie na
 * serwer, także z literówką; nieznaną (np. ";3") można wysłać dopiero przyciskiem [wyślij] pod odpowiedzią.
 */
public final class Commands {
	private static final Identifier ACTION = Identifier.fromNamespaceAndPath("pvptricks", "action");
	/** Losowy początek identyfikatorów przycisków: serwer nie zgadnie go i nie podstawi własnego przycisku. */
	private static final String SECRET = UUID.randomUUID().toString();
	private static final int MAX_BUTTONS = 100;
	private static final int BUTTON_COLOR = 0xB4F000;

	/** Akcje przycisków z czatu, najstarsze wypadają. */
	private static final Map<String, Runnable> BUTTONS = new LinkedHashMap<>() {
		@Override
		protected boolean removeEldestEntry(Map.Entry<String, Runnable> eldest) {
			return size() > MAX_BUTTONS;
		}
	};
	private static int nextButton;
	/** Odpowiedź ma przycisk, więc czat zostaje otwarty, żeby było w co kliknąć. */
	private static boolean keepOpen;
	/** Trwa wysyłanie zwykłej wiadomości, która zaczyna się od prefiksu. */
	private static boolean asText;

	private Commands() {
	}

	/** @param key null: moduł bez klawisza; on null: moduł działa tylko pod klawiszem */
	record Target(String nameKey, ClickGuiScreen.Entry entry, KeyMapping key) {
		String name() {
			return Component.translatable(nameKey).getString();
		}

		boolean canToggle() {
			return entry != null && entry.on() != null;
		}

		List<ClickGuiScreen.Setting> settings() {
			return entry == null ? List.of() : entry.settings();
		}
	}

	public static void init() {
		ClientSendMessageEvents.ALLOW_CHAT.register(message -> {
			keepOpen = false;
			if (asText || !isCommand(message)) return true;
			String line = message.substring(PvpTricksMod.config.commandPrefix.length()).trim();
			attempt(() -> run(line, message));
			return false;
		});
	}

	static boolean isCommand(String text) {
		return text.startsWith(PvpTricksMod.config.commandPrefix);
	}

	/** Czy zostawić otwarty czat po ostatniej komendzie (raz). */
	public static boolean takeKeepOpen() {
		boolean keep = keepOpen;
		keepOpen = false;
		return keep;
	}

	private static void attempt(Runnable action) {
		try {
			action.run();
		} catch (RuntimeException e) {
			PvpTricksMod.LOGGER.warn("Błąd w komendzie", e);
			say(Component.translatable("pvptricks.cmd.error").withStyle(ChatFormatting.RED));
		}
	}

	private static void run(String line) {
		run(line, null);
	}

	/** @param message cała wiadomość gracza; null, gdy komenda jest z przycisku */
	private static void run(String line, String message) {
		String[] a = line.split("\\s+");
		String word = word(a[0]);
		switch (word == null ? "" : word) {
			case "bind" -> bind(a);
			case "toggle" -> toggle(rest(a, 1));
			case "set" -> set(a);
			case "profile" -> profile(a);
			case "friend" -> friend(a);
			case "prefix" -> prefix(a);
			case "help" -> help();
			default -> unknown(a, message);
		}
	}

	/** Komendy w kolejności podpowiedzi. */
	static List<String> words() {
		return List.of("toggle", "bind", "set", polish() ? "profil" : "profile", "friend", "prefix", "help");
	}

	/** Komenda ze skrótu albo innej nazwy; null: nie ma takiej. */
	static String word(String typed) {
		return switch (typed.toLowerCase(Locale.ROOT)) {
			case "bind", "bin", "binds", "b" -> "bind";
			case "toggle", "t" -> "toggle";
			case "set", "ustaw" -> "set";
			case "profile", "profil", "profiles" -> "profile";
			case "friend", "friends", "f" -> "friend";
			case "prefix" -> "prefix";
			case "help", "h", "?", "" -> "help";
			default -> null;
		};
	}

	/** Druga część komendy: "bind set", "profil zapisz", "friend add"; null: nie ma takiej. */
	static String sub(String typed) {
		return switch (typed.toLowerCase(Locale.ROOT)) {
			case "list", "l", "lista" -> "list";
			case "set", "s" -> "set";
			case "add", "a", "dodaj" -> "add";
			case "del", "delete", "remove", "rm", "clear", "usun", "usuń" -> "del";
			case "save", "zapisz" -> "save";
			case "load", "use", "wczytaj" -> "load";
			case "server", "serwer" -> "server";
			default -> null;
		};
	}

	static boolean polish() {
		return Minecraft.getInstance().getLanguageManager().getSelected().startsWith("pl");
	}

	/** Słowo wyłączające, np. ";profil serwer off". */
	static boolean isOff(String typed) {
		return switch (Aliases.fold(typed)) {
			case "off", "wyl", "wylacz", "wylaczone", "nie", "no", "false", "0", "brak", "none" -> true;
			default -> false;
		};
	}

	static boolean isOn(String typed) {
		return switch (Aliases.fold(typed)) {
			case "on", "wl", "wlacz", "wlaczone", "tak", "yes", "true", "1" -> true;
			default -> false;
		};
	}

	private static String rest(String[] a, int from) {
		return from >= a.length ? "" : String.join(" ", Arrays.copyOfRange(a, from, a.length));
	}

	private static String join(String[] a, int from, int to) {
		return String.join(" ", Arrays.copyOfRange(a, from, to));
	}

	private static void unknown(String[] a, String message) {
		String prefix = PvpTricksMod.config.commandPrefix;
		MutableComponent out = Component.translatable("pvptricks.cmd.unknown", prefix + a[0]).withStyle(ChatFormatting.YELLOW);
		List<String> close = Aliases.closest(a[0], words(), word -> List.of(word));
		if (!close.isEmpty()) out.append(" ").append(didYouMean(close, word -> (word + " " + rest(a, 1)).trim()));
		if (message != null) {
			out.append(" ").append(Component.translatable("pvptricks.cmd.unknown.send")).append(" ")
					.append(button(Component.translatable("pvptricks.cmd.send").getString(), Component.translatable("pvptricks.cmd.send.tip", message), () -> sendAsText(message)));
		}
		say(out);
	}

	private static void sendAsText(String message) {
		Minecraft client = Minecraft.getInstance();
		if (client.player == null) return;
		asText = true;
		try {
			client.player.connection.sendChat(message);
		} finally {
			asText = false;
		}
		client.gui.setScreen(null);
	}

	// ------------------------------------------------------------------ przyciski na czacie

	private static MutableComponent button(String label, Component tip, Runnable action) {
		String id = SECRET + nextButton++;
		BUTTONS.put(id, action);
		keepOpen = true;
		return Component.literal("[" + label + "]").withStyle(style -> style.withColor(BUTTON_COLOR).withUnderlined(true)
				.withClickEvent(new ClickEvent.Custom(ACTION, Optional.of(StringTag.valueOf(id))))
				.withHoverEvent(new HoverEvent.ShowText(tip)));
	}

	/** @return true: to przycisk moda i gra nie ma już nic z nim robić (zwykły poszedłby do serwera) */
	public static boolean clicked(ClickEvent event) {
		if (!(event instanceof ClickEvent.Custom custom) || !custom.id().equals(ACTION)) return false;
		if (!(custom.payload().orElse(null) instanceof StringTag tag) || !tag.value().startsWith(SECRET)) return false;
		// Każdy przycisk działa raz, żeby podwójne kliknięcie nie wysłało wiadomości dwa razy.
		Runnable action = BUTTONS.remove(tag.value());
		if (action != null) attempt(action);
		keepOpen = false;
		return true;
	}

	/** "Chodziło o [a] [b]?": kliknięcie od razu wykonuje poprawioną komendę. */
	private static MutableComponent didYouMean(List<String> names, UnaryOperator<String> command) {
		return Component.translatable("pvptricks.cmd.didyoumean", choices(names, command));
	}

	private static MutableComponent choices(List<String> names, UnaryOperator<String> command) {
		MutableComponent out = Component.empty();
		for (String name : names.subList(0, Math.min(names.size(), 6))) {
			String line = command.apply(name);
			if (!out.getSiblings().isEmpty()) out.append(" ");
			out.append(button(name, Component.translatable("pvptricks.cmd.run.tip", PvpTricksMod.config.commandPrefix + line), () -> run(line)));
		}
		return out;
	}

	// ------------------------------------------------------------------ bindy

	private static void bind(String[] a) {
		String what = a.length < 2 ? "list" : sub(a[1]);
		switch (what == null ? "" : what) {
			case "list" -> bindList();
			case "set", "add" -> bindSet(a);
			case "del" -> bindDel(rest(a, 2));
			default -> usage("pvptricks.cmd.bind.usage");
		}
	}

	private static void bindList() {
		int count = 0;
		MutableComponent out = Component.translatable("pvptricks.cmd.bind.list").withStyle(ChatFormatting.WHITE);
		for (Map.Entry<String, KeyMapping> e : HudPanels.keys().entrySet()) {
			if (e.getValue().isUnbound()) continue;
			count++;
			boolean taken = KeyNames.takenBy(e.getValue()) != null;
			out.append("\n ").append(Component.literal("[").append(e.getValue().getTranslatedKeyMessage()).append("] ")
					.withStyle(taken ? ChatFormatting.RED : ChatFormatting.AQUA)).append(Component.translatable(e.getKey()).withStyle(ChatFormatting.GRAY));
		}
		if (count == 0) info("pvptricks.cmd.bind.empty");
		else say(out);
	}

	private static void bindSet(String[] a) {
		if (a.length < 4) {
			usage("pvptricks.cmd.bind.usage");
			return;
		}
		// ";bind set x moduł", a gdy pierwsze słowo nie jest klawiszem, także ";bind set moduł x".
		String typedKey = a[2];
		String module = rest(a, 3);
		if (KeyNames.key(typedKey) == null) {
			typedKey = a[a.length - 1];
			module = join(a, 2, a.length - 1);
		}
		InputConstants.Key code = KeyNames.key(typedKey);
		if (code == null) {
			error("pvptricks.cmd.key.unknown", a[2]);
			return;
		}
		String keyName = typedKey;
		Target target = find(module, t -> t.key() != null, "pvptricks.cmd.bind.nokey", name -> "bind set " + keyName + " " + name);
		if (target == null) return;
		KeyMapping taken = KeyNames.takenBy(target.key(), code);
		if (taken != null) {
			error("pvptricks.cmd.bind.taken", code.getDisplayName(), Component.translatable(taken.getName()));
			return;
		}
		target.key().setKey(code);
		saveKeys();
		if (target.entry() != null && target.entry().needsKey() && !target.entry().on().getAsBoolean()) {
			target.entry().set().accept(true);
			PvpTricksMod.config.save();
		}
		ok("pvptricks.cmd.bind.set", code.getDisplayName(), target.name());
	}

	private static void bindDel(String module) {
		if (module.isEmpty()) {
			usage("pvptricks.cmd.bind.usage");
			return;
		}
		Target target = find(module, t -> t.key() != null, "pvptricks.cmd.bind.nokey", name -> "bind del " + name);
		if (target == null) return;
		target.key().setKey(InputConstants.UNKNOWN);
		saveKeys();
		ok("pvptricks.cmd.bind.del", target.name());
	}

	private static void saveKeys() {
		KeyMapping.resetMapping();
		Minecraft.getInstance().options.save();
	}

	// ------------------------------------------------------------------ moduły

	static List<Target> targets() {
		Map<String, Target> all = new LinkedHashMap<>();
		Map<String, KeyMapping> keys = HudPanels.keys();
		for (ClickGuiScreen.Entry e : ClickGuiScreen.entries()) all.put(e.nameKey(), new Target(e.nameKey(), e, keys.get(e.nameKey())));
		keys.forEach((name, key) -> all.putIfAbsent(name, new Target(name, null, key)));
		return new ArrayList<>(all.values());
	}

	/** Moduły o dokładnie takiej nazwie albo aliasie, a gdy ich nie ma, zawierające ten fragment. */
	private static List<Target> matching(String typed) {
		String folded = Aliases.fold(typed);
		if (folded.isEmpty()) return List.of();
		List<Target> all = targets();
		List<Target> exact = all.stream().filter(t -> Aliases.exact(t.nameKey(), t.name(), folded)).toList();
		return !exact.isEmpty() ? exact : all.stream().filter(t -> Aliases.matches(t.nameKey(), t.name(), folded)).toList();
	}

	/**
	 * Jeden moduł po nazwie albo aliasie. Gdy to niemożliwe, wypisuje dlaczego i zwraca null.
	 *
	 * @param command poprawiona komenda dla podanej nazwy, do przycisków
	 */
	private static Target find(String typed, Predicate<Target> usable, String unusableKey, UnaryOperator<String> command) {
		List<Target> found = matching(typed);
		List<Target> good = found.stream().filter(usable).toList();
		if (good.size() == 1) return good.getFirst();
		if (found.isEmpty()) {
			List<String> close = Aliases.closest(typed, targets().stream().filter(usable).toList(),
					t -> Aliases.names(t.nameKey(), t.name())).stream().map(Target::name).toList();
			MutableComponent out = Component.translatable("pvptricks.cmd.module.unknown", typed).withStyle(ChatFormatting.YELLOW);
			if (!close.isEmpty()) out.append(" ").append(didYouMean(close, command));
			say(out);
		} else if (good.isEmpty()) {
			error(unusableKey, found.getFirst().name());
		} else {
			error("pvptricks.cmd.module.many", typed, choices(good.stream().map(Target::name).toList(), command));
		}
		return null;
	}

	private static void toggle(String module) {
		if (module.isEmpty()) {
			usage("pvptricks.cmd.toggle.usage");
			return;
		}
		Target target = find(module, Target::canToggle, "pvptricks.cmd.toggle.keyonly", name -> "toggle " + name);
		if (target == null) return;
		boolean on = !target.entry().on().getAsBoolean();
		target.entry().set().accept(on);
		PvpTricksMod.config.save();
		say(Component.translatable(on ? "pvptricks.msg.on" : "pvptricks.msg.off", target.name())
				.withStyle(on ? ChatFormatting.GREEN : ChatFormatting.GRAY));
	}

	// ------------------------------------------------------------------ ustawienia

	/** Moduł z początku tekstu i to, gdzie się kończy (nazwy mają spacje); null, gdy nie zgadza się dokładnie żaden. */
	record Prefix<T>(T value, int words) {
	}

	/** Najdłuższy początek słów, który jest dokładną nazwą albo aliasem jednego modułu z ustawieniami. */
	static Prefix<Target> modulePrefix(String[] words, int max) {
		List<Target> all = targets().stream().filter(t -> !t.settings().isEmpty()).toList();
		for (int n = Math.min(max, words.length); n > 0; n--) {
			String folded = Aliases.fold(join(words, 0, n));
			List<Target> exact = folded.isEmpty() ? List.of() : all.stream().filter(t -> Aliases.exact(t.nameKey(), t.name(), folded)).toList();
			if (exact.size() == 1) return new Prefix<>(exact.getFirst(), n);
		}
		return null;
	}

	static Prefix<ClickGuiScreen.Setting> settingPrefix(Target module, String[] words, int max) {
		for (int n = Math.min(max, words.length); n > 0; n--) {
			String folded = Aliases.fold(join(words, 0, n));
			for (ClickGuiScreen.Setting s : module.settings()) {
				if (!folded.isEmpty() && s.exact(folded)) return new Prefix<>(s, n);
			}
		}
		return null;
	}

	/** ";set moduł ustawienie wartość"; bez wartości pokazuje obecną. */
	private static void set(String[] a) {
		String[] w = Arrays.copyOfRange(a, 1, a.length);
		if (w.length < 2) {
			usage("pvptricks.cmd.set.usage");
			return;
		}
		Prefix<Target> module = modulePrefix(w, w.length - 1);
		if (module == null) {
			// Bez dokładnej nazwy: fragment pierwszego słowa, jak w reszcie komend.
			Target target = find(w[0], t -> !t.settings().isEmpty(), "pvptricks.cmd.set.nosettings", name -> "set " + name + " " + rest(w, 1));
			if (target == null) return;
			module = new Prefix<>(target, 1);
		}
		Target target = module.value();
		String[] tail = Arrays.copyOfRange(w, module.words(), w.length);
		Prefix<ClickGuiScreen.Setting> setting = settingPrefix(target, tail, tail.length);
		if (setting == null) setting = settingByFragment(target, tail);
		if (setting == null) return;
		ClickGuiScreen.Setting s = setting.value();
		String value = rest(tail, setting.words());
		if (value.isEmpty()) {
			info("pvptricks.cmd.set.shown", target.name(), s.shown(), s.range());
			return;
		}
		if (!s.put(value)) {
			error("pvptricks.cmd.set.bad", value, target.name(), s.name(), s.range());
			return;
		}
		PvpTricksMod.config.save();
		ok("pvptricks.cmd.set.done", target.name(), s.shown());
	}

	private static Prefix<ClickGuiScreen.Setting> settingByFragment(Target target, String[] tail) {
		// Ostatnie słowo to zwykle wartość; bez niej cały tekst jest nazwą.
		int words = Math.max(1, tail.length - 1);
		String typed = join(tail, 0, words);
		String folded = Aliases.fold(typed);
		List<ClickGuiScreen.Setting> found = folded.isEmpty() ? List.of() : target.settings().stream().filter(s -> s.matches(folded)).toList();
		if (found.size() == 1) return new Prefix<>(found.getFirst(), words);
		UnaryOperator<String> command = name -> ("set " + target.name() + " " + name + " " + rest(tail, words)).trim();
		if (!found.isEmpty()) {
			error("pvptricks.cmd.module.many", typed, choices(found.stream().map(ClickGuiScreen.Setting::name).toList(), command));
			return null;
		}
		List<String> close = Aliases.closest(typed, target.settings(), ClickGuiScreen.Setting::names).stream().map(ClickGuiScreen.Setting::name).toList();
		MutableComponent out = Component.translatable("pvptricks.cmd.set.unknown", target.name(), typed,
				String.join(", ", target.settings().stream().map(ClickGuiScreen.Setting::name).toList())).withStyle(ChatFormatting.YELLOW);
		if (!close.isEmpty()) out.append(" ").append(didYouMean(close, command));
		say(out);
		return null;
	}

	// ------------------------------------------------------------------ profile

	private static void profile(String[] a) {
		String what = a.length < 2 ? "list" : sub(a[1]);
		String name = rest(a, 2);
		switch (what == null ? "" : what) {
			case "list" -> {
				List<String> names = Profiles.list();
				if (names.isEmpty()) info("pvptricks.cmd.profile.empty", PvpTricksMod.config.commandPrefix);
				else info("pvptricks.cmd.profile.list", String.join(", ", names));
			}
			case "save" -> {
				if (!Profiles.valid(name)) {
					usage("pvptricks.cmd.profile.usage");
					return;
				}
				boolean replaced = Profiles.exists(name);
				try {
					Profiles.save(name);
					ok(replaced ? "pvptricks.cmd.profile.replaced" : "pvptricks.cmd.profile.saved", name);
				} catch (IOException e) {
					failedProfile(name, e);
				}
			}
			case "load" -> {
				if (name.isEmpty()) usage("pvptricks.cmd.profile.usage");
				else if (profileExists(name, "load")) loadProfile(name);
			}
			case "del" -> {
				if (name.isEmpty()) {
					usage("pvptricks.cmd.profile.usage");
				} else if (profileExists(name, "del")) {
					try {
						Profiles.delete(name);
						ok("pvptricks.cmd.profile.deleted", name);
					} catch (IOException e) {
						failedProfile(name, e);
					}
				}
			}
			case "server" -> profileServer(name);
			default -> usage("pvptricks.cmd.profile.usage");
		}
	}

	private static boolean profileExists(String name, String what) {
		if (Profiles.exists(name)) return true;
		MutableComponent out = Component.translatable("pvptricks.cmd.profile.unknown", name).withStyle(ChatFormatting.YELLOW);
		List<String> close = Aliases.closest(name, Profiles.list(), p -> List.of(p));
		// Przycisk nigdy niczego nie kasuje: przy usuwaniu nazwę trzeba wpisać samemu.
		if (!close.isEmpty() && !what.equals("del")) out.append(" ").append(didYouMean(close, p -> "profile " + what + " " + p));
		say(out);
		return false;
	}

	static void loadProfile(String name) {
		try {
			Profiles.load(name);
			ok("pvptricks.cmd.profile.loaded", name);
		} catch (IOException e) {
			failedProfile(name, e);
		}
	}

	private static void failedProfile(String name, IOException e) {
		PvpTricksMod.LOGGER.warn("Profil {}: {}", name, e.toString());
		say(Component.translatable("pvptricks.cmd.profile.failed", name).withStyle(ChatFormatting.RED));
	}

	/** Profil wczytywany sam po wejściu na ten serwer. */
	private static void profileServer(String name) {
		String place = Session.place();
		if (place == null) return;
		Map<String, String> servers = PvpTricksMod.config.profileServers;
		if (name.isEmpty()) {
			String now = servers.get(Session.key(place));
			if (now == null) info("pvptricks.cmd.profile.server.none", place, PvpTricksMod.config.commandPrefix);
			else info("pvptricks.cmd.profile.server.now", place, now);
		} else if (!Profiles.exists(name) && isOff(name)) {
			servers.remove(Session.key(place));
			PvpTricksMod.config.save();
			ok("pvptricks.cmd.profile.server.off", place);
		} else if (profileExists(name, "server")) {
			servers.put(Session.key(place), name);
			PvpTricksMod.config.save();
			ok("pvptricks.cmd.profile.server.set", place, name);
		}
	}

	// ------------------------------------------------------------------ reszta

	private static void friend(String[] a) {
		String what = a.length < 2 ? "list" : sub(a[1]);
		String name = a.length < 3 ? "" : a[2];
		switch (what == null ? "" : what) {
			case "list" -> {
				List<String> names = Friends.list();
				if (names.isEmpty()) info("pvptricks.cmd.friend.empty");
				else info("pvptricks.cmd.friend.list", names.size(), String.join(", ", names));
			}
			case "add" -> {
				if (name.isEmpty()) usage("pvptricks.cmd.friend.usage");
				else if (Friends.add(name)) ok("pvptricks.msg.friend.added", name);
				else error("pvptricks.cmd.friend.noadd", name);
			}
			case "del" -> {
				if (name.isEmpty()) usage("pvptricks.cmd.friend.usage");
				else if (Friends.remove(name)) ok("pvptricks.msg.friend.removed", name);
				else error("pvptricks.cmd.friend.nodel", name);
			}
			default -> usage("pvptricks.cmd.friend.usage");
		}
	}

	private static void prefix(String[] a) {
		if (a.length != 2 || !Config.validPrefix(a[1])) {
			usage("pvptricks.cmd.prefix.usage");
			return;
		}
		PvpTricksMod.config.commandPrefix = a[1];
		PvpTricksMod.config.save();
		ok("pvptricks.cmd.prefix.set", a[1]);
	}

	private static void help() {
		String p = PvpTricksMod.config.commandPrefix;
		MutableComponent out = Component.translatable("pvptricks.cmd.help").withStyle(ChatFormatting.WHITE);
		for (String line : new String[] {"toggle", "bind.list", "bind.set", "bind.del", "set", "profile", "profile.server", "friend", "prefix"}) {
			out.append("\n ").append(Component.translatable("pvptricks.cmd.help." + line, p).withStyle(ChatFormatting.GRAY));
		}
		say(out);
	}

	private static void ok(String key, Object... args) {
		say(Component.translatable(key, args).withStyle(ChatFormatting.GREEN));
	}

	private static void info(String key, Object... args) {
		say(Component.translatable(key, args).withStyle(ChatFormatting.WHITE));
	}

	private static void error(String key, Object... args) {
		say(Component.translatable(key, args).withStyle(ChatFormatting.YELLOW));
	}

	private static void usage(String key) {
		error(key, PvpTricksMod.config.commandPrefix);
	}

	private static void say(Component text) {
		Minecraft client = Minecraft.getInstance();
		if (client.player == null) return;
		client.player.sendSystemMessage(Component.literal("[Shake] ").withColor(Theme.accent(0) & 0xFFFFFF).append(text));
	}
}
