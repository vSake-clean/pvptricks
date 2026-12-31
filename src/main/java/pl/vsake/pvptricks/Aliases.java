package pl.vsake.pvptricks;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;

/**
 * Inne nazwy modułów (angielskie, potoczne, z innych klientów) dla wyszukiwarki ClickGUI i komend.
 * Porównanie nie patrzy na wielkość liter, polskie znaki ani spacje: "auto aim" = "autoaim".
 */
public final class Aliases {
	private static final Map<String, List<String>> NAMES = new HashMap<>();

	private Aliases() {
	}

	private static void add(String nameKey, String... names) {
		NAMES.put("pvptricks." + nameKey, List.of(names));
	}

	static {
		add("name.kb", "kb", "knockback", "velocity", "odrzut", "kb displacement");
		add("name.swap", "attribute swap", "attr swap", "weapon swap", "zamiana broni");
		add("name.lunge", "lunge", "spear swap", "wlocznia");
		add("name.ldir", "lunge direction", "lunge displacement", "kierunek lunge");
		add("name.tick", "tick sync", "fire tick", "poison tick", "ogien", "trucizna");
		add("name.shield", "shield timing", "shield", "tarcza");
		add("name.crit", "crit", "crits", "criticals", "auto crit", "krytyk", "kryty");
		add("name.axe", "axe swap", "shield breaker", "auto axe", "topor");
		add("name.stun", "stun slam", "stun", "shield slam");
		add("name.cart", "tnt cart", "cart bow", "tnt minecart", "minecart", "wagonik");
		add("name.mlg", "mlg", "water mlg", "water clutch", "clutch", "no fall", "nofall", "auto water", "wiadro");
		add("name.autototem", "totem", "auto totem", "offhand");
		add("name.antimiss", "anti miss", "no miss", "miss");
		add("name.dtap", "double tap", "dtap", "totem pop");
		add("name.autosprint", "sprint", "auto sprint", "toggle sprint");
		add("name.autopearl", "auto pearl", "escape pearl", "ucieczka perla");
		add("name.bridgeassist", "bridge", "bridge assist", "mostek", "bridging");
		add("name.scaffold", "scaffold", "safe walk", "safewalk", "eagle", "auto bridge");
		add("name.wind", "wind charge", "wind jump", "wind");
		add("name.pearl", "wind pearl", "pearl boost");
		add("name.pearlpath", "pearl path", "trajectories", "trajectory", "pearl prediction", "tor perly");
		add("name.pearlstrike", "pearl strike", "pearl player", "pearl aim");
		add("name.pearlfollow", "pearl follow", "pearl chase", "auto follow pearl");
		add("name.elytra", "elytra swap", "chest swap", "chestplate swap");
		add("name.escape", "elytra escape", "escape", "ucieczka");
		add("name.spearmace", "spear mace", "spear macing");
		add("name.backstab", "backstab", "elytra mace", "elytra backstab");
		add("name.e360", "360", "easy 360", "neo", "neo jump", "parkour", "parcour", "parkur");
		add("name.edge", "edge jump", "auto parkour", "auto parcour", "auto parkur", "parkour", "parcour", "parkur", "auto jump", "edge");
		add("name.jumpcheck", "jump check", "jump prediction", "parkour", "parcour", "parkur", "doskok");
		add("name.bedpearl", "bed pearl", "bedwars", "bed", "lozko");
		add("name.automace", "auto mace", "mace", "mace aura", "slam");
		add("name.macechest", "mace chestplate", "mace armor", "auto chestplate", "napiersnik");
		add("name.aim", "aim", "auto aim", "aim assist", "aimbot", "aim bot", "lock on", "celowanie");
		add("name.trigger", "triggerbot", "trigger bot", "trigger", "auto click", "auto clicker", "autoclicker", "1.8 pvp", "spam click");
		add("name.friends", "friends", "friend", "przyjaciel", "znajomi", "whitelist");
		add("name.esp", "esp", "player esp", "wallhack", "wh", "tracers");
		add("name.health", "health tags", "hp", "health", "nametags", "name tags", "zycie");
		add("name.storageesp", "storage esp", "chest esp", "skrzynie");
		add("name.itemesp", "item esp", "drops", "przedmioty");
		add("name.blockesp", "block esp", "xray", "x ray", "ores", "bed esp", "rudy");
		add("name.freelook", "freelook", "free look", "perspective", "perspektywa", "rozgladanie", "obracanie kamery", "360 look");
		add("name.freecam", "freecam", "free camera", "kamera");
		add("name.cosmicsky", "cosmic sky", "sky", "niebo", "galaxy");
		add("name.norender", "no render", "no hurt cam", "no fire", "low fire", "anti blind");
		add("name.fullbright", "fullbright", "full bright", "gamma", "night vision", "jasnosc");
		add("name.hitfx", "hit color", "hit effect", "damage numbers", "damage indicator");
		add("name.crosshair", "crosshair", "custom crosshair");
		add("name.zoom", "zoom", "zoomify", "ok zoom", "przyblizenie", "lupa");
		add("name.keystrokes", "keystrokes", "keys hud", "klawisze", "wasd");
		add("name.potions", "potion hud", "effects", "potions", "mikstury");
		add("name.inventory", "inventory hud", "eq", "plecak");
		add("name.coords", "coords", "coordinates", "xyz", "kordy", "koordy");
		add("name.combo", "combo counter", "combo");
		add("name.proxy", "proxy", "socks5", "vpn", "ip");
		add("name.web", "web", "auto web", "cobweb", "web trap", "webtrap", "pajeczyna", "siec");
		add("name.autocrystal", "auto crystal", "crystal", "crystal aura", "ca", "end crystal", "krysztal", "detonacja");
		add("name.anchor", "anchor", "auto anchor", "anchor aura", "respawn anchor", "kotwica");
		add("name.antiweb", "anti web", "no web", "web escape", "anti cobweb");
		add("name.autoshield", "auto shield", "auto block", "auto tarcza", "shield block");
		add("name.refill", "refill", "auto refill", "hotbar refill", "restock", "replenish", "uzupelnianie");
		add("name.gapple", "gapple", "auto gapple", "auto gap", "auto eat", "golden apple", "jablko", "zlote jablko");
		add("name.macealarm", "mace alarm", "mace alert", "mace warning", "mace warn");
		add("name.killfx", "kill effect", "kill effects", "kill fx", "sakura", "death effect", "kill");
		add("name.autoarmor", "auto armor", "auto armour", "autozbroja", "auto zbroja", "best armor", "zbroja");
		add("name.clutch", "clutch", "block clutch", "auto clutch", "anti void", "antivoid", "no fall", "nofall", "bridge save", "ratunek");
		add("name.bowaim", "bow aim", "bow aimbot", "bow assist", "luk", "celownik luku", "arrow lead", "crossbow aim", "kusza");
		add("name.armorhud", "armor hud", "armour hud", "armor status", "durability", "wytrzymalosc", "wytrzymalosc zbroi", "zbroja hud");
		add("name.targethud", "target hud", "targethud", "enemy hud", "przeciwnik", "totem counter", "totem pops", "licznik totemow");
		add("name.cooldowns", "cooldown hud", "cooldowns", "cooldown", "pearl cooldown", "cd", "odliczanie");
		add("name.chatlog", "chat log", "chat logger", "log chat", "save chat", "log czatu", "zapisz czat", "zapisywanie czatu", "historia czatu", "czat", "chat");
		// Ustawienia, do komendy ";set".
		add("gapple.health", "hp", "zycie");
		add("trigger.cps", "kliki", "clicks", "tempo");
		add("trigger.spread", "odstep", "interval", "rozrzut", "jitter");
		add("gapple.notch", "notch hp", "enchanted hp");
		add("gui.module", "click gui", "clickgui", "gui", "menu", "theme", "motyw");
		add("gui.watermark", "watermark", "logo");
		add("hud.header", "hud", "status", "module list", "array list", "arraylist");
		add("bind.gui", "gui", "click gui", "menu");
		add("bind.friend", "friend", "add friend", "przyjaciel");
	}

