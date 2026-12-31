package pl.vsake.pvptricks;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.function.Predicate;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.chat.Component;

/** Podpowiedzi do komend moda: co można wpisać w miejscu kursora. Listę rysuje gra, jak po "/". */
public final class CommandHints {
	private CommandHints() {
	}

	/** @param more po tej części komendy jest jeszcze następna; tip null: bez opisu po najechaniu */
	public record Option(String text, boolean more, Component tip) {
		Option(String text, boolean more) {
			this(text, more, null);
		}
	}

	/**
	 * @param start odkąd podpowiedź zastępuje tekst
	 * @param ready komenda jest już kompletna, więc Enter ma ją wykonać, a nie wybierać podpowiedź
	 */
	public record Hints(int start, List<Option> options, boolean ready) {
		private static final Hints NONE = new Hints(0, List.of(), true);

		public boolean more(String text) {
			return options.stream().anyMatch(o -> o.more() && o.text().equals(text));
		}
	}

	private static int skipSpaces(String text, int at) {
		while (at < text.length() && text.charAt(at) == ' ') at++;
		return at;
	}

	/** @param text wiadomość od prefiksu do kursora */
	public static Hints of(String text) {
		int at = skipSpaces(text, PvpTricksMod.config.commandPrefix.length());
		int end = text.indexOf(' ', at);
		if (end < 0) {
			String typed = text.substring(at);
			String word = typed.isEmpty() ? null : Commands.word(typed);
			// Bez niczego więcej działają: help oraz listy (bind, friend, profil).
			boolean ready = word != null && !word.equals("toggle") && !word.equals("set") && !word.equals("prefix");
			return words(at, typed, Commands.words(), ready, "help");
		}
		String command = Commands.word(text.substring(at, end));
		int arg = skipSpaces(text, end);
		return command == null ? Hints.NONE : switch (command) {
			case "toggle" -> modules(text, arg, Commands.Target::canToggle, false);
			case "bind" -> bind(text, arg);
			case "set" -> set(text, arg);
			case "profile" -> profile(text, arg);
			case "friend" -> friend(text, arg);
			default -> Hints.NONE;
		};
	}

	/** Słowa zaczynające się od wpisanego; last: te, po których nic już nie ma. */
	private static Hints words(int start, String typed, List<String> words, boolean ready, String... last) {
		List<Option> options = new ArrayList<>();
		for (String word : words) {
			if (word.startsWith(typed.toLowerCase(Locale.ROOT))) options.add(new Option(word, !List.of(last).contains(word)));
		}
		return new Hints(start, options, ready);
	}

	/** Moduły pasujące do nazwy albo aliasu, najlepsze na górze. */
	private static Hints modules(String text, int start, Predicate<Commands.Target> usable, boolean more) {
		String typed = text.substring(start);
		String folded = Aliases.fold(typed);
		record Found(Option option, int rank) {
		}
		List<Found> found = new ArrayList<>();
		if (typed.isEmpty() || !folded.isEmpty()) {
			for (Commands.Target t : Commands.targets()) {
				if (!usable.test(t) || !Aliases.matches(t.nameKey(), t.name(), folded)) continue;
				String name = Aliases.fold(t.name());
				int rank = typed.isEmpty() ? 2 : Aliases.exact(t.nameKey(), t.name(), folded) ? 0 : name.startsWith(folded) ? 1 : name.contains(folded) ? 2 : 3;
				found.add(new Found(new Option(t.name(), more), rank));
			}
		}
		found.sort(Comparator.comparingInt(Found::rank));
		boolean ready = !more && found.stream().filter(f -> f.rank() == 0).count() == 1;
		return new Hints(start, found.stream().map(Found::option).toList(), ready);
	}

	private static Hints bind(String text, int arg) {
		int end = text.indexOf(' ', arg);
		if (end < 0) {
			String typed = text.substring(arg);
			return words(arg, typed, List.of("set", "del", "list"), "list".equals(Commands.sub(typed)), "list");
		}
		String sub = Commands.sub(text.substring(arg, end));
		int next = skipSpaces(text, end);
		if ("del".equals(sub)) return modules(text, next, t -> t.key() != null && !t.key().isUnbound(), false);
		if (!"set".equals(sub)) return Hints.NONE;
		int keyEnd = text.indexOf(' ', next);
		if (keyEnd >= 0) return modules(text, skipSpaces(text, keyEnd), t -> t.key() != null, false);
		String typed = text.substring(next).toLowerCase(Locale.ROOT);
		List<Option> keys = KeyNames.free().stream().filter(k -> k.startsWith(typed)).map(k -> new Option(k, true)).toList();
		return new Hints(next, keys, false);
	}

