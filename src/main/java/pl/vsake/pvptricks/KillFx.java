package pl.vsake.pvptricks;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.gizmos.TextGizmo;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Kill effect: poznaje, że zabiłeś gracza, i odpala w tym miejscu efekt ({@link KillBloom}), napis i dźwięk.
 * Śmierć widać na trzy sposoby: przeciwnik ma 0 HP, serwer pisze o niej na czacie, pasku albo w tytule
 * ({@link KillMessage}), albo ranny przeciwnik nagle znika lub wraca uleczony gdzie indziej.
 */
public final class KillFx {
	/** Tyle ticków po twoim trafieniu śmierć liczy się jako twoje zabójstwo. */
	private static final int CREDIT = 100;
	/** Śmierć i wiadomość o niej przychodzą osobno: przez tyle ticków to wciąż to samo zabójstwo. */
	private static final int SAME_KILL = 20;
	/** Zniknięcie liczy się po tylu tickach, żeby najpierw doszła wiadomość albo twój własny teleport. */
	private static final int VANISH_WAIT = 4;
	private static final double JUMP = 8;
	private static final float LOW_HP = 6;
	private static final long TEXT_MS = 2400;
	private static final int PINK = 0xFFB3D9;
	private static final String[] LINES = {"gg", "skill issue ♡", "uwu", "ez", "papa ✿"};

	private static final class Hit {
		Player player;
		/** Ostatnie miejsce sprzed śmierci; po teleporcie na spawn się nie zmienia. */
		Vec3 pos;
		float hp;
		int age;
		int vanished;
		boolean dead;
	}

	private record Text(Vec3 pos, String text, long born) {
	}

	private static final Map<String, Hit> HITS = new HashMap<>();
	/** Nick -> tick ostatniego zaliczonego zabójstwa. */
	private static final Map<String, Integer> DONE = new HashMap<>();
	private static final List<Text> TEXTS = new ArrayList<>();
	private static final RandomSource RANDOM = RandomSource.create();
	private static ClientLevel level;
	private static Vec3 myPos;
	private static int ticks;
	private static int myJump = -100;
	private static int streak;

	private KillFx() {
	}

	/** Z attack: trafiony gracz. */
	public static void onAttack(Entity target) {
		if (!PvpTricksMod.config.killFx || !(target instanceof Player player) || !player.isAlive()) return;
		if (player == Minecraft.getInstance().player || justKilled(player.getScoreboardName(), SAME_KILL)) return;
		Hit hit = HITS.computeIfAbsent(player.getScoreboardName(), name -> new Hit());
		hit.player = player;
		hit.pos = player.position();
		hit.hp = player.getHealth();
		hit.age = hit.vanished = 0;
		hit.dead = false;
	}

	/** Pakiet obrażeń: liczą się też strzały, spear i inne trafienia, które nie idą przez zwykły atak. */
	public static void onDamaged(Entity victim, DamageSource source) {
		if (source.getEntity() != null && source.getEntity() == Minecraft.getInstance().player) onAttack(victim);
	}

	/** Twój kryształ albo anchor: gracze w zasięgu wybuchu też są trafieni. */
	public static void onBlast(Minecraft client, Vec3 center) {
		if (!PvpTricksMod.config.killFx || client.level == null) return;
		for (Player other : client.level.players()) {
			if (other != client.player && other.position().distanceToSqr(center) < 100) onAttack(other);
		}
	}

	/** Serwer pokazał śmierć gracza (0 HP albo animacja), choćby w tym samym ticku już go uleczył. */
	public static void onDying(Entity entity) {
		if (HITS.isEmpty() || !(entity instanceof Player player)) return;
		Hit hit = HITS.get(player.getScoreboardName());
		if (hit != null) hit.dead = true;
	}

	/** Zginąłeś: seria od nowa. Osobno, bo przy natychmiastowym respawnie tick tego nie zobaczy. */
	public static void onOwnDeath() {
		streak = 0;
	}

