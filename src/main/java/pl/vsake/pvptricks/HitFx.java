package pl.vsake.pvptricks;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.gizmos.TextGizmo;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/**
 * Hit color: uderzony przez ciebie byt na chwilę dostaje obrys w kolorze akcentu, a nad nim wyskakuje
 * liczba zabranego zdrowia (spadek HP + absorpcji, który przyszedł z serwera po twoim hicie).
 */
public final class HitFx {
	private static final int TRACK_TICKS = 30;
	private static final long NUMBER_MS = 1000;

	private static final class Track {
		float last;
		int ticks;
		int flash;
	}

	private record Number(Vec3 pos, String text, long born) {
	}

	private static final Map<Integer, Track> TRACKED = new HashMap<>();
	private static final List<Number> NUMBERS = new ArrayList<>();
	private static final RandomSource RANDOM = RandomSource.create();
	/** Id bytów z obrysem, podmieniane w całości (pyta o nie też wątek EntityCulling). */
	private static volatile Set<Integer> flashing = Set.of();

	private HitFx() {
	}

	private static float hp(LivingEntity e) {
		return e.getHealth() + e.getAbsorptionAmount();
	}

	/** Z attackEntity: zaczynamy śledzić zdrowie celu. */
	public static void onAttack(Entity target) {
		Config cfg = PvpTricksMod.config;
		if (!cfg.hitFx || !(target instanceof LivingEntity living)) return;
		Track t = TRACKED.computeIfAbsent(target.getId(), id -> {
			Track n = new Track();
			n.last = hp(living);
			return n;
		});
		t.ticks = TRACK_TICKS;
		// Przy spamie klików liczy się tylko ten, który mógł trafić; inaczej cel świeciłby bez przerwy.
		if (cfg.hitFxFlash && !(TriggerBot.spam() && living.hurtTime > 0)) t.flash = 6;
	}

	public static void tick(Minecraft client) {
		ClientLevel world = client.level;
		if (world == null || TRACKED.isEmpty()) {
			if (!flashing.isEmpty()) flashing = Set.of();
			return;
		}
		Set<Integer> flash = new HashSet<>();
		Iterator<Map.Entry<Integer, Track>> it = TRACKED.entrySet().iterator();
		while (it.hasNext()) {
			Map.Entry<Integer, Track> entry = it.next();
			Track t = entry.getValue();
			Entity e = world.getEntity(entry.getKey());
			if (!(e instanceof LivingEntity living) || --t.ticks <= 0) {
				it.remove();
				continue;
			}
			float now = hp(living);
			if (now < t.last - 0.01f && PvpTricksMod.config.hitFxNumbers) {
				Vec3 pos = e.position().add((RANDOM.nextDouble() - 0.5) * 0.6, e.getBbHeight() + 0.3, (RANDOM.nextDouble() - 0.5) * 0.6);
				NUMBERS.add(new Number(pos, "-" + HealthTags.number(t.last - now) + "❤", System.currentTimeMillis()));
			}
			t.last = now;
			if (t.flash > 0) {
				t.flash--;
				flash.add(entry.getKey());
			}
		}
		flashing = flash.isEmpty() ? Set.of() : Set.copyOf(flash);
	}

	public static boolean glows(Entity entity) {
		Set<Integer> ids = flashing;
		return !ids.isEmpty() && ids.contains(entity.getId());
	}

	/** Kolor obrysu dla migającego celu. */
	public static int outlineColor(Entity entity, int current) {
		return glows(entity) ? Theme.accent(0) : current;
	}

	/** Z Camera.update: liczby unoszą się i znikają przez sekundę. */
	public static void frame() {
		if (NUMBERS.isEmpty()) return;
		long now = System.currentTimeMillis();
		NUMBERS.removeIf(n -> now - n.born() > NUMBER_MS);
		try {
			for (Number n : NUMBERS) {
				float age = (now - n.born()) / (float) NUMBER_MS;
				int alpha = Math.max(16, Math.round(255 * (1f - age * age)));
				int color = (alpha << 24) | (Theme.accent(0) & 0xFFFFFF);
				Gizmos.billboardText(n.text(), n.pos().add(0, age * 0.7, 0), TextGizmo.Style.forColorAndCentered(color).withScale(0.45f)).setAlwaysOnTop();
			}
		} catch (IllegalStateException e) {
			// Poza klatką renderowania gra nie przyjmuje tekstu.
		}
	}

	public static void reset() {
		TRACKED.clear();
		NUMBERS.clear();
		flashing = Set.of();
	}
}
