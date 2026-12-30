package pl.vsake.pvptricks;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.attribute.EnvironmentAttributes;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Anti-web: gdy stoisz w pajęczynie, wylewa nad nią wodę z wiadra (spływająca woda niszczy pajęczyny),
 * a gdy już cię nie trzymają, nabiera wodę z powrotem. Samej pajęczyny woda z wiadra nie zastąpi,
 * dlatego źródło staje w sąsiedniej pustej kratce.
 */
public final class AntiWeb {
	private static final int GIVE_UP = 60;
	private static final int COOLDOWN = 20;

	private static BlockPos water;
	private static int age;
	private static int stuck;
	private static int cooldown;

	private AntiWeb() {
	}

	public static void tick(Minecraft client) {
		if (cooldown > 0) cooldown--;
		LocalPlayer p = client.player;
		ClientLevel world = client.level;
		if (p == null || world == null || client.gui.screen() != null) return;
		if (water != null) {
			pickUp(client, world, p);
			return;
		}
		if (!PvpTricksMod.config.antiWeb || p.isSpectator() || p.getAbilities().flying || !WebTrap.inWeb(world, p.getBoundingBox())) {
			stuck = 0;
			return;
		}
		if (cooldown > 0 || ++stuck <= PvpTricksMod.config.antiWebDelay) return;
		pour(client, world, p);
	}

	private static void pour(Minecraft client, ClientLevel world, LocalPlayer p) {
		int bucket = Tricks.findHotbar(p.getInventory(), s -> s.is(Items.WATER_BUCKET));
		if (bucket < 0) return;
		Vec3 eye = p.getEyePosition();
		BlockPos head = BlockPos.containing(eye);
		if (world.getBlockState(head).is(Blocks.COBWEB)) {
			// Oko w pajęczynie: gra uznaje, że kliknięto ścianę po przeciwnej stronie wzroku.
			for (Direction out : new Direction[] {Direction.UP, Direction.NORTH, Direction.SOUTH, Direction.WEST, Direction.EAST}) {
				BlockPos spot = head.relative(out);
				if (!canHold(world, spot)) continue;
				float yaw = out == Direction.UP ? p.getYRot() : out.getOpposite().toYRot();
				if (use(client, p, bucket, yaw, out == Direction.UP ? 90f : 0f)) started(spot);
				return;
			}
			return;
		}
		// Pajęczyna niżej: woda na jej wierzch.
		AABB box = p.getBoundingBox();
		for (BlockPos cursor : BlockPos.betweenClosed(BlockPos.containing(box.minX, box.minY, box.minZ), BlockPos.containing(box.maxX, box.maxY, box.maxZ))) {
			if (!world.getBlockState(cursor).is(Blocks.COBWEB) || !canHold(world, cursor.above())) continue;
			Vec3 top = new Vec3(Mth.clamp(eye.x, cursor.getX() + 0.05, cursor.getX() + 0.95), cursor.getY() + 1.0,
					Mth.clamp(eye.z, cursor.getZ() + 0.05, cursor.getZ() + 0.95));
			if (top.y >= eye.y) continue;
			BlockPos spot = cursor.above().immutable();
			float[] rot = Mlg.rotationTo(eye, top, p.getYRot());
			if (use(client, p, bucket, rot[0], rot[1])) started(spot);
			return;
		}
	}

	private static boolean canHold(ClientLevel world, BlockPos pos) {
		return world.getBlockState(pos).canBeReplaced() && world.getFluidState(pos).isEmpty()
				&& !world.environmentAttributes().getValue(EnvironmentAttributes.WATER_EVAPORATES, pos);
	}

	private static void started(BlockPos spot) {
		water = PvpTricksMod.config.antiWebPickUp ? spot : null;
		age = 0;
		stuck = 0;
		cooldown = COOLDOWN;
	}

	private static void pickUp(Minecraft client, ClientLevel world, LocalPlayer p) {
		boolean source = world.getFluidState(water).is(FluidTags.WATER) && world.getFluidState(water).isSource();
		if (++age > GIVE_UP || !source && age > 10 + Util.rttTicks(client)) {
			water = null;
			return;
		}
		if (!source || age < 6 || WebTrap.inWeb(world, p.getBoundingBox()) && age < 40) return;
		int bucket = Tricks.findHotbar(p.getInventory(), s -> s.is(Items.BUCKET));
		if (bucket < 0) {
			water = null;
			return;
		}
		Vec3 center = Vec3.atCenterOf(water);
		double range = p.blockInteractionRange() - 0.3;
		if (p.getEyePosition().distanceToSqr(center) > range * range) return;
		float[] rot = Mlg.rotationTo(p.getEyePosition(), center, p.getYRot());
		if (use(client, p, bucket, rot[0], rot[1])) {
			water = null;
			cooldown = COOLDOWN;
		}
	}

	private static boolean use(Minecraft client, LocalPlayer p, int slot, float yaw, float pitch) {
		boolean show = PvpTricksMod.config.antiWebShow;
		float realYaw = p.getYRot(), realPitch = p.getXRot();
		if (!Tricks.use(client, slot, yaw, pitch, show)) return false;
		if (show) Visuals.flick(Mth.wrapDegrees(yaw - realYaw), pitch - realPitch, 2);
		return true;
	}

	public static void reset() {
		water = null;
		stuck = 0;
		cooldown = 0;
	}
}
