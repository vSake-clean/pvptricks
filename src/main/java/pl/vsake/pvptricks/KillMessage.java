package pl.vsake.pvptricks;

import java.text.Normalizer;
import java.util.Collection;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Czyta z wiadomości serwera, kto kogo zabił: "vSake (+20) pokonał Steve", "Steve został zabity przez vSake",
 * "Player Steve was killed by vSake", "You killed Steve", "Zabiłeś już tego gracza". Wiele serwerów PvP nigdy nie
 * pokazuje śmierci przeciwnika (od razu go leczy i przenosi), więc wiadomość jest wtedy jedynym śladem.
 */
public final class KillMessage {
	public enum Kind {
		/** Ty zabiłeś; victim bywa null, gdy wiadomość nie podaje nicku. */
		KILL,
		/** Ktoś inny zabił gracza, którego trafiłeś. */
		OTHER,
		/** Ty zginąłeś. */
		DEATH,
		NONE
	}

	/** @param named wiadomość podaje twój nick jako zabójcę */
	public record Result(Kind kind, String victim, boolean named) {
	}

	private static final Result NONE = new Result(Kind.NONE, null, false);
	/** Małe litery ozdobne, którymi serwery piszą rangi i nagłówki. */
	private static final String FANCY = "ᴀʙᴄᴅᴇꜰɢʜɪᴊᴋʟᴍɴᴏᴘǫʀꜱᴛᴜᴠᴡʏᴢłŁᴌ";
	private static final String PLAIN = "abcdefghijklmnopqrstuvwyzlll";

	private static final String VERB_PL = "pokona|zabi|zamordowa|wyeliminowa|zgladzi|wykonczy|unicestwi";
	private static final String VERB_EN = "killed|murdered|eliminated|defeated|assassinated|executed|slaughtered";
	private static final Pattern ACTIVE = Pattern.compile("\\b(?:(?:" + VERB_PL + ")la?|" + VERB_EN + "|slew)\\b");
	private static final Pattern PASSIVE = Pattern.compile("\\b(?:(?:pokonan|zabit|zamordowan|wyeliminowan|zgladzon|wykonczon|unicestwion)[yai]|"
			+ VERB_EN + "|slain)\\b");
	private static final Pattern YOU = Pattern.compile("\\b(?:(?:" + VERB_PL + ")l[ea]s|you(?:'ve| have)? (?:just )?(?:" + VERB_EN + "|slain|slew))\\b");
	/** Strona bierna: po tym słowie stoi zabójca. */
	private static final Pattern BY = Pattern.compile("\\b(?:przez|by|z rak|z reki)\\b");
	private static final Pattern BE = Pattern.compile("\\b(?:zosta[lj]a?|was|were|been|got)\\b");
	private static final Pattern DIED = Pattern.compile("\\b(?:zgin(?:al|ela)|umarla?|wypadla?|spadla?|splon(?:al|ela)|padla?|died|fell|burned|drowned|suffocated)\\b");

	/** "Fog » zabiłeś": tak wygląda też czyjaś wypowiedź, a nie tylko wiadomość serwera. */
	private static final Pattern SPEECH = Pattern.compile("[a-z0-9_]{3,16}\\s*[»×›:>]\\s");

	private KillMessage() {
	}

	/** Szybki odsiew: czy wiadomość w ogóle może dotyczyć twojej walki (pasek akcji przychodzi nawet co tick). */
	public static boolean relevant(String message, String me, Collection<String> hits) {
		String text = plain(message);
		if (text.contains(me.toLowerCase(Locale.ROOT)) || YOU.matcher(text).find()) return true;
		for (String name : hits) if (text.contains(name.toLowerCase(Locale.ROOT))) return true;
		return false;
	}

