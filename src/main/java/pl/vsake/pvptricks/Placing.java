package pl.vsake.pvptricks;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import pl.vsake.pvptricks.mixin.InteractionManagerAccessor;

/** Stawianie bloków z hotbara w jednym ticku: szukanie ściany, do której da się przykleić blok, i samo kliknięcie. */
final class Placing {
	private Placing() {
	}

	/** Kliknięcie w sąsiada, po którym blok stanie w {@code target}; null, gdy się nie da z tego miejsca. */
	static BlockHitResult support(ClientLevel world, LocalPlayer p, BlockPos target) {
		Vec3 eye = p.getEyePosition();
		BlockHitResult best = null;
		double bestD = p.blockInteractionRange() * p.blockInteractionRange();
		for (Direction d : Direction.values()) {
			BlockPos neighbor = target.relative(d);
			BlockState state = world.getBlockState(neighbor);
			if (!holds(world, neighbor, state)) continue;
			BlockHitResult hit = face(neighbor, d.getOpposite());
			double dist = hit.getLocation().distanceToSqr(eye);
			if (dist < bestD && visible(world, p, hit)) {
				bestD = dist;
				best = hit;
			}
		}
		return best;
	}

	/** Pełny blok bez własnego menu: kliknięcie w skrzynię otworzyłoby skrzynię. */
	static boolean holds(ClientLevel world, BlockPos pos, BlockState state) {
		return !state.canBeReplaced() && state.isCollisionShapeFullBlock(world, pos) && !state.hasBlockEntity()
				&& !state.is(Blocks.RESPAWN_ANCHOR) && state.getMenuProvider(world, pos) == null;
	}

	static BlockHitResult face(BlockPos pos, Direction face) {
		return new BlockHitResult(Vec3.atCenterOf(pos).add(Vec3.atLowerCornerOf(face.getUnitVec3i()).scale(0.5)), face, pos, false);
	}

	/** Widoczna, najbliższa ściana bloku w zasięgu albo null. */
	static BlockHitResult visibleFace(ClientLevel world, LocalPlayer p, BlockPos pos) {
		BlockHitResult best = null;
		double bestD = p.blockInteractionRange() * p.blockInteractionRange();
		for (Direction d : Direction.values()) {
			BlockHitResult hit = face(pos, d);
			double dist = hit.getLocation().distanceToSqr(p.getEyePosition());
			if (dist < bestD && visible(world, p, hit)) {
				bestD = dist;
				best = hit;
			}
		}
		return best;
	}

	/** Czy widać tę ścianę bloku: oko po jej stronie i nic po drodze. */
	static boolean visible(ClientLevel world, LocalPlayer p, BlockHitResult face) {
		Vec3 eye = p.getEyePosition(), point = face.getLocation();
		if (eye.subtract(point).dot(Vec3.atLowerCornerOf(face.getDirection().getUnitVec3i())) <= 0) return false;
		BlockHitResult ray = world.clip(new ClipContext(eye, point, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p));
		return ray.getType() == HitResult.Type.MISS || ray.getBlockPos().equals(face.getBlockPos());
	}

	/** Czy pełny blok zmieści się w tym miejscu (nikt w nim nie stoi). */
	static boolean free(ClientLevel world, BlockPos pos) {
		return world.getBlockState(pos).canBeReplaced()
				&& world.getEntities((Entity) null, new AABB(pos), e -> e.isAlive() && (e instanceof LivingEntity
						|| e instanceof net.minecraft.world.entity.boss.enderdragon.EndCrystal)).isEmpty();
	}

	/** Prawy przycisk przedmiotem z danego slotu w dany punkt: zmiana slotu, kliknięcie i powrót w jednym ticku. */
	static boolean click(Minecraft client, int slot, BlockHitResult hit, boolean show, boolean flick) {
		LocalPlayer p = client.player;
		if (p == null || client.gameMode == null || p.isUsingItem() || p.isSpectator()) return false;
		Inventory inv = p.getInventory();
		int previous = inv.getSelectedSlot();
		if (show && slot != previous) Visuals.showSlot(slot);
		inv.setSelectedSlot(slot);
		InteractionResult result = client.gameMode.useItemOn(p, InteractionHand.MAIN_HAND, hit);
		if (result.consumesAction()) p.swing(InteractionHand.MAIN_HAND, p.getMainHandItem().getInteractAnimation(), false);
		inv.setSelectedSlot(previous);
		((InteractionManagerAccessor) client.gameMode).pvptricks$syncSelectedSlot();
		if (show && flick && result.consumesAction()) flickTo(p, hit.getLocation());
		return result.consumesAction();
	}

	static void flickTo(LocalPlayer p, Vec3 point) {
		float[] rot = Mlg.rotationTo(p.getEyePosition(), point, p.getYRot());
		Visuals.flick(Mth.wrapDegrees(rot[0] - p.getYRot()), rot[1] - p.getXRot(), 2);
	}

	/**
	 * Miejsce na blok obok celu, z którego wybuch zabierze mu najwięcej, a ciebie nie zabije.
	 * @param crystal true: obsydian pod kryształ; false: respawn anchor
	 */
	static BlockPos besideTarget(ClientLevel world, LocalPlayer p, LivingEntity target, boolean crystal, float minDamage) {
		BlockPos feet = target.blockPosition();
		BlockPos best = null;
		double bestScore = 0;
		for (BlockPos cursor : BlockPos.betweenClosed(feet.offset(-2, -1, -2), feet.offset(2, 0, 2))) {
			if (!world.getBlockState(cursor).canBeReplaced()) continue;
			BlockPos pos = cursor.immutable();
			if (!free(world, pos) || crystal && !roomForCrystal(world, pos) || support(world, p, pos) == null) continue;
			Vec3 center = crystal ? Blast.crystalOn(pos) : Vec3.atCenterOf(pos);
			float radius = crystal ? Blast.CRYSTAL : Blast.ANCHOR;
			BlockPos gone = crystal ? null : pos, solid = crystal ? pos : null;
			float damage = Blast.damage(target, center, radius, gone, solid);
			if (damage < minDamage || Blast.kills(p, center, radius, gone, solid)) continue;
			double score = damage - 0.35 * Blast.damage(p, center, radius, gone, solid);
			if (best == null || score > bestScore) {
				bestScore = score;
				best = pos;
			}
		}
		return best;
	}

	/** Nad blokiem jest powietrze i nic nie stoi w dwóch kratkach - tego gra wymaga od kryształu. */
	static boolean roomForCrystal(ClientLevel world, BlockPos base) {
		BlockPos above = base.above();
		return world.isEmptyBlock(above) && world.getEntities((Entity) null,
				new AABB(above.getX(), above.getY(), above.getZ(), above.getX() + 1, above.getY() + 2, above.getZ() + 1), e -> true).isEmpty();
	}
}
