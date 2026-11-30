package pl.vsake.pvptricks;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Perła w gracza: klawisz wyjmuje perłę z hotbara i rzuca ją tak, żeby wylądować przy graczu, na
 * którego patrzysz. Gdy cel ucieka, mod liczy, gdzie będzie, kiedy perła spadnie (jego prędkość z
 * ostatnich ticków razy czas lotu), dokłada ustawione wyprzedzenie i rzuca przed niego.
 */
public final class PearlStrike {
	private static final double RANGE = 80.0;
	/** Cel musi być w tym kącie od celownika (gdy celownik nie jest na nim). */
	private static final double CONE_DEG = 25.0;
	private static final double MAX_ERROR = 4.0;
	/** Z tylu ticków wstecz liczona jest prędkość celu. */
	private static final int HISTORY = 6;
	/** Ucieka, gdy oddala się od ciebie szybciej niż tyle kratek na tick. */
	private static final double FLEEING = 0.04;

	private static final Map<Integer, Vec3[]> TRACKS = new HashMap<>();
	private static long ticks;

	private PearlStrike() {
	}

	/** Koniec ticka: pozycje graczy w pobliżu, z których liczona jest ich prędkość. */
	public static void tick(Minecraft client) {
		ticks++;
		LocalPlayer me = client.player;
		if (me == null || client.level == null) return;
		int index = (int) (ticks % HISTORY);
		for (AbstractClientPlayer other : client.level.players()) {
			if (other == me || other.distanceToSqr(me) > RANGE * RANGE * 1.5) continue;
			TRACKS.computeIfAbsent(other.getId(), id -> new Vec3[HISTORY])[index] = other.position();
		}
		if (ticks % 100 == 0) TRACKS.keySet().removeIf(id -> client.level.getEntity(id) == null);
	}

	/** Pozioma prędkość gracza (kratki na tick) ze średniej z ostatnich ticków. */
	private static Vec3 velocity(Player target) {
		Vec3[] track = TRACKS.get(target.getId());
		if (track == null) return Vec3.ZERO;
		Vec3 now = track[(int) (ticks % HISTORY)];
		Vec3 old = track[(int) ((ticks + 1) % HISTORY)];
		if (now == null || old == null) return Vec3.ZERO;
		Vec3 v = now.subtract(old).scale(1.0 / (HISTORY - 1));
		v = new Vec3(v.x, 0.0, v.z);
		// Teleport albo odrzut, nie bieg.
		return v.lengthSqr() > 0.6 * 0.6 ? Vec3.ZERO : v;
	}

	public static void key(Minecraft client) {
		LocalPlayer me = client.player;
		ClientLevel world = client.level;
		if (me == null || world == null || client.gameMode == null) return;
		Config cfg = PvpTricksMod.config;
		int slot = Tricks.findHotbar(me.getInventory(), s -> s.is(Items.ENDER_PEARL));
		if (slot < 0) {
			message(me, Component.translatable("pvptricks.msg.autopearl.none"), ChatFormatting.YELLOW);
			return;
		}
		if (me.getCooldowns().isOnCooldown(me.getInventory().getItem(slot))) {
			message(me, Component.translatable("pvptricks.msg.pearl.cooldown"), ChatFormatting.YELLOW);
			return;
		}
		Player target = pick(client, me);
		if (target == null) {
			message(me, Component.translatable("pvptricks.msg.pearlstrike.none"), ChatFormatting.YELLOW);
			return;
		}

		Vec3 v = velocity(target);
		Vec3 away = target.position().subtract(me.position());
		away = new Vec3(away.x, 0.0, away.z);
		boolean lead = switch (cfg.pearlStrikeMode) {
			case AT -> false;
			case LEAD -> true;
			case AUTO -> away.lengthSqr() > 1.0e-4 && v.dot(away.normalize()) > FLEEING;
		};

		PearlAim.Shot shot;
		if (!lead) {
			shot = PearlAim.solve(world, me, PearlAim.ground(world, target.position()), 0.02);
		} else {
			// Kierunek wyprzedzenia: jego bieg, a gdy stoi - dalej od ciebie.
			Vec3 dir = v.lengthSqr() > 1.0e-4 ? v.normalize() : away.lengthSqr() > 1.0e-4 ? away.normalize() : Vec3.ZERO;
			Vec3 extra = dir.scale(cfg.pearlStrikeLead);
			shot = null;
			int flight = 0;
			// Czas lotu zależy od miejsca, a miejsce od czasu lotu: kilka przybliżeń wystarcza.
			for (int i = 0; i < 3; i++) {
				Vec3 goal = PearlAim.ground(world, target.position().add(v.scale(flight)).add(extra));
				PearlAim.Shot next = PearlAim.solve(world, me, goal, 0.03);
				if (next == null) break;
				shot = next;
				if (Math.abs(next.ticks() - flight) <= 1) break;
				flight = next.ticks();
			}
		}
		if (shot == null || shot.error() > MAX_ERROR) {
			message(me, Component.translatable("pvptricks.msg.pearlstrike.nospot", target.getScoreboardName()), ChatFormatting.YELLOW);
			return;
		}
		if (!PearlAim.throwShot(client, slot, shot, cfg.pearlStrikeShow)) return;
		message(me, Component.translatable(lead ? "pvptricks.msg.pearlstrike.lead" : "pvptricks.msg.pearlstrike.at",
				target.getScoreboardName(), String.format(Locale.ROOT, "%.1f", shot.ticks() / 20.0)), ChatFormatting.GREEN);
	}

	/** Gracz pod celownikiem, a gdy nie ma - najbliższy celownikowi w stożku. */
	private static Player pick(Minecraft client, LocalPlayer me) {
		if (client.hitResult instanceof EntityHitResult hit && hit.getEntity() instanceof Player p && valid(me, p)) return p;
		Vec3 eye = me.getEyePosition();
		Vec3 look = me.getViewVector(1f);
		double cos = Math.cos(Math.toRadians(CONE_DEG));
		Player best = null;
		double bestDot = cos;
		for (AbstractClientPlayer other : client.level.players()) {
			if (other == me || !valid(me, other) || other.distanceToSqr(me) > RANGE * RANGE) continue;
			Vec3 to = other.getBoundingBox().getCenter().subtract(eye).normalize();
			double dot = to.dot(look);
			if (dot > bestDot) {
				bestDot = dot;
				best = other;
			}
		}
		return best;
	}

	private static boolean valid(LocalPlayer me, Player other) {
		return other.isAlive() && !other.isSpectator() && !Friends.is(other) && !me.isAlliedTo(other);
	}

	private static void message(LocalPlayer me, Component text, ChatFormatting color) {
		me.sendOverlayMessage(text.copy().withStyle(color));
	}

	public static void reset() {
		TRACKS.clear();
	}
}
