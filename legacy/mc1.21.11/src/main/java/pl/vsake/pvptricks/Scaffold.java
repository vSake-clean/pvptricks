package pl.vsake.pvptricks;

import net.minecraft.block.BlockState;
import net.minecraft.block.FallingBlock;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.option.GameOptions;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.item.BlockItem;
import net.minecraft.item.ItemStack;
import net.minecraft.network.packet.c2s.play.PlayerMoveC2SPacket;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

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

	private static boolean holdsBlock(ClientPlayerEntity p) {
		return p.getMainHandStack().getItem() instanceof BlockItem || p.getOffHandStack().getItem() instanceof BlockItem;
	}

	/** Początek ticka (przed odczytem klawiszy): tryb legit wciska Shift przy krawędzi. */
	public static void startTick(MinecraftClient client) {
		if (pressed) release(client);
		Config cfg = PvpTricksMod.config;
		ClientPlayerEntity p = client.player;
		if (!cfg.scaffold || cfg.scaffoldMode != Config.ScaffoldMode.LEGIT || p == null || client.world == null
				|| client.currentScreen != null || Freecam.active() || client.options.getSneakToggled().getValue()) {
			sneakTicks = 0;
			return;
		}
		GameOptions o = client.options;
		boolean moving = o.forwardKey.isPressed() || o.backKey.isPressed() || o.leftKey.isPressed() || o.rightKey.isPressed();
		boolean allowed = moving && p.isOnGround() && !p.getAbilities().flying && !p.hasVehicle() && !o.jumpKey.isPressed()
				&& (!cfg.scaffoldBlockOnly || holdsBlock(p)) && (!cfg.scaffoldBackOnly || o.backKey.isPressed());
		if (allowed && nearEdge(client.world, p)) sneakTicks = cfg.scaffoldSneakTicks;
		if (sneakTicks > 0) {
			sneakTicks--;
			if (!o.sneakKey.isPressed()) {
				o.sneakKey.setPressed(true);
				pressed = true;
			}
		}
	}

	/**
	 * Krawędź: pod środkiem gracza teraz albo za tick (przy obecnej prędkości) nie ma już nic, na czym
	 * by stał. Wtedy kucnięcie trzyma go jeszcze na bloku.
	 */
	private static boolean nearEdge(ClientWorld world, ClientPlayerEntity p) {
		Vec3d v = p.getVelocity();
		double[] ahead = {0.0, 1.0, 2.0};
		for (double k : ahead) {
			BlockPos below = BlockPos.ofFloored(p.getX() + v.x * k, p.getY() - 0.5, p.getZ() + v.z * k);
			if (world.getBlockState(below).getCollisionShape(world, below).isEmpty()) return true;
		}
		return false;
	}

	/** Koniec ticka: Shift wraca do tego, co gracz trzyma naprawdę; tryb stawiania stawia blok. */
	public static void endTick(MinecraftClient client) {
		if (pressed) release(client);
		Config cfg = PvpTricksMod.config;
		ClientPlayerEntity p = client.player;
		if (!cfg.scaffold || cfg.scaffoldMode != Config.ScaffoldMode.PLACE || p == null || client.world == null
				|| client.interactionManager == null || client.currentScreen != null || Freecam.active() || p.getAbilities().flying) {
			return;
		}
		ClientWorld world = client.world;
		Vec3d v = p.getVelocity();
		BlockPos under = BlockPos.ofFloored(p.getX(), p.getY() - 0.5, p.getZ());
		BlockPos ahead = BlockPos.ofFloored(p.getX() + v.x * 2, p.getY() - 0.5, p.getZ() + v.z * 2);
		int placed = 0;
		for (BlockPos target : new BlockPos[] {under, ahead}) {
			if (placed >= 2 || !world.getBlockState(target).isReplaceable()) continue;
			if (place(client, world, p, target)) {
				placed++;
				continue;
			}
			// Po skosie: najpierw blok obok, do którego da się przykleić ten pod nogami.
			for (Direction d : Direction.Type.HORIZONTAL) {
				BlockPos side = target.offset(d);
				if (world.getBlockState(side).isReplaceable() && place(client, world, p, side)) {
					placed++;
					if (place(client, world, p, target)) placed++;
					break;
				}
			}
		}
	}

	private static boolean place(MinecraftClient client, ClientWorld world, ClientPlayerEntity p, BlockPos target) {
		for (Direction d : SUPPORT) {
			BlockPos neighbor = target.offset(d);
			BlockState state = world.getBlockState(neighbor);
			if (state.isReplaceable() || state.getCollisionShape(world, neighbor).isEmpty()) continue;
			if (!selectBlock(p)) return false;
			Direction face = d.getOpposite();
			Vec3d hit = Vec3d.ofCenter(neighbor).add(Vec3d.of(face.getVector()).multiply(0.5));
			if (hit.squaredDistanceTo(p.getEyePos()) > 4.5 * 4.5) return false;
			if (PvpTricksMod.config.scaffoldRotate && client.getNetworkHandler() != null) {
				Vec3d diff = hit.subtract(p.getEyePos());
				float yaw = (float) (MathHelper.atan2(diff.z, diff.x) * MathHelper.DEGREES_PER_RADIAN) - 90f;
				float pitch = (float) -(MathHelper.atan2(diff.y, diff.horizontalLength()) * MathHelper.DEGREES_PER_RADIAN);
				client.getNetworkHandler().sendPacket(new PlayerMoveC2SPacket.LookAndOnGround(yaw, pitch, p.isOnGround(), p.horizontalCollision));
			}
			Hand hand = p.getMainHandStack().getItem() instanceof BlockItem ? Hand.MAIN_HAND : Hand.OFF_HAND;
			ActionResult result = client.interactionManager.interactBlock(p, hand, new BlockHitResult(hit, face, neighbor, false));
			if (result.isAccepted()) {
				p.swingHand(hand);
				return true;
			}
			return false;
		}
		return false;
	}

	/** Blok w ręce; jeśli nie ma, przełącza hotbar na pierwszy pełny blok (bez piasku i żwiru). */
	private static boolean selectBlock(ClientPlayerEntity p) {
		if (holdsBlock(p)) return true;
		for (int i = 0; i < 9; i++) {
			ItemStack stack = p.getInventory().getStack(i);
			if (stack.getItem() instanceof BlockItem item && !(item.getBlock() instanceof FallingBlock)
					&& item.getBlock().getDefaultState().isFullCube(p.getEntityWorld(), p.getBlockPos())) {
				p.getInventory().setSelectedSlot(i);
				return true;
			}
		}
		return false;
	}

	private static void release(MinecraftClient client) {
		pressed = false;
		client.options.sneakKey.setPressed(false);
		KeyBinding.updatePressedStates();
	}

	public static void reset() {
		sneakTicks = 0;
		pressed = false;
	}

	public static boolean sneaking() {
		return pressed;
	}
}