	private static Hints friend(String text, int arg) {
		int end = text.indexOf(' ', arg);
		if (end < 0) {
			String typed = text.substring(arg);
			return words(arg, typed, List.of("add", "del", "list"), "list".equals(Commands.sub(typed)), "list");
		}
		int next = skipSpaces(text, end);
		return switch (Commands.sub(text.substring(arg, end))) {
			case "add" -> names(text, next, online());
			case "del" -> names(text, next, Friends.list());
			case null, default -> Hints.NONE;
		};
	}

	private static List<String> online() {
		Minecraft client = Minecraft.getInstance();
		if (client.player == null) return List.of();
		String me = client.player.getGameProfile().name();
		return client.player.connection.getListedOnlinePlayers().stream().map(PlayerInfo::getProfile).map(p -> p.name())
				.filter(name -> !name.equals(me) && !Friends.has(name)).sorted(String.CASE_INSENSITIVE_ORDER).toList();
	}

	/** Nicki i profile: te, które zawierają wpisany tekst, zaczynające się od niego na górze. */
	private static Hints names(String text, int start, List<String> names) {
		String typed = text.substring(start).toLowerCase(Locale.ROOT);
		List<Option> options = names.stream().filter(n -> n.toLowerCase(Locale.ROOT).contains(typed))
				.sorted(Comparator.comparing(n -> !n.toLowerCase(Locale.ROOT).startsWith(typed))).map(n -> new Option(n, false)).toList();
		return new Hints(start, options, names.stream().anyMatch(n -> n.equalsIgnoreCase(typed)));
	}

	private static Hints profile(String text, int arg) {
		int end = text.indexOf(' ', arg);
		if (end < 0) {
			String typed = text.substring(arg);
			boolean pl = Commands.polish();
			String list = pl ? "lista" : "list";
			String sub = Commands.sub(typed);
			return words(arg, typed, pl ? List.of("wczytaj", "zapisz", "serwer", "usun", list) : List.of("load", "save", "server", "del", list),
					"list".equals(sub) || "server".equals(sub), list);
		}
		int next = skipSpaces(text, end);
		return switch (Commands.sub(text.substring(arg, end))) {
			// Przy "zapisz" bez podpowiedzi: Enter na cudzej nazwie nadpisałby istniejący profil.
			case "load", "del" -> names(text, next, Profiles.list());
			case "server" -> {
				List<String> names = new ArrayList<>(Profiles.list());
				names.add(Commands.polish() ? "wył" : "off");
				yield names(text, next, names);
			}
			case null, default -> Hints.NONE;
		};
	}

	/** ";set moduł ustawienie wartość", gdzie moduł i ustawienie mogą mieć spacje w nazwie. */
	private static Hints set(String text, int arg) {
		String typed = text.substring(arg);
		boolean spaceAfter = typed.endsWith(" ");
		String[] words = typed.isBlank() ? new String[0] : typed.trim().split(" +");
		int complete = spaceAfter ? words.length : words.length - 1;
		Commands.Prefix<Commands.Target> module = Commands.modulePrefix(words, complete);
		if (module != null) {
			Hints inside = settings(text, arg, module, words, complete);
			if (inside != null) return inside;
		}
		return modules(text, arg, t -> !t.settings().isEmpty(), true);
	}

	/** Pozycja słowa o podanym numerze, licząc od start. */
	private static int wordStart(String text, int start, int number) {
		int at = start;
		for (int i = 0; i < number; i++) {
			int space = text.indexOf(' ', at);
			if (space < 0) return text.length();
			at = skipSpaces(text, space);
		}
		return at;
	}

	private static Hints settings(String text, int arg, Commands.Prefix<Commands.Target> module, String[] words, int complete) {
		String[] tail = java.util.Arrays.copyOfRange(words, module.words(), words.length);
		Commands.Prefix<ClickGuiScreen.Setting> setting = Commands.settingPrefix(module.value(), tail, complete - module.words());
		if (setting != null) {
			ClickGuiScreen.Setting s = setting.value();
			int start = wordStart(text, arg, module.words() + setting.words());
			String value = text.substring(start);
			List<Option> values = s.values().stream().filter(v -> Aliases.fold(v).startsWith(Aliases.fold(value))).map(v -> new Option(v, false)).toList();
			if (!values.isEmpty() || s.accepts(value)) return new Hints(start, values, s.accepts(value));
		}
		int start = wordStart(text, arg, module.words());
		String typed = text.substring(start);
		String folded = Aliases.fold(typed);
		if (!typed.isEmpty() && folded.isEmpty()) return null;
		List<Option> options = module.value().settings().stream().filter(s -> s.matches(folded))
				.sorted(Comparator.comparing(s -> !Aliases.fold(s.name()).startsWith(folded)))
				.map(s -> new Option(s.name(), true, Component.literal(s.shown()))).toList();
		return options.isEmpty() ? null : new Hints(start, options, false);
	}
}
