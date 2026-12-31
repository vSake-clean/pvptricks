package pl.vsake.pvptricks;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.FallingBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Clutch blokami, na dwa sposoby:
 * <ul>
 * <li>łapanie: gdy lecisz w pustkę albo na bolesny upadek, mod przewiduje tor i dostawia od najbliższej ściany
 * blok (w razie potrzeby kilka po kolei) tam, gdzie zaraz będą twoje nogi;</li>
 * <li>miękkie lądowanie: tuż nad ziemią kładzie slime, sypki śnieg, siano, miód, pnącza albo pajęczynę.
 * Działa też w Netherze, gdzie MLG wodą nie ma szans.</li>
 * </ul>
 */
public final class BlockClutch {
	private static final int SIM_TICKS = 70;
	/** Tak daleko naprzód szukamy miejsca na blok; dalej tor jest zbyt niepewny. */
	private static final int CATCH_TICKS = 16;
	private static final int MAX_CHAIN = 7;
	private static final int PER_TICK = 2;
	/** Złapanie musi skrócić upadek przynajmniej o tyle kratek. */
	private static final int MIN_GAIN = 3;

	/** Najpierw w poziomie: blok przy moście widać lepiej niż ten pod nim. */
	private static final Direction.Axis[][] ORDERS = {
			{Direction.Axis.X, Direction.Axis.Z, Direction.Axis.Y}, {Direction.Axis.Z, Direction.Axis.X, Direction.Axis.Y},
			{Direction.Axis.Y, Direction.Axis.X, Direction.Axis.Z}, {Direction.Axis.Y, Direction.Axis.Z, Direction.Axis.X}};

	/** Od najpewniejszego. Pełny blok musi się zmieścić pod nogami, pnącza i pajęczyna mogą stanąć w graczu. */
	private static final List<Predicate<ItemStack>> SOFT = List.of(
			s -> s.is(Items.SLIME_BLOCK), s -> s.is(Items.POWDER_SNOW_BUCKET), s -> s.is(Items.HAY_BLOCK),
			s -> s.is(Items.HONEY_BLOCK), s -> s.is(Items.TWISTING_VINES), s -> s.is(Items.COBWEB));

	/** Upadek policzony naprzód. @param height ile kratek spadniesz, @param ground null, gdy lecisz w pustkę */
	record Fall(double height, BlockPos ground, int ticks, List<Vec3> path) {
	}

	/** Gdzie już leży coś miękkiego: jedno na upadek, żeby nie stawiać wieży. */
	private static BlockPos softPlaced;
	private static int softAge;

	private BlockClutch() {
	}

	public static void reset() {
		softPlaced = null;
	}

	public static void tick(Minecraft client) {
		Config cfg = PvpTricksMod.config;
		LocalPlayer p = client.player;
		ClientLevel world = client.level;
		if (!cfg.blockClutch || p == null || world == null || client.gameMode == null) return;
		if (softPlaced != null && (p.onGround() || ++softAge > 20)) softPlaced = null;
		if (client.gui.screen() != null || !falling(p) || p.isUsingItem() || Freecam.active() || Easy360.active()) return;

		Fall fall = predict(world, p, client);
		if (fall == null) return;
		boolean water = cfg.mlg && fall.ground() != null && Tricks.findHotbar(p.getInventory(), s -> s.is(Items.WATER_BUCKET)) >= 0
				&& !Mlg.evaporates(world, fall.ground().above());
		if (water) return; // MLG wodą zrobi to lepiej i zabierze wodę z powrotem.
		if (cfg.clutchSoft && fall.ground() != null && softPlaced == null && land(client, world, p, fall)) return;
		if (cfg.clutchCatch && shouldCatch(cfg, p, fall)) catchFall(client, world, p, fall);
	}

	private static boolean falling(LocalPlayer p) {
		return !p.onGround() && !p.isSpectator() && !p.getAbilities().flying && !p.getAbilities().invulnerable && !p.isPassenger()
				&& !p.isInWater() && !p.isInLava() && !p.onClimbable() && !p.isFallFlying()
				&& !p.hasEffect(MobEffects.SLOW_FALLING) && !p.hasEffect(MobEffects.LEVITATION);
	}