	/** Czat od serwera, pasek akcji i tytuły. */
	public static void onMessage(Component message) {
		Minecraft client = Minecraft.getInstance();
		LocalPlayer me = client.player;
		if (!PvpTricksMod.config.killFx || me == null || client.level == null || me.connection == null) return;
		String text = message.getString();
		if (!KillMessage.relevant(text, me.getScoreboardName(), HITS.keySet())) return;
		List<String> online = new ArrayList<>();
		for (PlayerInfo info : me.connection.getListedOnlinePlayers()) online.add(info.getProfile().name());
		KillMessage.Result result = KillMessage.parse(text, me.getScoreboardName(), HITS.keySet(), online);
		switch (result.kind()) {
			case KILL -> killed(client, me, result);
			case OTHER -> HITS.remove(result.victim());
			case DEATH -> streak = 0;
			case NONE -> {
			}
		}
	}

	private static void killed(Minecraft client, LocalPlayer me, KillMessage.Result result) {
		String name = result.victim();
		// Bez nicku ("Zabiłeś już tego gracza"): chodzi o tego, kogo trafiłeś ostatnio.
		if (name == null) name = lastHit();
		if (name != null) {
			if (justKilled(name, SAME_KILL)) return;
			Hit hit = HITS.get(name);
			if (hit != null) {
				kill(client.level, name, hit.pos);
				return;
			}
		}
		// Serwer podał twój nick, ale trafienia mod nie widział (np. śmierć w pustce po zepchnięciu).
		// Pasek akcji potrafi powtarzać to samo zdanie przez parę sekund, stąd dłuższa przerwa.
		String key = name == null ? "" : name;
		if (!result.named() && name == null || justKilled(key, CREDIT)) return;
		Vec3 pos = me.position().add(me.getViewVector(1f).multiply(1, 0, 1).normalize().scale(3));
		for (Player other : client.level.players()) {
			if (other.getScoreboardName().equals(name) && other.position().distanceToSqr(me.position()) < 24 * 24) pos = other.position();
		}
		DONE.put(key, ticks);
		kill(client.level, name, pos);
	}

	private static String lastHit() {
		String best = null;
		int age = Integer.MAX_VALUE;
		for (Map.Entry<String, Hit> e : HITS.entrySet()) {
			if (e.getValue().age < age) {
				age = e.getValue().age;
				best = e.getKey();
			}
		}
		return best;
	}

	private static boolean justKilled(String name, int within) {
		Integer at = DONE.get(name);
		return at != null && ticks - at < within;
	}

	public static void tick(Minecraft client) {
		ClientLevel world = client.level;
		LocalPlayer me = client.player;
		if (world == null || me == null) return;
		ticks++;
		if (world != level) {
			level = world;
			HITS.clear();
			myJump = ticks;
		}
		if (myPos != null && myPos.distanceToSqr(me.position()) > JUMP * JUMP) myJump = ticks;
		myPos = me.position();
		if (me.isDeadOrDying()) streak = 0;
		KillBloom.warmUp();
		if (HITS.isEmpty()) return;

		Iterator<Map.Entry<String, Hit>> it = HITS.entrySet().iterator();
		List<Map.Entry<String, Vec3>> killed = null;
		while (it.hasNext()) {
			Map.Entry<String, Hit> entry = it.next();
			Hit hit = entry.getValue();
			if (hit.dead || hit.player.isDeadOrDying() || vanishedDead(me, hit)) {
				if (killed == null) killed = new ArrayList<>();
				killed.add(Map.entry(entry.getKey(), hit.pos));
				it.remove();
			} else if (++hit.age > CREDIT) {
				it.remove();
			}
		}
		if (killed != null) for (Map.Entry<String, Vec3> k : killed) kill(world, k.getKey(), k.getValue());
	}

	/** Serwer bez wiadomości: ranny znika z bliska albo pojawia się daleko, już uleczony. */
	private static boolean vanishedDead(LocalPlayer me, Hit hit) {
		Player p = hit.player;
		boolean here = !p.isRemoved() && p.position().distanceToSqr(hit.pos) < JUMP * JUMP;
		if (here) {
			hit.pos = p.position();
			hit.hp = p.getHealth();
			hit.vanished = 0;
			return false;
		}
		if (++hit.vanished != VANISH_WAIT || ticks - myJump <= VANISH_WAIT + 2 || hit.hp > LOW_HP) return false;
		// Wyszedł z serwera: to nie zabójstwo. Rzucił perłę: jest dalej, ale nikt go nie uleczył.
		if (me.connection.getPlayerInfo(p.getUUID()) == null) return false;
		return p.isRemoved() || p.getHealth() >= hit.hp + 8;
	}

