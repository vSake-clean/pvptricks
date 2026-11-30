package pl.vsake.pvptricks;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.FallingBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Scaffold w dwóch trybach.
 * <ul>
 * <li>Legit: mod nic nie stawia. Gdy za chwilę środek gracza będzie nad pustką (krawędź bloku), mod na
 * kilka ticków wciska Shift, więc gra zatrzymuje cię na krawędzi jak przy ręcznym kucnięciu. Bloki
 * stawiasz sam.</li>
 * <li>Stawianie: pod nogami, gdy jest tam pustka, mod sam stawia blok z hotbara, przyklejony do bloku
 * obok (albo poniżej), i może wysłać serwerowi spojrzenie na ten blok.</li>
 * </ul>
 */
public final class Scaffold {
	private static final Direction[] SUPPORT = {Direction.DOWN, Direction.NORTH, Direction.SOUTH, Direction.WEST, Direction.EAST};

	private static int sneakTicks;
	private static boolean pressed;

	private Scaffold() {
	}

	private static boolean holdsBlock(LocalPlayer p) {
		return p.getMainHandItem().getItem() instanceof BlockItem || p.getOffhandItem().getItem() instanceof BlockItem;
	}

	/** Początek ticka (przed odczytem klawiszy): tryb legit wciska Shift przy krawędzi. */
	public static void startTick(Minecraft client) {
		if (pressed) release(client);
		Config cfg = PvpTricksMod.config;
		LocalPlayer p = client.player;
		if (!cfg.scaffold || cfg.scaffoldMode != Config.ScaffoldMode.LEGIT || p == null || client.level == null
				|| client.gui.screen() != null || Freecam.active() || client.options.toggleCrouch().get()) {
			sneakTicks = 0;
			return;
		}
		Options o = client.options;
		boolean moving = o.keyUp.isDown() || o.keyDown.isDown() || o.keyLeft.isDown() || o.keyRight.isDown();
		boolean allowed = moving && p.onGround() && !p.getAbilities().flying && !p.isPassenger() && !o.keyJump.isDown()
				&& (!cfg.scaffoldBlockOnly || holdsBlock(p)) && (!cfg.scaffoldBackOnly || o.keyDown.isDown());
		if (allowed && nearEdge(client.level, p)) sneakTicks = cfg.scaffoldSneakTicks;
		if (sneakTicks > 0) {
			sneakTicks--;
			if (!o.keyShift.isDown()) {
				o.keyShift.setDown(true);
				pressed = true;
			}
		}
	}

	/**
	 * Krawędź: pod środkiem gracza teraz albo za tick (przy obecnej prędkości) nie ma już nic, na czym
	 * by stał. Wtedy kucnięcie trzyma go jeszcze na bloku.
	 */
	private static boolean nearEdge(ClientLevel world, LocalPlayer p) {
		Vec3 v = p.getDeltaMovement();
		double[] ahead = {0.0, 1.0, 2.0};
		for (double k : ahead) {
			BlockPos below = BlockPos.containing(p.getX() + v.x * k, p.getY() - 0.5, p.getZ() + v.z * k);
			if (world.getBlockState(below).getCollisionShape(world, below).isEmpty()) return true;
		}
		return false;
	}

	/** Koniec ticka: Shift wraca do tego, co gracz trzyma naprawdę; tryb stawiania stawia blok. */
	public static void endTick(Minecraft client) {
		if (pressed) release(client);
		Config cfg = PvpTricksMod.config;
		LocalPlayer p = client.player;
		if (!cfg.scaffold || cfg.scaffoldMode != Config.ScaffoldMode.PLACE || p == null || client.level == null
				|| client.gameMode == null || client.gui.screen() != null || Freecam.active() || p.getAbilities().flying) {
			return;
		}
		ClientLevel world = client.level;
		Vec3 v = p.getDeltaMovement();
		BlockPos under = BlockPos.containing(p.getX(), p.getY() - 0.5, p.getZ());
		BlockPos ahead = BlockPos.containing(p.getX() + v.x * 2, p.getY() - 0.5, p.getZ() + v.z * 2);
		int placed = 0;
		for (BlockPos target : new BlockPos[] {under, ahead}) {
			if (placed >= 2 || !world.getBlockState(target).canBeReplaced()) continue;
			if (place(client, world, p, target)) {
				placed++;
				continue;
			}
			// Po skosie: najpierw blok obok, do którego da się przykleić ten pod nogami.
			for (Direction d : Direction.Plane.HORIZONTAL) {
				BlockPos side = target.relative(d);
				if (world.getBlockState(side).canBeReplaced() && place(client, world, p, side)) {
					placed++;
					if (place(client, world, p, target)) placed++;
					break;
				}
			}
		}
	}

	private static boolean place(Minecraft client, ClientLevel world, LocalPlayer p, BlockPos target) {
		for (Direction d : SUPPORT) {
			BlockPos neighbor = target.relative(d);
			BlockState state = world.getBlockState(neighbor);
			if (state.canBeReplaced() || state.getCollisionShape(world, neighbor).isEmpty()) continue;
			if (!selectBlock(p)) return false;
			Direction face = d.getOpposite();
			Vec3 hit = Vec3.atCenterOf(neighbor).add(Vec3.atLowerCornerOf(face.getUnitVec3i()).scale(0.5));
			if (hit.distanceToSqr(p.getEyePosition()) > 4.5 * 4.5) return false;
			if (PvpTricksMod.config.scaffoldRotate && client.getConnection() != null) {
				Vec3 diff = hit.subtract(p.getEyePosition());
				float yaw = (float) (Mth.atan2(diff.z, diff.x) * Mth.RAD_TO_DEG) - 90f;
				float pitch = (float) -(Mth.atan2(diff.y, diff.horizontalDistance()) * Mth.RAD_TO_DEG);
				client.getConnection().send(new ServerboundMovePlayerPacket.Rot(yaw, pitch, p.onGround(), p.horizontalCollision));
			}
			InteractionHand hand = p.getMainHandItem().getItem() instanceof BlockItem ? InteractionHand.MAIN_HAND : InteractionHand.OFF_HAND;
			InteractionResult result = client.gameMode.useItemOn(p, hand, new BlockHitResult(hit, face, neighbor, false));
			if (result.consumesAction()) {
				p.swing(hand, p.getItemInHand(hand).getInteractAnimation(), false);
				return true;
			}
			return false;
		}
		return false;
	}

	/** Blok w ręce; jeśli nie ma, przełącza hotbar na pierwszy pełny blok (bez piasku i żwiru). */
	private static boolean selectBlock(LocalPlayer p) {
		if (holdsBlock(p)) return true;
		for (int i = 0; i < 9; i++) {
			ItemStack stack = p.getInventory().getItem(i);
			if (stack.getItem() instanceof BlockItem item && !(item.getBlock() instanceof FallingBlock)
					&& item.getBlock().defaultBlockState().isCollisionShapeFullBlock(p.level(), p.blockPosition())) {
				p.getInventory().setSelectedSlot(i);
				return true;
			}
		}
		return false;
	}

	private static void release(Minecraft client) {
		pressed = false;
		client.options.keyShift.setDown(false);
		KeyMapping.setAll();
	}

	public static void reset() {
		sneakTicks = 0;
		pressed = false;
	}

	public static boolean sneaking() {
		return pressed;
	}
}
