package pl.vsake.pvptricks;

import net.minecraft.block.BlockState;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.item.Items;
import net.minecraft.registry.tag.BlockTags;
import net.minecraft.registry.tag.FluidTags;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

/**
 * Perła na ucieczkę: mod sprawdza rzuty za siebie (od przeciwnika) w wachlarzu kątów, liczy, gdzie
 * spadnie każda perła, i rzuca tę, po której wylądujesz najdalej od najbliższego wroga na bezpiecznym
 * miejscu (bez lawy, ognia, kaktusa i dużego upadku). Pod klawisz albo sama przy niskim HP.
 */
public final class AutoPearl {
	private static int autoCooldown;

	private AutoPearl() {
	}

	private static AbstractClientPlayerEntity nearestEnemy(ClientWorld world, ClientPlayerEntity me, double range) {
		AbstractClientPlayerEntity best = null;
		double bestD = range * range;
		for (AbstractClientPlayerEntity other : world.getPlayers()) {
			if (other == me || !other.isAlive() || other.isSpectator() || Friends.is(other)) continue;
			double d = other.squaredDistanceTo(me);
			if (d < bestD) {
				bestD = d;
				best = other;
			}
		}
		return best;
	}

	public static void key(MinecraftClient client) {
		throwEscape(client, true);
	}

	/** @return czy rzucono */
	private static boolean throwEscape(MinecraftClient client, boolean manual) {
		ClientPlayerEntity p = client.player;
		ClientWorld world = client.world;
		if (p == null || world == null) return false;
		int slot = Tricks.findHotbar(p.getInventory(), s -> s.isOf(Items.ENDER_PEARL));
		if (slot < 0) {
			if (manual) message(p, "pvptricks.msg.autopearl.none", Formatting.YELLOW);
			return false;
		}
		if (p.getItemCooldownManager().isCoolingDown(p.getInventory().getStack(slot))) {
			if (manual) message(p, "pvptricks.msg.pearl.cooldown", Formatting.YELLOW);
			return false;
		}
		AbstractClientPlayerEntity enemy = nearestEnemy(world, p, 24);
		Vec3d from = enemy != null ? enemy.getEntityPos() : p.getEntityPos();
		float baseYaw;
		if (enemy != null) {
			Vec3d away = p.getEntityPos().subtract(enemy.getEntityPos());
			baseYaw = (float) (MathHelper.atan2(away.z, away.x) * MathHelper.DEGREES_PER_RADIAN) - 90f;
		} else {
			baseYaw = p.getYaw() + 180f;
		}

		float bestYaw = 0, bestPitch = 0;
		double bestScore = -1;
		for (int dyaw = -50; dyaw <= 50; dyaw += 10) {
			for (int pitch = -55; pitch <= 0; pitch += 5) {
				float yaw = baseYaw + dyaw;
				BlockHitResult hit = PearlPath.landing(world, p, yaw, pitch);
				if (hit == null) continue;
				Vec3d land = hit.getPos();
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
			if (manual) message(p, "pvptricks.msg.autopearl.nospot", Formatting.YELLOW);
			return false;
		}
		float realYaw = p.getYaw(), realPitch = p.getPitch();
		boolean show = PvpTricksMod.config.autoPearlShow;
		if (!Tricks.use(client, slot, bestYaw, bestPitch, show)) return false;
		if (show) Visuals.flick(MathHelper.wrapDegrees(bestYaw - realYaw), bestPitch - realPitch, 3);
		return true;
	}

	/** Lądowanie na wierzchu bloku albo w wodzie, bez lawy/ognia/kaktusa i bez dużego upadku. */
	private static boolean safe(ClientWorld world, BlockHitResult hit, ClientPlayerEntity p) {
		BlockPos pos = hit.getBlockPos();
		BlockState state = world.getBlockState(pos);
		if (state.getFluidState().isIn(FluidTags.LAVA) || state.isIn(BlockTags.FIRE) || state.isOf(net.minecraft.block.Blocks.CACTUS)
				|| state.isOf(net.minecraft.block.Blocks.MAGMA_BLOCK) || state.isOf(net.minecraft.block.Blocks.POWDER_SNOW)) {
			return false;
		}
		BlockPos feet = hit.getSide() == Direction.UP ? pos.up() : pos.offset(hit.getSide());
		if (world.getBlockState(feet).getFluidState().isIn(FluidTags.LAVA)) return false;
		if (world.getBlockState(feet).getFluidState().isIn(FluidTags.WATER)) return true;
		// Uderzenie w ścianę: sprawdź, jak daleko spadniesz pod tym miejscem.
		int drop = 0;
		BlockPos below = feet.down();
		while (drop < 6 && world.getBlockState(below).getCollisionShape(world, below).isEmpty()) {
			if (world.getBlockState(below).getFluidState().isIn(FluidTags.WATER)) return true;
			below = below.down();
			drop++;
		}
		return drop < 4 && feet.getY() > world.getBottomY();
	}

	/** Koniec ticka: tryb automatyczny przy niskim HP i wrogu blisko. */
	public static void tick(MinecraftClient client) {
		if (autoCooldown > 0) autoCooldown--;
		Config cfg = PvpTricksMod.config;
		ClientPlayerEntity p = client.player;
		if (!cfg.autoPearl || p == null || client.world == null || client.currentScreen != null || autoCooldown > 0) return;
		if (p.getHealth() + p.getAbsorptionAmount() > cfg.autoPearlHealth) return;
		if (nearestEnemy(client.world, p, 6) == null) return;
		if (throwEscape(client, false)) autoCooldown = 40;
	}

	private static void message(ClientPlayerEntity p, String key, Formatting color) {
		p.sendMessage(Text.translatable(key).formatted(color), true);
	}
}
