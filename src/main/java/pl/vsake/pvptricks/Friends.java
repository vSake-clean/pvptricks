package pl.vsake.pvptricks;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Lista przyjaciół (po nicku, bez rozróżniania wielkości liter). Mod w przyjaciół nie celuje
 * (wsparcie celowania, auto mace, hity z powietrza) i nie wysyła w nich ataku: kliknięcie
 * z celownikiem na przyjacielu kończy się samym machnięciem ręką.
 */
public final class Friends {
	/** Tak daleko klawisz "przyjaciel" szuka gracza, na którego patrzysz. */
	private static final double KEY_RANGE = 160.0;
	/** Gdy linia wzroku nie trafia w żaden hitbox: najbliższy celownikowi gracz w takim kącie. */
	private static final double KEY_CONE_DEG = 6.0;
	/** Pchnięcie włócznią trafia wszystkich na linii: tak daleko szukamy na niej przyjaciela. */
	private static final double STAB_RANGE = 5.0;
	private static final long MESSAGE_GAP_NANOS = 1_500_000_000L;
	private static final int MAX_NAME = 32;

	/** Nicki małymi literami; zbiór podmieniany w całości przy każdej zmianie listy. */
	private static volatile Set<String> names = Set.of();
	private static long lastMessage;

	private Friends() {
	}

	/** Po wczytaniu configu i po każdej zmianie listy. */
	public static void reload() {
		Set<String> set = new HashSet<>();
		for (String name : PvpTricksMod.config.friends) set.add(key(name));
		names = Set.copyOf(set);
	}

	private static String key(String name) {
		return name.trim().toLowerCase(Locale.ROOT);
	}

	/** Czy nick jest na liście (niezależnie od tego, czy lista jest włączona). */
	public static boolean has(String name) {
		return name != null && names.contains(key(name));
	}

	public static List<String> list() {
		List<String> sorted = new ArrayList<>(PvpTricksMod.config.friends);
		sorted.sort(String.CASE_INSENSITIVE_ORDER);
		return sorted;
	}

	/** Przyjaciel, którego mod ma teraz oszczędzać: gracz z listy, a lista jest włączona. */
	public static boolean is(Entity entity) {
		return PvpTricksMod.config.friendsOn && entity instanceof Player player && has(player.getScoreboardName());
	}

	/** Czy atak w ten cel ma nie wyjść. */
	public static boolean blocksHit(Entity target) {
		return PvpTricksMod.config.friendsBlockHits && is(target);
	}

	public static boolean add(String name) {
		String clean = name == null ? "" : name.trim();
		if (clean.isEmpty() || clean.length() > MAX_NAME || clean.contains(" ") || has(clean)) return false;
		PvpTricksMod.config.friends.add(clean);
		changed();
		return true;
	}

	public static boolean remove(String name) {
		if (name == null) return false;
		String key = key(name);
		boolean removed = PvpTricksMod.config.friends.removeIf(friend -> key(friend).equals(key));
		if (removed) changed();
		return removed;
	}

	/** @return true, jeśli gracz jest teraz przyjacielem */
	public static boolean toggle(String name) {
		if (has(name)) {
			remove(name);
			return false;
		}
		return add(name);
	}

	private static void changed() {
		reload();
		PvpTricksMod.config.save();
	}

	/** Klawisz "przyjaciel": dodaje albo usuwa gracza, na którego patrzysz. */
	public static void key(Minecraft client) {
		LocalPlayer player = client.player;
		if (player == null || client.level == null) return;
		Player target = lookedAt(client, player);
		if (target == null) {
			player.sendOverlayMessage(Component.translatable("pvptricks.msg.friend.none").withStyle(ChatFormatting.YELLOW));
			return;
		}
		String name = target.getScoreboardName();
		boolean friend = toggle(name);
		player.sendOverlayMessage(friend
				? Component.translatable("pvptricks.msg.friend.added", name).withStyle(ChatFormatting.AQUA)
				: Component.translatable("pvptricks.msg.friend.removed", name).withStyle(ChatFormatting.GRAY));
	}

	/** Gracz, w którego hitbox trafia linia wzroku (najbliższy), a bez trafienia - najbliższy celownikowi. */
	private static Player lookedAt(Minecraft client, LocalPlayer player) {
		Vec3 eye = player.getEyePosition(1f);
		Vec3 look = player.getViewVector(1f);
		Vec3 end = eye.add(look.scale(KEY_RANGE));
		Player hit = null, near = null;
		double hitDistance = Double.MAX_VALUE;
		double nearCos = Math.cos(Math.toRadians(KEY_CONE_DEG));
		for (AbstractClientPlayer other : client.level.players()) {
			if (other == player || !other.isAlive() || other.isSpectator()) continue;
			AABB box = other.getBoundingBox().inflate(0.1);
			Vec3 to = box.getCenter().subtract(eye);
			double distance = to.length();
			if (distance > KEY_RANGE || distance < 1e-3) continue;
			if (box.clip(eye, end).isPresent() && distance < hitDistance) {
				hitDistance = distance;
				hit = other;
			}
			double cos = to.dot(look) / distance;
			if (cos > nearCos) {
				nearCos = cos;
				near = other;
			}
		}
		return hit != null ? hit : near;
	}

	/**
	 * Pchnięcie włócznią (zwykłe albo z lunge swapa) serwer liczy po linii wzroku i trafia nim każdego,
	 * kto na niej stoi. Gdy stoi na niej przyjaciel, pchnięcie w ogóle nie wychodzi.
	 */
	public static boolean blocksStab(Minecraft client) {
		Config cfg = PvpTricksMod.config;
		LocalPlayer player = client.player;
		if (!cfg.friendsOn || !cfg.friendsBlockHits || player == null || client.level == null || names.isEmpty()) return false;
		boolean spear = player.getMainHandItem().has(DataComponents.PIERCING_WEAPON)
				|| (LungeSwap.active() && LungeSwap.findSpear(player.getInventory()) >= 0);
		if (!spear) return false;
		Vec3 eye = player.getEyePosition(1f);
		Vec3 end = eye.add(player.getViewVector(1f).scale(STAB_RANGE));
		for (AbstractClientPlayer other : client.level.players()) {
			if (other == player || !other.isAlive() || !is(other)) continue;
			AABB box = other.getBoundingBox().inflate(0.3);
			if (box.contains(eye) || box.clip(eye, end).isPresent()) {
				blocked(client, other);
				return true;
			}
		}
		return false;
	}

	/** Krótka informacja, czemu hit nie wyszedł (nie częściej niż co półtorej sekundy). */
	public static void blocked(Minecraft client, Entity target) {
		long now = System.nanoTime();
		if (client.player == null || now - lastMessage < MESSAGE_GAP_NANOS) return;
		lastMessage = now;
		client.player.sendOverlayMessage(Component.translatable("pvptricks.msg.friend.blocked",
				target instanceof Player player ? player.getScoreboardName() : target.getName().getString())
				.withStyle(ChatFormatting.AQUA));
	}

	/** Gwiazdka przy nicku przyjaciela nad głową. */
	public static Component decorate(Entity entity, Component name) {
		if (!PvpTricksMod.config.friendsTag || !is(entity) || entity == Minecraft.getInstance().player) return name;
		return Component.empty().append(Component.literal("★ ").withStyle(ChatFormatting.AQUA)).append(name);
	}
}
