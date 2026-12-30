package pl.vsake.pvptricks;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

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
