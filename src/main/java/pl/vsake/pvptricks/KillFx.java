package pl.vsake.pvptricks;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.gizmos.TextGizmo;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

/** Kill effect: płatki sakury, napis i dźwięk w miejscu śmierci gracza, którego przed chwilą trafiłeś. */
public final class KillFx {
	/** Tyle ticków po twoim trafieniu śmierć liczy się jako twoje zabójstwo. */
	private static final int CREDIT = 100;
	private static final int BURST_TICKS = 5;
	private static final long TEXT_MS = 2200;
	private static final int PINK = 0xFF9FCF;
	private static final String[] LINES = {"gg", "skill issue ♡", "uwu", "ez", "papa ✿"};

	private static final class Burst {
		final Vec3 pos;
		int left = BURST_TICKS;

		Burst(Vec3 pos) {
			this.pos = pos;
		}
	}

	private record Text(Vec3 pos, String text, long born) {
	}

	private static final Map<Integer, Integer> HITS = new HashMap<>();
	private static final List<Burst> BURSTS = new ArrayList<>();
	private static final List<Text> TEXTS = new ArrayList<>();
	private static final RandomSource RANDOM = RandomSource.create();
	private static int streak;

	private KillFx() {
	}

	/** Z attack: trafiony gracz. */
	public static void onAttack(Entity target) {
		if (PvpTricksMod.config.killFx && target instanceof Player player && player.isAlive()) HITS.put(player.getId(), CREDIT);
	}

	/** Twój kryształ albo anchor: gracze w zasięgu wybuchu też są trafieni. */
	public static void onBlast(Minecraft client, Vec3 center) {
		if (!PvpTricksMod.config.killFx || client.level == null) return;
		for (Player other : client.level.players()) {
			if (other != client.player && other.position().distanceToSqr(center) < 100) onAttack(other);
		}
	}

	public static void tick(Minecraft client) {
		ClientLevel world = client.level;
		if (world == null || client.player == null) return;
		if (client.player.isDeadOrDying()) streak = 0;
		Iterator<Map.Entry<Integer, Integer>> it = HITS.entrySet().iterator();
		while (it.hasNext()) {
			Map.Entry<Integer, Integer> hit = it.next();
			if (world.getEntity(hit.getKey()) instanceof Player victim && victim.isDeadOrDying()) {
				it.remove();
				streak++;
				if (PvpTricksMod.config.killFx) celebrate(world, victim);
			} else if (hit.getValue() <= 1) {
				it.remove();
			} else {
				hit.setValue(hit.getValue() - 1);
			}
		}
		BURSTS.removeIf(b -> {
			petals(client, b.pos, Math.max(1, PvpTricksMod.config.killFxPetals / BURST_TICKS));
			return --b.left <= 0;
		});
	}

	private static void celebrate(ClientLevel world, Player victim) {
		Config cfg = PvpTricksMod.config;
		Vec3 pos = victim.position();
		BURSTS.add(new Burst(pos.add(0, 1, 0)));
		String text = switch (cfg.killFxText) {
			case NICK -> victim.getScoreboardName() + " ✿ x" + streak;
			case SKILL -> LINES[1];
			case RANDOM -> LINES[RANDOM.nextInt(LINES.length)];
			case NONE -> null;
		};
		if (text != null) TEXTS.add(new Text(pos.add(0, 1.6, 0), text, System.currentTimeMillis()));
		if (cfg.killFxSound) {
			world.playLocalSound(pos.x, pos.y, pos.z, SoundEvents.CHERRY_LEAVES_BREAK, SoundSource.PLAYERS, 1.5f, 1.1f, false);
			world.playLocalSound(pos.x, pos.y, pos.z, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 2f, 1.3f, false);
		}
	}

	private static void petals(Minecraft client, Vec3 pos, int count) {
		for (int i = 0; i < count; i++) {
			double angle = RANDOM.nextDouble() * Math.PI * 2, speed = 0.05 + RANDOM.nextDouble() * 0.18;
			double dx = Math.cos(angle) * speed, dz = Math.sin(angle) * speed;
			Particle petal = client.particleEngine.createParticle(ParticleTypes.CHERRY_LEAVES,
					pos.x + dx * 2, pos.y + RANDOM.nextDouble() * 0.8 - 0.2, pos.z + dz * 2, 0, 0, 0);
			if (petal != null) petal.setParticleSpeed(dx, 0.05 + RANDOM.nextDouble() * 0.22, dz);
		}
	}

	/** Co klatkę: napis unosi się i gaśnie. */
	public static void frame() {
		if (TEXTS.isEmpty()) return;
		long now = System.currentTimeMillis();
		TEXTS.removeIf(t -> now - t.born() > TEXT_MS);
		try {
			for (Text t : TEXTS) {
				float age = (now - t.born()) / (float) TEXT_MS;
				int alpha = Math.max(16, Math.round(255 * (1f - age * age)));
				Gizmos.billboardText(t.text(), t.pos().add(0, age * 1.1, 0),
						TextGizmo.Style.forColorAndCentered(alpha << 24 | PINK).withScale(0.7f)).setAlwaysOnTop();
			}
		} catch (IllegalStateException e) {
			// Poza klatką renderowania gra nie przyjmuje tekstu.
		}
	}

	public static void reset() {
		HITS.clear();
		BURSTS.clear();
		TEXTS.clear();
		streak = 0;
	}
}