	/** Tor lotu z obecnym ruchem i klawiszami; null, gdy lądowanie nie zaboli. */
	static Fall predict(ClientLevel world, LocalPlayer p, Minecraft client) {
		JumpSim s = new JumpSim();
		s.x = p.getX();
		s.y = p.getY();
		s.z = p.getZ();
		Vec3 v = p.getDeltaMovement();
		s.vx = v.x;
		s.vy = v.y;
		s.vz = v.z;
		boolean forward = false, left = false, right = false;
		if (client.options != null) {
			forward = client.options.keyUp.isDown();
			left = client.options.keyLeft.isDown();
			right = client.options.keyRight.isDown();
		}
		BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
		JumpSim.Blocks blocks = (x, y, z) -> {
			BlockState state = world.getBlockState(cursor.set(x, y, z));
			return stops(world, cursor, state);
		};
		List<Vec3> path = new ArrayList<>(SIM_TICKS);
		path.add(p.position());
		double top = Math.max(p.getY() + p.fallDistance, p.getY());
		for (int i = 1; i <= SIM_TICKS; i++) {
			s.step(blocks, p.getYRot(), forward, (left ? 1 : 0) - (right ? 1 : 0), false, p.isSprinting());
			top = Math.max(top, s.y);
			path.add(new Vec3(s.x, s.y, s.z));
			if (s.onGround) {
				BlockPos ground = groundAt(world, s);
				double height = top - s.y;
				return ground == null || soft(world.getBlockState(ground)) || !hurts(p, height) ? null : new Fall(height, ground, i, path);
			}
			if (s.y < world.getMinY() - 4) break;
		}
		return new Fall(Double.POSITIVE_INFINITY, null, path.size() - 1, path);
	}

	/** Blok, na którym staje gracz: pod środkiem, a na krawędzi pod którymś rogiem. */
	private static BlockPos groundAt(ClientLevel world, JumpSim s) {
		double[][] points = {{0, 0}, {-0.29, -0.29}, {0.29, -0.29}, {-0.29, 0.29}, {0.29, 0.29}};
		for (double[] o : points) {
			BlockPos pos = BlockPos.containing(s.x + o[0], s.y - 0.5, s.z + o[1]);
			BlockState state = world.getBlockState(pos);
			if (stops(world, pos, state)) return pos;
		}
		return null;
	}

	private static boolean stops(ClientLevel world, BlockPos pos, BlockState state) {
		return !state.getCollisionShape(world, pos).isEmpty() || soft(state);
	}

	private static boolean soft(BlockState state) {
		return !state.getFluidState().isEmpty() || state.is(Blocks.SLIME_BLOCK) || state.is(Blocks.HAY_BLOCK)
				|| state.is(Blocks.HONEY_BLOCK) || state.is(Blocks.POWDER_SNOW) || state.is(Blocks.COBWEB);
	}

	private static boolean hurts(LocalPlayer p, double height) {
		return height > p.getAttributeValue(Attributes.SAFE_FALL_DISTANCE) + 0.5 && p.getAttributeValue(Attributes.FALL_DAMAGE_MULTIPLIER) > 0;
	}

	/** Kiedy łapać: nie na życzenie (Shift, elytra) i nie wtedy, gdy spadasz na kogoś z mace. */
	private static boolean shouldCatch(Config cfg, LocalPlayer p, Fall fall) {
		if (p.isShiftKeyDown() || p.getItemBySlot(EquipmentSlot.CHEST).has(DataComponents.GLIDER)) return false;
		if (fall.ground() == null) return true;
		return fall.height() >= cfg.clutchMinFall && Tricks.findHotbar(p.getInventory(), s -> s.is(Items.MACE)) < 0;
	}

	// ------------------------------------------------------------------ miękkie lądowanie

