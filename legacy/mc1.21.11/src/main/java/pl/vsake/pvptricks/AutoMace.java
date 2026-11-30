package pl.vsake.pvptricks;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.decoration.ArmorStandEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Items;
import net.minecraft.item.MaceItem;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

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
	public static void tick(MinecraftClient client) {
		ClientPlayerEntity player = client.player;
		if (player == null || client.interactionManager == null || client.world == null) {
			reset();
			return;
		}
		Config cfg = PvpTricksMod.config;
		if (windIn >= 0 && windIn-- == 0) {
			int wind = Tricks.findHotbar(player.getInventory(), s -> s.isOf(Items.WIND_CHARGE));
			if (wind >= 0 && Tricks.use(client, wind, player.getYaw(), 90f, cfg.autoMaceShow) && cfg.autoMaceShow) {
				Visuals.flick(0f, 90f - player.getPitch(), 2);
			}
		}
		// Nowy spadek: wylądował albo leci w górę (np. po wind chargu).
		if (player.isOnGround() || player.getVelocity().y > 0 || player.isGliding()) hitThisFall = false;
		if (!cfg.autoMace || hitThisFall || client.currentScreen != null || !player.isAlive() || player.isSpectator()) return;
		if (AirStrike.spearActive() || AirStrike.elytraActive()) return;
		if (player.isOnGround() || player.getVelocity().y >= 0 || !MaceItem.shouldDealAdditionalDamage(player)) return;
		if (Tricks.findHotbar(player.getInventory(), s -> s.isOf(Items.MACE)) < 0) return;

		Entity target = pick(client, player, cfg);
		if (target == null || !AirStrike.lastMoment(player, target)) return;
		hitThisFall = true;
		AirStrike.maceHit(client, player, target, cfg.autoMaceShow);
		if (cfg.autoMaceWind) windIn = WIND_DELAY;
	}

	/** Cel w zasięgu ręki: najpierw gracze, potem najbliższy. */
	private static Entity pick(MinecraftClient client, ClientPlayerEntity player, Config cfg) {
		double reach = player.getEntityInteractionRange() - 0.1;
		Vec3d eye = player.getEyePos();
		Entity best = null;
		double bestScore = Double.MAX_VALUE;
		for (Entity entity : client.world.getEntities()) {
			if (entity == player || !(entity instanceof LivingEntity living) || !living.isAlive() || living.isSpectator()) continue;
			if (entity instanceof ArmorStandEntity) continue;
			if (cfg.autoMacePlayersOnly && !(entity instanceof PlayerEntity)) continue;
			if (entity instanceof PlayerEntity other && (other.isCreative() || player.isTeammate(other))) continue;
			if (Friends.is(entity)) continue;
			Box box = entity.getBoundingBox();
			Vec3d closest = new Vec3d(MathHelper.clamp(eye.x, box.minX, box.maxX), MathHelper.clamp(eye.y, box.minY, box.maxY),
					MathHelper.clamp(eye.z, box.minZ, box.maxZ));
			double dist = eye.distanceTo(closest);
			if (dist > reach || !player.canSee(entity)) continue;
			double score = dist - (entity instanceof PlayerEntity ? 10.0 : 0.0);
			if (score < bestScore) {
				bestScore = score;
				best = entity;
			}
		}
		return best;
	}
}
