package pl.vsake.pvptricks;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Predicate;
import net.fabricmc.fabric.api.client.message.v1.ClientSendMessageEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

/**
 * Komendy na czacie z prefiksem (domyślnie ";"). Wiadomość zaczynająca się od prefiksu nigdy nie idzie
 * na serwer, także z literówką.
 */
public final class Commands {
	private Commands() {
	}

	/** @param key null: moduł bez klawisza; on null: moduł działa tylko pod klawiszem */
	private record Target(String nameKey, ClickGuiScreen.Entry entry, KeyMapping key) {
		String name() {
			return Component.translatable(nameKey).getString();
		}
	}

	public static void init() {
		ClientSendMessageEvents.ALLOW_CHAT.register(message -> {
			String prefix = PvpTricksMod.config.commandPrefix;
			if (!message.startsWith(prefix)) return true;
			try {
				run(message.substring(prefix.length()).trim());
			} catch (RuntimeException e) {
				PvpTricksMod.LOGGER.warn("Błąd w komendzie: {}", message, e);
				say(Component.translatable("pvptricks.cmd.error").withStyle(ChatFormatting.RED));
			}
			return false;
		});
	}

	private static void run(String line) {
		String[] a = line.split("\\s+");
		switch (a[0].toLowerCase(Locale.ROOT)) {
			case "bind", "bin", "binds", "b" -> bind(a);
			case "toggle", "t" -> toggle(rest(a, 1));
			case "friend", "friends", "f" -> friend(a);
			case "prefix" -> prefix(a);
			case "help", "h", "?", "" -> help();
			default -> error("pvptricks.cmd.unknown", a[0], PvpTricksMod.config.commandPrefix);
		}
	}

	private static String rest(String[] a, int from) {
		return from >= a.length ? "" : String.join(" ", Arrays.copyOfRange(a, from, a.length));
	}

	// ------------------------------------------------------------------ bindy

	private static void bind(String[] a) {
		switch (a.length < 2 ? "list" : a[1].toLowerCase(Locale.ROOT)) {
			case "list", "l" -> bindList();
			case "set", "s", "add" -> bindSet(a);
			case "del", "delete", "remove", "rm", "clear", "usun", "usuń" -> bindDel(rest(a, 2));
			default -> error("pvptricks.cmd.bind.usage", PvpTricksMod.config.commandPrefix);
		}
	}

	private static void bindList() {
		int count = 0;
		MutableComponent out = Component.translatable("pvptricks.cmd.bind.list").withStyle(ChatFormatting.WHITE);
		for (Map.Entry<String, KeyMapping> e : HudPanels.keys().entrySet()) {
			if (e.getValue().isUnbound()) continue;
			count++;
			out.append("\n ").append(Component.literal("[").append(e.getValue().getTranslatedKeyMessage()).append("] ").withStyle(ChatFormatting.AQUA))
					.append(Component.translatable(e.getKey()).withStyle(ChatFormatting.GRAY));
		}
		if (count == 0) info("pvptricks.cmd.bind.empty");
		else say(out);
	}

	private static void bindSet(String[] a) {
		if (a.length < 4) {
			error("pvptricks.cmd.bind.usage", PvpTricksMod.config.commandPrefix);
			return;
		}
		// ";bind set x moduł", a gdy pierwsze słowo nie jest klawiszem, także ";bind set moduł x".
		InputConstants.Key code = key(a[2]);
		String module = rest(a, 3);
		if (code == null) {
			code = key(a[a.length - 1]);
			module = String.join(" ", Arrays.copyOfRange(a, 2, a.length - 1));
		}
		if (code == null) {
			error("pvptricks.cmd.key.unknown", a[2]);
			return;
		}
		Target target = find(module, t -> t.key() != null, "pvptricks.cmd.bind.nokey");
		if (target == null) return;
		Minecraft client = Minecraft.getInstance();
		for (KeyMapping other : client.options.keyMappings) {
			if (other == target.key() || other.isUnbound() || !other.matches(code)) continue;
			error("pvptricks.cmd.bind.taken", code.getDisplayName(), Component.translatable(other.getName()));
			return;
		}
		target.key().setKey(code);
		saveKeys(client);
		if (target.entry() != null && target.entry().needsKey() && !target.entry().on().getAsBoolean()) {
			target.entry().set().accept(true);
			PvpTricksMod.config.save();
		}
		ok("pvptricks.cmd.bind.set", code.getDisplayName(), target.name());
	}

	private static void bindDel(String module) {
		if (module.isEmpty()) {
			error("pvptricks.cmd.bind.usage", PvpTricksMod.config.commandPrefix);
			return;
		}
		Target target = find(module, t -> t.key() != null, "pvptricks.cmd.bind.nokey");
		if (target == null) return;
		target.key().setKey(InputConstants.UNKNOWN);
		saveKeys(Minecraft.getInstance());
		ok("pvptricks.cmd.bind.del", target.name());
	}

	private static void saveKeys(Minecraft client) {
		KeyMapping.resetMapping();
		client.options.save();
	}