	private static boolean land(Minecraft client, ClientLevel world, LocalPlayer p, Fall fall) {
		if (fall.ticks() > 3) return false;
		BlockPos spot = fall.ground().above();
		BlockState ground = world.getBlockState(fall.ground());
		if (!world.getBlockState(spot).canBeReplaced() || !ground.isCollisionShapeFullBlock(world, fall.ground())) return false;
		// Najbliższy punkt ziemi, nie środek kratki: przy szybkim spadaniu liczy się każdy centymetr zasięgu.
		BlockPos g = fall.ground();
		BlockHitResult hit = new BlockHitResult(new Vec3(Math.clamp(p.getX(), g.getX() + 0.05, g.getX() + 0.95), g.getY() + 1,
				Math.clamp(p.getZ(), g.getZ() + 0.05, g.getZ() + 0.95)), Direction.UP, g, false);
		double range = p.blockInteractionRange() - 0.02;
		if (hit.getLocation().distanceToSqr(p.getEyePosition()) > range * range || !Placing.visible(world, p, hit)) return false;
		boolean inside = new AABB(spot).intersects(p.getBoundingBox());
		for (int i = 0; i < SOFT.size(); i++) {
			if (inside && i < 4 || i == 0 && p.isShiftKeyDown()) continue;
			int slot = Tricks.findHotbar(p.getInventory(), SOFT.get(i));
			if (slot < 0) continue;
			if (place(client, p, slot, hit)) {
				softPlaced = spot;
				softAge = 0;
				return true;
			}
		}
		return false;
	}

	// ------------------------------------------------------------------ łapanie

	/** Ściana, od której można zacząć: kratka przed nią i kliknięcie, które postawi tam blok. */
	private static final class Wall {
		final BlockPos cell;
		final BlockHitResult hit;
		Boolean seen;

		Wall(BlockPos cell, BlockHitResult hit) {
			this.cell = cell;
			this.hit = hit;
		}

		/** Promień kosztuje najwięcej, więc dopiero gdy ta ściana naprawdę jest potrzebna. */
		boolean visible(ClientLevel world, LocalPlayer p) {
			if (seen == null) seen = Placing.visible(world, p, hit);
			return seen;
		}
	}

	private static void catchFall(Minecraft client, ClientLevel world, LocalPlayer p, Fall fall) {
		int slot = blockSlot(world, p);
		if (slot < 0) return;
		List<Wall> walls = walls(world, p);
		if (walls.isEmpty()) return;
		Map<BlockPos, Boolean> usable = new HashMap<>();
		List<Vec3> path = fall.path();
		for (int k = 1; k < path.size() && k <= CATCH_TICKS; k++) {
			Vec3 before = path.get(k - 1), now = path.get(k);
			// Warstwy, w które nogi wchodzą z góry w tym ticku, od najwyższej.
			for (int y = (int) Math.floor(before.y + 1.0e-6) - 1; y >= Math.floor(now.y); y--) {
				if (fall.ground() != null && y + 1 - path.get(path.size() - 1).y < MIN_GAIN) return;
				List<BlockPos> chain = chain(world, p, walls, usable, BlockPos.containing(now.x, y, now.z), Math.min(MAX_CHAIN, PER_TICK * k));
				if (chain == null) continue;
				for (int i = 0; i < chain.size() && i < PER_TICK; i++) {
					BlockHitResult hit = Placing.support(world, p, chain.get(i));
					if (hit == null || !place(client, p, slot, hit)) break;
				}
				return;
			}
		}
	}

	/** Ściany w zasięgu ręki zwrócone do ciebie. */
	private static List<Wall> walls(ClientLevel world, LocalPlayer p) {
		List<Wall> out = new ArrayList<>();
		Vec3 eye = p.getEyePosition();
		double range = p.blockInteractionRange() * p.blockInteractionRange();
		int r = (int) Math.ceil(p.blockInteractionRange());
		BlockPos center = BlockPos.containing(eye);
		for (BlockPos cursor : BlockPos.betweenClosed(center.offset(-r, -r, -r), center.offset(r, r, r))) {
			BlockState state = world.getBlockState(cursor);
			if (state.isAir() || !Placing.holds(world, cursor, state)) continue;
			for (Direction d : Direction.values()) {
				double front = switch (d) {
					case UP -> eye.y - cursor.getY() - 1;
					case DOWN -> cursor.getY() - eye.y;
					case SOUTH -> eye.z - cursor.getZ() - 1;
					case NORTH -> cursor.getZ() - eye.z;
					case EAST -> eye.x - cursor.getX() - 1;
					case WEST -> cursor.getX() - eye.x;
				};
				if (front <= 0) continue;
				BlockPos cell = cursor.relative(d);
				if (!world.getBlockState(cell).canBeReplaced()) continue;
				BlockHitResult hit = Placing.face(cursor.immutable(), d);
				if (hit.getLocation().distanceToSqr(eye) < range) out.add(new Wall(cell, hit));
			}
		}
		return out;
	}

