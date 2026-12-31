package pl.vsake.pvptricks;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.phys.Vec3;

/**
 * Śledzi graczy nad tobą i przewiduje, kiedy spadną na twoją wysokość. Z tego korzysta alarm
 * (strzałka, dźwięk, szacowane obrażenia) i auto tarcza.
 */
public final class MaceAlarm {
	private static final double RANGE = 64;
	private static final double LANDING = 5;
	private static final int HORIZON = 60;

	/** @param eta ticki do uderzenia; -1 = jest w górze, ale jeszcze nie spada na ciebie */
	public record Threat(Player player, int eta, Vec3 impact, float damage, boolean mace) {
	}

	/** Gra liczy wysokość upadku tylko dla ciebie, więc dla innych mod pamięta najwyższy punkt sam. */
	private static final Map<Integer, Double> PEAK = new HashMap<>();
	private static Threat threat;
	private static int alarmFor = -1;
	private static int beep;

	private MaceAlarm() {
	}

	/** Najgroźniejszy gracz w tym ticku albo null. */
	public static Threat threat() {
		return threat;
	}

	public static void tick(Minecraft client) {
		threat = null;
		Config cfg = PvpTricksMod.config;
		LocalPlayer me = client.player;
		if (me == null || client.level == null || !cfg.maceAlarm && !cfg.autoShield) {
			PEAK.clear();
			return;
		}
		Set<Integer> seen = new HashSet<>();
		for (Player other : client.level.players()) {
			if (!Util.isEnemy(me, other) || other.distanceToSqr(me) > RANGE * RANGE) continue;
			seen.add(other.getId());
			Threat t = check(me, other, cfg);
			if (t != null && (threat == null || rank(t) < rank(threat))) threat = t;
		}
		PEAK.keySet().retainAll(seen);
		if (cfg.maceAlarm) sound(client, me);
	}

	private static int rank(Threat t) {
		return (t.eta() < 0 ? 1000 : t.eta()) + (t.mace() ? 0 : 2000);
	}

	private static Threat check(LocalPlayer me, Player other, Config cfg) {
		Vec3 v = Util.motion(other);
		double y = other.getY();
		double peak = PEAK.getOrDefault(other.getId(), y);
		if (other.onGround() || other.isInWater() || v.y > 0 || y > peak) peak = y;
		// Płaski lot na elytrze trzyma wysokość upadku na 1 kratce.
		if (other.isFallFlying() && v.y > -0.5) peak = Math.min(peak, y + 1);
		PEAK.put(other.getId(), peak);

		ItemStack weapon = other.getMainHandItem();
		boolean mace = weapon.is(Items.MACE);
		if (!mace && !cfg.maceAlarmAny || other.onGround() || y - me.getY() < 1.5) return null;

		double x = other.getX(), z = other.getZ(), vy = v.y, h = y;
		int eta = -1;
		for (int i = 1; i <= HORIZON; i++) {
			vy = (vy - 0.08) * 0.98;
			h += vy;
			x += v.x;
			z += v.z;
			if (h <= me.getY() + 2.0) {
				eta = i;
				break;
			}
		}
		if (Math.hypot(x - me.getX(), z - me.getZ()) > LANDING && Math.hypot(other.getX() - me.getX(), other.getZ() - me.getZ()) > LANDING) return null;
		boolean falling = v.y < -0.05 && eta > 0;
		double fall = Math.max(peak, y) - (me.getY() + 1.5);
		return new Threat(other, falling ? eta : -1, new Vec3(x, me.getY(), z), mace && fall > 1.5 ? slam(me, weapon, fall) : 0f, mace);
	}

	/** Obrażenia mace z upadku, z krytykiem i pełnym naładowaniem, po twoim pancerzu. */
	private static float slam(LocalPlayer me, ItemStack mace, double fall) {
		double bonus = fall <= 3 ? 4 * fall : fall <= 8 ? 12 + 2 * (fall - 3) : 14 + fall;
		bonus += 0.5 * Util.enchantmentLevel(mace, Enchantments.DENSITY) * fall;
		return Blast.reduce(me, (float) ((6 + bonus) * 1.5), 0.15f * Util.enchantmentLevel(mace, Enchantments.BREACH), false);
	}

	private static void sound(Minecraft client, LocalPlayer me) {
		if (threat == null) {
			alarmFor = -1;
			return;
		}
		boolean fresh = threat.player().getId() != alarmFor;
		alarmFor = threat.player().getId();
		if (beep > 0) beep--;
		if (!PvpTricksMod.config.maceAlarmSound || !fresh && (threat.eta() < 0 || beep > 0)) return;
		beep = 5;
		client.level.playLocalSound(me.getX(), me.getEyeY(), me.getZ(), SoundEvents.NOTE_BLOCK_PLING.value(), SoundSource.PLAYERS,
				1f, threat.eta() < 0 ? 0.8f : 1.6f, false);
	}

	/** Strzałka wokół celownika w stronę przeciwnika i linia z odległością, czasem i obrażeniami. */
	public static void render(GuiGraphicsExtractor c, Minecraft client) {
		Threat t = threat;
		LocalPlayer me = client.player;
		if (!PvpTricksMod.config.maceAlarm || t == null || me == null) return;
		int color = t.eta() >= 0 ? 0xFFFF4040 : 0xFFFFC040;
		double dx = t.player().getX() - me.getX(), dz = t.player().getZ() - me.getZ();
		float yaw = (float) (Mth.atan2(dz, dx) * Mth.RAD_TO_DEG) - 90f;
		int cx = c.guiWidth() / 2, cy = c.guiHeight() / 2;
		c.pose().pushMatrix();
		c.pose().translate(cx, cy);
		c.pose().rotate((float) Math.toRadians(Mth.wrapDegrees(yaw - (Freelook.active() ? Freelook.yaw() : me.getYRot()))));
		for (int i = 0; i < 7; i++) c.fill(-i, -40 + i, i + 1, -39 + i, color);
		c.pose().popMatrix();
		c.centeredText(client.font, line(t, me), cx, cy - 56, color);
	}

	private static Component line(Threat t, LocalPlayer me) {
		String text = t.player().getScoreboardName() + "  ↑" + Math.round(t.player().getY() - me.getY()) + " m";
		if (t.eta() >= 0) text += String.format(Locale.ROOT, "  %.1f s", t.eta() / 20f);
		if (t.damage() > 0) text += "  ~" + HealthTags.number(t.damage()) + "❤";
		return Component.literal(text);
	}

	public static void reset() {
		PEAK.clear();
		threat = null;
		alarmFor = -1;
	}
}