	private static InputConstants.Key key(String typed) {
		String id = KeyNames.id(typed);
		if (id.isEmpty()) return null;
		try {
			InputConstants.Key key = InputConstants.getKey(id);
			// Escape zamyka ekrany, więc nie może być bindem.
			return key.equals(InputConstants.UNKNOWN) || id.equals("key.keyboard.escape") ? null : key;
		} catch (IllegalArgumentException e) {
			return null;
		}
	}

	// ------------------------------------------------------------------ moduły

	private static List<Target> targets() {
		Map<String, Target> all = new LinkedHashMap<>();
		Map<String, KeyMapping> keys = HudPanels.keys();
		for (ClickGuiScreen.Entry e : ClickGuiScreen.entries()) all.put(e.nameKey(), new Target(e.nameKey(), e, keys.get(e.nameKey())));
		keys.forEach((name, key) -> all.putIfAbsent(name, new Target(name, null, key)));
		return new ArrayList<>(all.values());
	}

	/** Moduł po nazwie albo aliasie: najpierw dokładnie, potem po fragmencie. Kilka pasujących: wypisuje je. */
	private static Target find(String typed, Predicate<Target> usable, String unusableKey) {
		String folded = Aliases.fold(typed);
		List<Target> all = folded.isEmpty() ? List.of() : targets();
		List<Target> found = all.stream().filter(t -> Aliases.exact(t.nameKey(), t.name(), folded)).toList();
		if (found.stream().noneMatch(usable)) {
			List<Target> partial = all.stream().filter(t -> Aliases.matches(t.nameKey(), t.name(), folded)).toList();
			if (found.isEmpty()) found = partial;
		}
		List<Target> good = found.stream().filter(usable).toList();
		if (good.size() == 1) return good.getFirst();
		if (found.isEmpty()) error("pvptricks.cmd.module.unknown", typed);
		else if (good.isEmpty()) error(unusableKey, found.getFirst().name());
		else error("pvptricks.cmd.module.many", typed, String.join(", ", good.stream().map(Target::name).toList()));
		return null;
	}

	private static void toggle(String module) {
		if (module.isEmpty()) {
			error("pvptricks.cmd.toggle.usage", PvpTricksMod.config.commandPrefix);
			return;
		}
		Target target = find(module, t -> t.entry() != null && t.entry().on() != null, "pvptricks.cmd.toggle.keyonly");
		if (target == null) return;
		boolean on = !target.entry().on().getAsBoolean();
		target.entry().set().accept(on);
		PvpTricksMod.config.save();
		say(Component.translatable(on ? "pvptricks.msg.on" : "pvptricks.msg.off", target.name())
				.withStyle(on ? ChatFormatting.GREEN : ChatFormatting.GRAY));
	}

	// ------------------------------------------------------------------ reszta

	private static void friend(String[] a) {
		String what = a.length < 2 ? "list" : a[1].toLowerCase(Locale.ROOT);
		String name = a.length < 3 ? "" : a[2];
		switch (what) {
			case "list", "l" -> {
				List<String> names = Friends.list();
				if (names.isEmpty()) info("pvptricks.cmd.friend.empty");
				else info("pvptricks.cmd.friend.list", names.size(), String.join(", ", names));
			}
			case "add", "a" -> {
				if (name.isEmpty()) error("pvptricks.cmd.friend.usage", PvpTricksMod.config.commandPrefix);
				else if (Friends.add(name)) ok("pvptricks.msg.friend.added", name);
				else error("pvptricks.cmd.friend.noadd", name);
			}
			case "del", "delete", "remove", "rm", "usun", "usuń" -> {
				if (name.isEmpty()) error("pvptricks.cmd.friend.usage", PvpTricksMod.config.commandPrefix);
				else if (Friends.remove(name)) ok("pvptricks.msg.friend.removed", name);
				else error("pvptricks.cmd.friend.nodel", name);
			}
			default -> error("pvptricks.cmd.friend.usage", PvpTricksMod.config.commandPrefix);
		}
	}

	private static void prefix(String[] a) {
		if (a.length != 2 || !Config.validPrefix(a[1])) {
			error("pvptricks.cmd.prefix.usage", PvpTricksMod.config.commandPrefix);
			return;
		}
		PvpTricksMod.config.commandPrefix = a[1];
		PvpTricksMod.config.save();
		ok("pvptricks.cmd.prefix.set", a[1]);
	}

	private static void help() {
		String p = PvpTricksMod.config.commandPrefix;
		MutableComponent out = Component.translatable("pvptricks.cmd.help").withStyle(ChatFormatting.WHITE);
		for (String line : new String[] {"bind.list", "bind.set", "bind.del", "toggle", "friend", "prefix"}) {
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

	private static void say(Component text) {
		Minecraft client = Minecraft.getInstance();
		if (client.player == null) return;
		client.player.sendSystemMessage(Component.literal("[Shake] ").withColor(Theme.accent(0) & 0xFFFFFF).append(text));
	}
}