	/** Najkrótszy ciąg bloków od ściany do {@code target} (pierwszy stoi przy ścianie) albo null. */
	private static List<BlockPos> chain(ClientLevel world, LocalPlayer p, List<Wall> walls, Map<BlockPos, Boolean> usable, BlockPos target, int max) {
		if (!usable(world, p, usable, target)) return null;
		for (int length = 1; length <= max; length++) {
			for (Wall wall : walls) {
				if (wall.cell.distManhattan(target) != length - 1) continue;
				for (Direction.Axis[] order : ORDERS) {
					List<BlockPos> line = line(world, p, usable, wall.cell, target, order);
					if (line != null && wall.visible(world, p)) return line;
					if (length <= 2) break; // Tak krótką drogę da się przejść tylko na jeden sposób.
				}
			}
		}
		return null;
	}

	/** Droga prostymi odcinkami, oś po osi; null, gdy coś (albo ty) stoi na drodze. */
	private static List<BlockPos> line(ClientLevel world, LocalPlayer p, Map<BlockPos, Boolean> usable, BlockPos from, BlockPos to, Direction.Axis[] order) {
		List<BlockPos> out = new ArrayList<>();
		BlockPos at = from;
		if (!usable(world, p, usable, at)) return null;
		out.add(at);
		for (Direction.Axis axis : order) {
			int left = to.get(axis) - at.get(axis);
			for (int i = 0; i < Math.abs(left); i++) {
				at = at.relative(axis, Integer.signum(left));
				if (!usable(world, p, usable, at)) return null;
				out.add(at);
			}
		}
		return out;
	}

	private static boolean usable(ClientLevel world, LocalPlayer p, Map<BlockPos, Boolean> known, BlockPos pos) {
		return known.computeIfAbsent(pos, at -> !new AABB(at).intersects(p.getBoundingBox()) && Placing.free(world, at));
	}

	/** Najliczniejszy zwykły pełny blok z hotbara; bez piasku, skrzyń i kryształowych rzeczy, które szkoda zmarnować. */
	private static int blockSlot(ClientLevel world, LocalPlayer p) {
		Inventory inv = p.getInventory();
		int best = -1, count = 0;
		for (int i = 0; i < 9; i++) {
			ItemStack s = inv.getItem(i);
			if (!(s.getItem() instanceof BlockItem item) || s.getCount() <= count) continue;
			Block block = item.getBlock();
			if (block instanceof FallingBlock || block instanceof EntityBlock || s.is(Items.TNT) || s.is(Items.RESPAWN_ANCHOR)
					|| s.is(Items.GLOWSTONE) || !block.defaultBlockState().isCollisionShapeFullBlock(world, p.blockPosition())) continue;
			best = i;
			count = s.getCount();
		}
		return best;
	}

	private static boolean place(Minecraft client, LocalPlayer p, int slot, BlockHitResult hit) {
		Config cfg = PvpTricksMod.config;
		boolean turn = cfg.clutchRotate && client.getConnection() != null;
		if (turn) {
			float[] rot = Mlg.rotationTo(p.getEyePosition(), hit.getLocation(), p.getYRot());
			client.getConnection().send(new ServerboundMovePlayerPacket.Rot(rot[0], rot[1], p.onGround(), p.horizontalCollision));
		}
		boolean done = Placing.click(client, slot, hit, cfg.clutchShow, true);
		if (turn) client.getConnection().send(new ServerboundMovePlayerPacket.Rot(p.getYRot(), p.getXRot(), p.onGround(), p.horizontalCollision));
		return done;
	}
}
