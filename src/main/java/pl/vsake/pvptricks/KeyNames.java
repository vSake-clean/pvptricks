package pl.vsake.pvptricks;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;

/** Nazwy klawiszy wpisywane w komendach ("x", "rshift", "mysz4", "num5", "[") na nazwy z gry. */
public final class KeyNames {
	private static final Map<String, String> SHORT = new HashMap<>();

	private KeyNames() {
	}

	private static void add(String id, String... names) {
		for (String name : names) SHORT.put(name, id);
	}

	static {
		add("keyboard.left.shift", "lshift", "shift", "leftshift", "lewyshift");
		add("keyboard.right.shift", "rshift", "rightshift", "prawyshift");
		add("keyboard.left.control", "lctrl", "ctrl", "leftctrl", "lcontrol", "lewyctrl");
		add("keyboard.right.control", "rctrl", "rightctrl", "rcontrol", "prawyctrl");
		add("keyboard.left.alt", "lalt", "alt", "leftalt", "lewyalt");
		add("keyboard.right.alt", "ralt", "altgr", "rightalt", "prawyalt");
		add("keyboard.space", "spacja");
		add("keyboard.caps.lock", "caps", "capslock");
		add("keyboard.page.up", "pageup", "pgup");
		add("keyboard.page.down", "pagedown", "pgdn", "pgdown");
		add("keyboard.insert", "ins");
		add("keyboard.delete", "del");
		add("keyboard.minus", "-");
		add("keyboard.equal", "=", "equals");
		add("keyboard.left.bracket", "[");
		add("keyboard.right.bracket", "]");
		add("keyboard.backslash", "\\");
		add("keyboard.semicolon", ";");
		add("keyboard.apostrophe", "'");
		add("keyboard.grave.accent", "`", "~", "tylda", "grave");
		add("keyboard.comma", ",");
		add("keyboard.period", ".", "kropka");
		add("keyboard.slash", "/");
		add("mouse.left", "lpm", "lmb", "mouse1", "mysz1");
		add("mouse.right", "ppm", "rmb", "mouse2", "mysz2");
		add("mouse.middle", "spm", "śpm", "mmb", "mouse3", "mysz3");
		for (int i = 4; i <= 8; i++) add("mouse." + i, "mouse" + i, "mysz" + i, "m" + i, "mb" + i);
		for (int i = 0; i <= 9; i++) add("keyboard.keypad." + i, "num" + i, "numpad" + i, "kp" + i);
		add("keyboard.keypad.add", "num+");
		add("keyboard.keypad.subtract", "num-");
		add("keyboard.keypad.multiply", "num*");
		add("keyboard.keypad.divide", "num/");
		add("keyboard.keypad.period", "num.");
		add("keyboard.keypad.enter", "numenter");
	}

	/** Klawisz z wpisanej nazwy; null: nie ma takiego albo nie może być bindem. */
	public static InputConstants.Key key(String typed) {
		String id = id(typed);
		if (id.isEmpty()) return null;
		try {
			InputConstants.Key key = InputConstants.getKey(id);
			// Escape zamyka ekrany, więc nie może być bindem.
			return key.equals(InputConstants.UNKNOWN) || id.equals("key.keyboard.escape") ? null : key;
		} catch (IllegalArgumentException e) {
			return null;
		}
	}

	/** Inny bind, który siedzi na tym klawiszu; null: wolny. */
	public static KeyMapping takenBy(KeyMapping self) {
		return takenBy(self, KeyMappingHelper.getBoundKeyOf(self));
	}

	/** Inny bind niż self na podanym klawiszu; null: wolny. */
	public static KeyMapping takenBy(KeyMapping self, InputConstants.Key code) {
		if (code.equals(InputConstants.UNKNOWN)) return null;
		for (KeyMapping other : Minecraft.getInstance().options.keyMappings) {
			if (other != self && !other.isUnbound() && other.matches(code) && !needsF3(other)) return other;
		}
		return null;
	}

	/** Skróty debugowania (F3+C itd.) działają tylko z F3, więc samego klawisza nie zajmują. */
	private static boolean needsF3(KeyMapping key) {
		String name = key.getName();
		return name.startsWith("key.debug.") && !name.equals("key.debug.overlay") && !name.equals("key.debug.modifier");
	}

	/** Wolne klawisze do podpowiedzi. */
	public static List<String> free() {
		List<String> names = new ArrayList<>();
		for (char c = 'a'; c <= 'z'; c++) names.add(String.valueOf(c));
		String mouse = Commands.polish() ? "mysz" : "mouse";
		names.addAll(List.of(mouse + 4, mouse + 5));
		for (int i = 0; i <= 9; i++) names.add("num" + i);
		for (int i = 1; i <= 12; i++) names.add("f" + i);
		names.addAll(List.of("rshift", "rctrl", "ralt", "lalt", "home", "end", "insert", "delete", "pageup", "pagedown",
				"-", "=", "[", "]", "\\", ";", "'", ",", ".", "/", "`"));
		names.removeIf(name -> key(name) == null || takenBy(null, key(name)) != null);
		return names;
	}

	/** Nazwa dla InputConstants.getKey, np. "key.keyboard.x". Nie sprawdza, czy taki klawisz istnieje. */
	public static String id(String typed) {
		String s = typed.toLowerCase(Locale.ROOT);
		String known = SHORT.get(s);
		if (known != null) return "key." + known;
		if (s.startsWith("key.")) return s;
		// Liczby dłuższe niż jedna cyfra gra czyta jako surowe kody klawiszy.
		return s.length() > 1 && s.chars().allMatch(Character::isDigit) ? "" : "key.keyboard." + s;
	}
}
