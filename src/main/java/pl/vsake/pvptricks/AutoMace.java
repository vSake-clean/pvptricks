package pl.vsake.pvptricks;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.MaceItem;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Auto mace: gdy spadasz z wysokości dającej bonus mace, mod sam uderza mace z hotbara w cel w zasięgu,
 * w ostatnim ticku, w którym cel jest jeszcze w zasięgu (jak spear macing / back stab). Opcjonalnie
 * tick później rzuca wind charge pod nogi, żeby wybić się na kolejny slam.
 */
public final class AutoMace {
	/** Wind charge tyle ticków po hicie: serwer najpierw musi przetworzyć slam. */
	private static final int WIND_DELAY = 1;

	private static boolean hitThisFall;
	private static int windIn = -1;

	private AutoMace() {
	}

	public static void reset() {
		hitThisFall = false;
		windIn = -1;
	}

	/** Koniec ticka klienta. */
	public static void tick(Minecraft client) {
		LocalPlayer player = client.player;
		if (player == null || client.gameMode == null || client.level == null) {
			reset();
			return;
		}
		Config cfg = PvpTricksMod.config;
		if (windIn >= 0 && windIn-- == 0) {
			int wind = Tricks.findHotbar(player.getInventory(), s -> s.is(Items.WIND_CHARGE));
			if (wind >= 0 && Tricks.use(client, wind, player.getYRot(), 90f, cfg.autoMaceShow) && cfg.autoMaceShow) {
				Visuals.flick(0f, 90f - player.getXRot(), 2);
			}
		}
		// Nowy spadek: wylądował albo leci w górę (np. po wind chargu).
		if (player.onGround() || player.getDeltaMovement().y > 0 || player.isFallFlying()) hitThisFall = false;
		if (!cfg.autoMace || hitThisFall || client.gui.screen() != null || !player.isAlive() || player.isSpectator()) return;
		if (AirStrike.spearActive() || AirStrike.elytraActive()) return;
		if (player.onGround() || player.getDeltaMovement().y >= 0 || !MaceItem.canSmashAttack(player)) return;
		if (Tricks.findHotbar(player.getInventory(), s -> s.is(Items.MACE)) < 0) return;

		Entity target = pick(client, player, cfg);
		if (target == null || !AirStrike.lastMoment(player, target)) return;
		hitThisFall = true;
		AirStrike.maceHit(client, player, target, cfg.autoMaceShow);
		if (cfg.autoMaceWind) windIn = WIND_DELAY;
	}

	/** Cel w zasięgu ręki: najpierw gracze, potem najbliższy. */
	private static Entity pick(Minecraft client, LocalPlayer player, Config cfg) {
		double reach = player.entityInteractionRange() - 0.1;
		Vec3 eye = player.getEyePosition();
		Entity best = null;
		double bestScore = Double.MAX_VALUE;
		for (Entity entity : client.level.entitiesForRendering()) {
			if (entity == player || !(entity instanceof LivingEntity living) || !living.isAlive() || living.isSpectator()) continue;
			if (entity instanceof ArmorStand) continue;
			if (cfg.autoMacePlayersOnly && !(entity instanceof Player)) continue;
			if (entity instanceof Player other && (other.isCreative() || player.isAlliedTo(other))) continue;
			if (Friends.is(entity)) continue;
			AABB box = entity.getBoundingBox();
			Vec3 closest = new Vec3(Mth.clamp(eye.x, box.minX, box.maxX), Mth.clamp(eye.y, box.minY, box.maxY),
					Mth.clamp(eye.z, box.minZ, box.maxZ));
			double dist = eye.distanceTo(closest);
			if (dist > reach || !player.hasLineOfSight(entity)) continue;
			double score = dist - (entity instanceof Player ? 10.0 : 0.0);
			if (score < bestScore) {
				bestScore = score;
				best = entity;
			}
		}
		return best;
	}
}