	private static void kill(ClientLevel world, String name, Vec3 pos) {
		if (name != null) {
			HITS.remove(name);
			DONE.put(name, ticks);
		}
		streak++;
		celebrate(world, name, pos, streak);
	}

	/** Efekt parę kratek przed tobą, bez zabijania kogokolwiek. */
	public static void preview(Minecraft client) {
		if (client.level == null || client.player == null) return;
		Vec3 ahead = client.player.getViewVector(1f).multiply(1, 0, 1);
		if (ahead.lengthSqr() < 1.0e-4) ahead = new Vec3(0, 0, 1);
		celebrate(client.level, client.player.getScoreboardName(), client.player.position().add(ahead.normalize().scale(4)), Math.max(1, streak));
	}

	private static void celebrate(ClientLevel world, String name, Vec3 pos, int count) {
		Config cfg = PvpTricksMod.config;
		KillBloom.spawn(pos.add(0, 1, 0), floorBelow(world, pos), cfg.killFxPetals, cfg.killFxStyle.shader(RANDOM.nextInt(1 << 16)));
		String text = switch (cfg.killFxText) {
			case NICK -> (name == null ? "" : name + " ") + "✿ x" + count;
			case SKILL -> LINES[1];
			case RANDOM -> LINES[RANDOM.nextInt(LINES.length)];
			case NONE -> null;
		};
		if (text != null) TEXTS.add(new Text(pos.add(0, 1.5, 0), text, System.currentTimeMillis()));
		if (cfg.killFxSound) {
			world.playLocalSound(pos.x, pos.y, pos.z, SoundEvents.CHERRY_LEAVES_BREAK, SoundSource.PLAYERS, 1.5f, 1.1f, false);
			world.playLocalSound(pos.x, pos.y, pos.z, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 2f, 1.3f, false);
		}
	}

	/** Wysokość podłogi pod ofiarą; NaN, gdy w pobliżu nie ma na czym leżeć. */
	private static double floorBelow(ClientLevel world, Vec3 pos) {
		LocalPlayer me = Minecraft.getInstance().player;
		HitResult hit = world.clip(new ClipContext(pos.add(0, 0.6, 0), pos.add(0, -5, 0), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, me));
		return hit.getType() == HitResult.Type.MISS ? Double.NaN : hit.getLocation().y;
	}

	/** Co klatkę: napis wyskakuje, unosi się i gaśnie. Efekt rysuje się sam. */
	public static void frame() {
		if (TEXTS.isEmpty()) return;
		long now = System.currentTimeMillis();
		TEXTS.removeIf(t -> now - t.born() > TEXT_MS);
		LocalPlayer me = Minecraft.getInstance().player;
		if (me == null) return;
		try {
			for (Text t : TEXTS) {
				float ms = now - t.born(), age = ms / TEXT_MS;
				int alpha = Math.max(16, Math.round(255 * Math.min(1f, (1f - age) / 0.3f)));
				// Z daleka napis rośnie, żeby dało się go przeczytać.
				float size = (float) Math.clamp(0.3 + 0.045 * me.position().distanceTo(t.pos()), 0.45, 1.6);
				Gizmos.billboardText(t.text(), t.pos().add(0, 0.9 * (1 - Math.pow(1 - age, 3)), 0),
						TextGizmo.Style.forColorAndCentered(alpha << 24 | PINK).withScale(size * pop(ms / 260f))).setAlwaysOnTop();
			}
		} catch (IllegalStateException e) {
			// Poza klatką renderowania gra nie przyjmuje tekstu.
		}
	}

	/** Od zera, z lekkim przerostem i powrotem do 1. */
	static float pop(float x) {
		if (x >= 1f) return 1f;
		float t = Math.max(0f, x) - 1f;
		return Math.max(0.02f, 1f + 2.7f * t * t * t + 1.7f * t * t);
	}

	public static void reset() {
		HITS.clear();
		DONE.clear();
		TEXTS.clear();
		KillBloom.clear();
		level = null;
		myPos = null;
		streak = 0;
	}
}