	/**
	 * @param me twój nick
	 * @param hits gracze, których ostatnio trafiłeś
	 * @param online inni gracze na serwerze
	 */
	public static Result parse(String message, String me, Collection<String> hits, Collection<String> online) {
		String text = plain(message);
		String self = me.toLowerCase(Locale.ROOT);

		Matcher you = YOU.matcher(text);
		if (you.find()) {
			// Nick przed "zabiłeś" to ktoś, kto pisze na czacie, a nie serwer.
			String before = text.substring(0, you.start());
			if (word(before, self, 0) >= 0 || first(before, online, self) != null || first(before, hits, self) != null) return NONE;
			String after = text.substring(you.end());
			String victim = first(after, hits, self);
			if (victim == null && SPEECH.matcher(before).find()) return NONE;
			return new Result(Kind.KILL, victim != null ? victim : first(after, online, self), false);
		}

		int at = word(text, self, 0);
		if (at < 0) return other(text, hits, online);
		String before = text.substring(0, at), after = text.substring(at + self.length());

		// Linia ze znakiem śmierci: ofiara, dowolny żartobliwy tekst i zabójca
		boolean skull = text.startsWith("☠") || text.startsWith("💀");

		// "Steve został zabity przez vSake"
		Matcher by = BY.matcher(before);
		int marker = -1;
		while (by.find()) marker = by.start();
		if (marker >= 0 && before.length() - marker <= 34) {
			String subject = before.substring(0, marker);
			boolean sure = PASSIVE.matcher(subject).find();
			String victim = only(subject, hits, online);
			if (victim != null && (sure || contains(hits, victim) && (skull || BE.matcher(subject).find() || DIED.matcher(subject).find()))) return new Result(Kind.KILL, victim, true);
			return victim == null && sure && first(subject, online, self) == null ? new Result(Kind.KILL, null, true) : NONE;
		}

		if (skull && !before.substring(1).isBlank()) {
			String victim = only(before, hits, online);
			return victim != null && contains(hits, victim) ? new Result(Kind.KILL, victim, true) : NONE;
		}

		// "vSake (+20) pokonał Steve"
		Matcher active = ACTIVE.matcher(after);
		if (active.find() && active.start() <= 30 && !BE.matcher(after.substring(0, active.start())).find()) {
			if (first(before, online, self) != null || first(before, hits, self) != null) return NONE;
			String rest = after.substring(active.end());
			String victim = first(rest, hits, self);
			return new Result(Kind.KILL, victim != null ? victim : first(rest, online, self), true);
		}

		// "vSake ⚔ Steve": sam znak między nickami; tylko z kimś, kogo przed chwilą trafiłeś
		String target = first(after, hits, self);
		if (target != null && before.isBlank()) {
			String gap = after.substring(0, word(after, target.toLowerCase(Locale.ROOT), 0));
			if (gap.length() <= 16 && gap.codePoints().anyMatch(c -> "⚔🗡☠💀🏹➜➔→".codePoints().anyMatch(x -> x == c))) return new Result(Kind.KILL, target, true);
		}

		if (ACTIVE.matcher(before).find()) return new Result(Kind.DEATH, null, false);
		boolean dead = DIED.matcher(after).find() || BE.matcher(after).find() && PASSIVE.matcher(after).find();
		return dead && first(before, online, self) == null ? new Result(Kind.DEATH, null, false) : NONE;
	}

	/** Trafionego przez ciebie gracza dobił ktoś inny. */
	private static Result other(String text, Collection<String> hits, Collection<String> online) {
		for (String victim : hits) {
			int at = word(text, victim.toLowerCase(Locale.ROOT), 0);
			if (at < 0) continue;
			String before = text.substring(0, at), after = text.substring(at + victim.length());
			boolean finished = ACTIVE.matcher(before).find() && first(before, online, victim) != null
					|| PASSIVE.matcher(after).find() && BY.matcher(after).find() && first(after, online, victim) != null;
			if (finished) return new Result(Kind.OTHER, victim, false);
		}
		return NONE;
	}

	/** Bez kolorów, polskich znaków i ozdobnych liter, małymi literami. */
	static String plain(String message) {
		StringBuilder out = new StringBuilder(message.length());
		String text = Normalizer.normalize(message, Normalizer.Form.NFD);
		for (int i = 0; i < text.length(); i++) {
			char c = text.charAt(i);
			if (c == '§') {
				i++;
			} else if (Character.getType(c) != Character.NON_SPACING_MARK) {
				int fancy = FANCY.indexOf(c);
				out.append(fancy >= 0 ? PLAIN.charAt(fancy) : Character.toLowerCase(c));
			}
		}
		return out.toString();
	}

	private static boolean contains(Collection<String> names, String name) {
		for (String n : names) if (n.equalsIgnoreCase(name)) return true;
		return false;
	}

	/** Nick, który stoi w tekście najwcześniej. */
	private static String first(String text, Collection<String> names, String except) {
		String best = null;
		int at = Integer.MAX_VALUE;
		for (String name : names) {
			if (name.equalsIgnoreCase(except)) continue;
			int i = word(text, name.toLowerCase(Locale.ROOT), 0);
			if (i >= 0 && i < at) {
				at = i;
				best = name;
			}
		}
		return best;
	}

	/** Jedyny nick w tekście; null, gdy nie ma żadnego albo jest ich więcej (wtedy ktoś to pisze na czacie). */
	private static String only(String text, Collection<String> hits, Collection<String> online) {
		String found = null;
		for (Collection<String> names : java.util.List.of(hits, online)) {
			for (String name : names) {
				if (word(text, name.toLowerCase(Locale.ROOT), 0) < 0 || name.equalsIgnoreCase(found)) continue;
				if (found != null) return null;
				found = name;
			}
		}
		return found;
	}

	/** Miejsce całego nicku w tekście (nie kawałka dłuższego nicku) albo -1. */
	private static int word(String text, String name, int from) {
		if (name.isEmpty()) return -1;
		for (int i = text.indexOf(name, from); i >= 0; i = text.indexOf(name, i + 1)) {
			int end = i + name.length();
			if ((i == 0 || !nick(text.charAt(i - 1))) && (end == text.length() || !nick(text.charAt(end)))) return i;
		}
		return -1;
	}

	private static boolean nick(char c) {
		return c == '_' || c >= '0' && c <= '9' || c >= 'a' && c <= 'z';
	}
}
