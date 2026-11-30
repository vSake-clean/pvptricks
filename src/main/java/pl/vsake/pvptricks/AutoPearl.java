package pl.vsake.pvptricks;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Perła na ucieczkę: mod sprawdza rzuty za siebie (od przeciwnika) w wachlarzu kątów, liczy, gdzie
 * spadnie każda perła, i rzuca tę, po której wylądujesz najdalej od najbliższego wroga na bezpiecznym
 * miejscu (bez lawy, ognia, kaktusa i dużego upadku). Pod klawisz albo sama przy niskim HP.
 */
public final class AutoPearl {
	private static int autoCooldown;

	private AutoPearl() {
	}

	private static AbstractClientPlayer nearestEnemy(ClientLevel world, LocalPlayer me, double range) {
		AbstractClientPlayer best = null;
		double bestD = range * range;
		for (AbstractClientPlayer other : world.players()) {
			if (other == me || !other.isAlive() || other.isSpectator() || Friends.is(other)) continue;
			double d = other.distanceToSqr(me);
			if (d < bestD) {
				bestD = d;
				best = other;
			}
		}
		return best;
	}

	public static void key(Minecraft client) {
		throwEscape(client, true);
	}

	/** @return czy rzucono */
	private static boolean throwEscape(Minecraft client, boolean manual) {
		LocalPlayer p = client.player;
		ClientLevel world = client.level;
		if (p == null || world == null) return false;
		int slot = Tricks.findHotbar(p.getInventory(), s -> s.is(Items.ENDER_PEARL));
		if (slot < 0) {
			if (manual) message(p, "pvptricks.msg.autopearl.none", ChatFormatting.YELLOW);
			return false;
		}
		if (p.getCooldowns().isOnCooldown(p.getInventory().getItem(slot))) {
			if (manual) message(p, "pvptricks.msg.pearl.cooldown", ChatFormatting.YELLOW);
			return false;
		}
		AbstractClientPlayer enemy = nearestEnemy(world, p, 24);
		Vec3 from = enemy != null ? enemy.position() : p.position();
		float baseYaw;
		if (enemy != null) {
			Vec3 away = p.position().subtract(enemy.position());
			baseYaw = (float) (Mth.atan2(away.z, away.x) * Mth.RAD_TO_DEG) - 90f;
		} else {
			baseYaw = p.getYRot() + 180f;
		}

		float bestYaw = 0, bestPitch = 0;
		double bestScore = -1;
		for (int dyaw = -50; dyaw <= 50; dyaw += 10) {
			for (int pitch = -55; pitch <= 0; pitch += 5) {
				float yaw = baseYaw + dyaw;
				BlockHitResult hit = PearlPath.landing(world, p, yaw, pitch);
				if (hit == null) continue;
				Vec3 land = hit.getLocation();
				if (!safe(world, hit, p)) continue;
				double score = land.distanceTo(from) - Math.abs(dyaw) * 0.02;
				if (score > bestScore) {
					bestScore = score;
					bestYaw = yaw;
					bestPitch = pitch;
				}
			}
		}
		if (bestScore < 4) {
			if (manual) message(p, "pvptricks.msg.autopearl.nospot", ChatFormatting.YELLOW);
			return false;
		}
		float realYaw = p.getYRot(), realPitch = p.getXRot();
		boolean show = PvpTricksMod.config.autoPearlShow;
		if (!Tricks.use(client, slot, bestYaw, bestPitch, show)) return false;
		if (show) Visuals.flick(Mth.wrapDegrees(bestYaw - realYaw), bestPitch - realPitch, 3);
		return true;
	}

	/** Lądowanie na wierzchu bloku albo w wodzie, bez lawy/ognia/kaktusa i bez dużego upadku. */
	private static boolean safe(ClientLevel world, BlockHitResult hit, LocalPlayer p) {
		BlockPos pos = hit.getBlockPos();
		BlockState state = world.getBlockState(pos);
		if (state.getFluidState().is(FluidTags.LAVA) || state.is(BlockTags.FIRE) || state.is(net.minecraft.world.level.block.Blocks.CACTUS)
				|| state.is(net.minecraft.world.level.block.Blocks.MAGMA_BLOCK) || state.is(net.minecraft.world.level.block.Blocks.POWDER_SNOW)) {
			return false;
		}
		BlockPos feet = hit.getDirection() == Direction.UP ? pos.above() : pos.relative(hit.getDirection());
		if (world.getBlockState(feet).getFluidState().is(FluidTags.LAVA)) return false;
		if (world.getBlockState(feet).getFluidState().is(FluidTags.WATER)) return true;
		// Uderzenie w ścianę: sprawdź, jak daleko spadniesz pod tym miejscem.
		int drop = 0;
		BlockPos below = feet.below();
		while (drop < 6 && world.getBlockState(below).getCollisionShape(world, below).isEmpty()) {
			if (world.getBlockState(below).getFluidState().is(FluidTags.WATER)) return true;
			below = below.below();
			drop++;
		}
		return drop < 4 && feet.getY() > world.getMinY();
	}

	/** Koniec ticka: tryb automatyczny przy niskim HP i wrogu blisko. */
	public static void tick(Minecraft client) {
		if (autoCooldown > 0) autoCooldown--;
		Config cfg = PvpTricksMod.config;
		LocalPlayer p = client.player;
		if (!cfg.autoPearl || p == null || client.level == null || client.gui.screen() != null || autoCooldown > 0) return;
		if (p.getHealth() + p.getAbsorptionAmount() > cfg.autoPearlHealth) return;
		if (nearestEnemy(client.level, p, 6) == null) return;
		if (throwEscape(client, false)) autoCooldown = 40;
	}

	private static void message(LocalPlayer p, String key, ChatFormatting color) {
		p.sendOverlayMessage(Component.translatable(key).withStyle(color));
	}
}