	public static List<String> of(String nameKey) {
		return NAMES.getOrDefault(nameKey, List.of());
	}

	/** Małe litery bez polskich znaków, spacji i znaków przestankowych. */
	public static String fold(String text) {
		String s = Normalizer.normalize(text.toLowerCase(Locale.ROOT).replace('ł', 'l'), Normalizer.Form.NFD);
		StringBuilder out = new StringBuilder(s.length());
		for (int i = 0; i < s.length(); i++) {
			char c = s.charAt(i);
			if (Character.isLetterOrDigit(c)) out.append(c);
		}
		return out.toString();
	}

	/** Nazwa i wszystkie aliasy. */
	static List<String> names(String nameKey, String shownName) {
		List<String> names = new ArrayList<>(of(nameKey));
		names.add(shownName);
		return names;
	}

	/** Pozycje najbliższe tekstowi z literówką; pusta lista, gdy żadna nie jest dość podobna. */
	static <T> List<T> closest(String typed, List<T> from, Function<T, List<String>> names) {
		String folded = fold(typed);
		int best = folded.length() < 3 ? 0 : folded.length() < 6 ? 1 : 2;
		List<T> found = new ArrayList<>();
		if (best == 0) return found;
		for (T item : from) {
			int d = Integer.MAX_VALUE;
			for (String name : names.apply(item)) d = Math.min(d, distance(folded, fold(name)));
			if (d > best) continue;
			if (d < best) found.clear();
			best = d;
			found.add(item);
		}
		return found;
	}

	/** Ile liter trzeba dodać, usunąć, zmienić albo zamienić miejscami z sąsiednią. */
	static int distance(String a, String b) {
		int[][] d = new int[a.length() + 1][b.length() + 1];
		for (int i = 0; i <= a.length(); i++) d[i][0] = i;
		for (int j = 0; j <= b.length(); j++) d[0][j] = j;
		for (int i = 1; i <= a.length(); i++) {
			for (int j = 1; j <= b.length(); j++) {
				int same = a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1;
				d[i][j] = Math.min(Math.min(d[i - 1][j], d[i][j - 1]) + 1, d[i - 1][j - 1] + same);
				if (i > 1 && j > 1 && a.charAt(i - 1) == b.charAt(j - 2) && a.charAt(i - 2) == b.charAt(j - 1)) {
					d[i][j] = Math.min(d[i][j], d[i - 2][j - 2] + 1);
				}
			}
		}
		return d[a.length()][b.length()];
	}

	/** @param folded szukany tekst po {@link #fold} */
	public static boolean matches(String nameKey, String shownName, String folded) {
		if (fold(shownName).contains(folded)) return true;
		for (String alias : of(nameKey)) if (fold(alias).contains(folded)) return true;
		return false;
	}

	public static boolean exact(String nameKey, String shownName, String folded) {
		if (fold(shownName).equals(folded)) return true;
		for (String alias : of(nameKey)) if (fold(alias).equals(folded)) return true;
		return false;
	}
}
