package pl.vsake.pvptricks;

import java.text.Normalizer;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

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
		add("name.trigger", "triggerbot", "trigger bot", "trigger", "auto click", "auto clicker", "autoclicker");
		add("name.friends", "friends", "friend", "przyjaciel", "znajomi", "whitelist");
		add("name.esp", "esp", "player esp", "wallhack", "wh", "tracers");
		add("name.health", "health tags", "hp", "health", "nametags", "name tags", "zycie");
		add("name.storageesp", "storage esp", "chest esp", "skrzynie");
		add("name.itemesp", "item esp", "drops", "przedmioty");
		add("name.blockesp", "block esp", "xray", "x ray", "ores", "bed esp", "rudy");
		add("name.freecam", "freecam", "free camera", "kamera");
		add("name.cosmicsky", "cosmic sky", "sky", "niebo", "galaxy");
		add("name.norender", "no render", "no hurt cam", "no fire", "low fire", "anti blind");
		add("name.fullbright", "fullbright", "full bright", "gamma", "night vision", "jasnosc");
		add("name.hitfx", "hit color", "hit effect", "damage numbers", "damage indicator");
		add("name.crosshair", "crosshair", "custom crosshair");
		add("name.zoom", "zoom", "zoomify", "ok zoom", "przyblizenie", "lupa");
		add("name.keystrokes", "keystrokes", "keys hud", "klawisze", "wasd");
		add("name.potions", "potion hud", "effects", "potions", "mikstury");
		add("name.inventory", "inventory hud", "armor hud", "eq", "plecak");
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
