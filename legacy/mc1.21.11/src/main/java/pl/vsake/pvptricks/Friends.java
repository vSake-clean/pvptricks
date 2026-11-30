package pl.vsake.pvptricks;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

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
		return PvpTricksMod.config.friendsOn && entity instanceof PlayerEntity player && has(player.getNameForScoreboard());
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
	public static void key(MinecraftClient client) {
		ClientPlayerEntity player = client.player;
		if (player == null || client.world == null) return;
		PlayerEntity target = lookedAt(client, player);
		if (target == null) {
			player.sendMessage(Text.translatable("pvptricks.msg.friend.none").formatted(Formatting.YELLOW), true);
			return;
		}
		String name = target.getNameForScoreboard();
		boolean friend = toggle(name);
		player.sendMessage(friend
				? Text.translatable("pvptricks.msg.friend.added", name).formatted(Formatting.AQUA)
				: Text.translatable("pvptricks.msg.friend.removed", name).formatted(Formatting.GRAY), true);
	}

	/** Gracz, w którego hitbox trafia linia wzroku (najbliższy), a bez trafienia - najbliższy celownikowi. */
	private static PlayerEntity lookedAt(MinecraftClient client, ClientPlayerEntity player) {
		Vec3d eye = player.getCameraPosVec(1f);
		Vec3d look = player.getRotationVec(1f);
		Vec3d end = eye.add(look.multiply(KEY_RANGE));
		PlayerEntity hit = null, near = null;
		double hitDistance = Double.MAX_VALUE;
		double nearCos = Math.cos(Math.toRadians(KEY_CONE_DEG));
		for (AbstractClientPlayerEntity other : client.world.getPlayers()) {
			if (other == player || !other.isAlive() || other.isSpectator()) continue;
			Box box = other.getBoundingBox().expand(0.1);
			Vec3d to = box.getCenter().subtract(eye);
			double distance = to.length();
			if (distance > KEY_RANGE || distance < 1e-3) continue;
			if (box.raycast(eye, end).isPresent() && distance < hitDistance) {
				hitDistance = distance;
				hit = other;
			}
			double cos = to.dotProduct(look) / distance;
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
	public static boolean blocksStab(MinecraftClient client) {
		Config cfg = PvpTricksMod.config;
		ClientPlayerEntity player = client.player;
		if (!cfg.friendsOn || !cfg.friendsBlockHits || player == null || client.world == null || names.isEmpty()) return false;
		boolean spear = player.getMainHandStack().contains(DataComponentTypes.PIERCING_WEAPON)
				|| (LungeSwap.active() && LungeSwap.findSpear(player.getInventory()) >= 0);
		if (!spear) return false;
		Vec3d eye = player.getCameraPosVec(1f);
		Vec3d end = eye.add(player.getRotationVec(1f).multiply(STAB_RANGE));
		for (AbstractClientPlayerEntity other : client.world.getPlayers()) {
			if (other == player || !other.isAlive() || !is(other)) continue;
			Box box = other.getBoundingBox().expand(0.3);
			if (box.contains(eye) || box.raycast(eye, end).isPresent()) {
				blocked(client, other);
				return true;
			}
		}
		return false;
	}

	/** Krótka informacja, czemu hit nie wyszedł (nie częściej niż co półtorej sekundy). */
	public static void blocked(MinecraftClient client, Entity target) {
		long now = System.nanoTime();
		if (client.player == null || now - lastMessage < MESSAGE_GAP_NANOS) return;
		lastMessage = now;
		client.player.sendMessage(Text.translatable("pvptricks.msg.friend.blocked",
				target instanceof PlayerEntity player ? player.getNameForScoreboard() : target.getName().getString())
				.formatted(Formatting.AQUA), true);
	}

	/** Gwiazdka przy nicku przyjaciela nad głową. */
	public static Text decorate(Entity entity, Text name) {
		if (!PvpTricksMod.config.friendsTag || !is(entity) || entity == MinecraftClient.getInstance().player) return name;
		return Text.empty().append(Text.literal("★ ").formatted(Formatting.AQUA)).append(name);
	}
}
