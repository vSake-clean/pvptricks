package pl.vsake.pvptricks;

import net.minecraft.block.BlockState;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.item.Items;
import net.minecraft.registry.tag.FluidTags;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.attribute.EnvironmentAttributes;

/**
 * MLG: tuż przed lądowaniem po długim upadku wylewa wodę z wiadra pod nogi (woda kasuje obrażenia
 * od upadku), a po lądowaniu nabiera ją z powrotem. Działa na końcu ticka klienta: pakiet ruchu z tego
 * ticka już poszedł, więc serwer stawia wodę, zanim gracz w kolejnym ticku dotknie ziemi.
 */
public final class Mlg {
	/** Ile ticków po lądowaniu czekamy z podniesieniem wody (serwer musi zdążyć zgasić upadek). */
	private static final int PICKUP_DELAY = 2;
	/** Po tylu tickach bez lądowania albo bez okazji do nabrania wody mod odpuszcza. */
	private static final int GIVE_UP = 60;
	/** Wodę wylewamy najpóźniej na tyle ticków przed lądowaniem, ile tu wpisane. */
	private static final int LEAD_TICKS = 2;

	/** Blok, w którym stoi wylana przez nas woda; null gdy nic nie czeka na podniesienie. */
	private static BlockPos placed;
	private static int age;
	private static int landedFor;
	/** Czy woda w {@link #placed} już się pojawiła (przy pingu przychodzi z opóźnieniem). */
	private static boolean seen;

	private Mlg() {
	}

	public static void reset() {
		placed = null;
	}

	public static void tick(MinecraftClient client) {
		ClientPlayerEntity player = client.player;
		ClientWorld world = client.world;
		if (player == null || world == null || client.interactionManager == null) return;
		if (placed != null) {
			pickUp(client, player, world);
			return;
		}
		if (!PvpTricksMod.config.mlg || client.currentScreen != null) return;
		tryPlace(client, player, world);
	}

	private static void tryPlace(MinecraftClient client, ClientPlayerEntity player, ClientWorld world) {
		Vec3d v = player.getVelocity();
		if (player.isOnGround() || v.y >= -0.2 || player.isSpectator() || player.getAbilities().flying
				|| player.getAbilities().invulnerable || player.hasVehicle() || player.isTouchingWater()
				|| player.isInLava() || player.isClimbing() || player.hasStatusEffect(StatusEffects.SLOW_FALLING)
				|| player.hasStatusEffect(StatusEffects.LEVITATION)) {
			return;
		}
		int bucket = Tricks.findHotbar(player.getInventory(), stack -> stack.isOf(Items.WATER_BUCKET));
		if (bucket < 0) return;

		// Tor upadku tick po ticku, aż hitbox gracza na coś trafi.
		Box box = player.getBoundingBox();
		double x = player.getX(), y = player.getY(), z = player.getZ();
		double vx = v.x, vy = v.y, vz = v.z;
		double gravity = player.getFinalGravity();
		BlockPos ground = null;
		int ticks = 0;
		for (int i = 1; i <= 40 && ground == null; i++) {
			// stretch, a nie offset: przy ~4 kratkach na tick hitbox przeskoczyłby cienką platformę.
			Box next = box.offset(x - player.getX(), y - player.getY(), z - player.getZ()).stretch(vx, vy, vz);
			if (!world.isSpaceEmpty(player, next)) {
				ground = groundUnder(world, box.offset(x - player.getX(), y - player.getY(), z - player.getZ()), vy);
				ticks = i;
				break;
			}
			x += vx;
			y += vy;
			z += vz;
			vy = (vy - gravity) * 0.98;
			vx *= 0.91;
			vz *= 0.91;
		}
		if (ground == null || ticks > LEAD_TICKS) return;

		// Czy upadek w ogóle by bolał.
		double fall = player.fallDistance + (player.getY() - (ground.getY() + 1));
		double safe = player.getAttributeValue(EntityAttributes.SAFE_FALL_DISTANCE);
		if (fall <= safe + 0.5 || player.getAttributeValue(EntityAttributes.FALL_DAMAGE_MULTIPLIER) <= 0.0) return;

		BlockPos water = ground.up();
		BlockState groundState = world.getBlockState(ground);
		if (!groundState.getFluidState().isEmpty() || !world.getFluidState(water).isEmpty()) return;
		if (groundState.isOf(net.minecraft.block.Blocks.SLIME_BLOCK) || groundState.isOf(net.minecraft.block.Blocks.HAY_BLOCK)
				|| groundState.isOf(net.minecraft.block.Blocks.POWDER_SNOW)) {
			return;
		}
		if (!world.getBlockState(water).isReplaceable()) return;
		if (world.getEnvironmentAttributes().getAttributeValue(EnvironmentAttributes.WATER_EVAPORATES_GAMEPLAY, water)) return;

		// Celujemy w górną ścianę bloku, w punkt najbliższy graczowi.
		Vec3d eye = player.getEyePos();
		Vec3d aim = new Vec3d(
				MathHelper.clamp(eye.x, ground.getX() + 0.05, ground.getX() + 0.95),
				ground.getY() + 1.0,
				MathHelper.clamp(eye.z, ground.getZ() + 0.05, ground.getZ() + 0.95));
		if (eye.squaredDistanceTo(aim) > square(player.getBlockInteractionRange() - 0.05)) return;

		float realPitch = player.getPitch(), realYaw = player.getYaw();
		float[] rot = rotationTo(eye, aim, realYaw);
		boolean show = PvpTricksMod.config.mlgShow;
		if (!Tricks.use(client, bucket, rot[0], rot[1], show)) return;
		if (show) Visuals.flick(MathHelper.wrapDegrees(rot[0] - realYaw), rot[1] - realPitch, 3);
		placed = water;
		age = 0;
		landedFor = 0;
		seen = false;
	}

	private static void pickUp(MinecraftClient client, ClientPlayerEntity player, ClientWorld world) {
		boolean source = world.getFluidState(placed).isIn(FluidTags.WATER) && world.getFluidState(placed).isStill();
		if (source) seen = true;
		if (++age > GIVE_UP || (seen && !source)) {
			placed = null;
			return;
		}
		if (!source) return;
		boolean landed = player.isOnGround() || player.isTouchingWater();
		landedFor = landed ? landedFor + 1 : 0;
		if (landedFor < PICKUP_DELAY || client.currentScreen != null) return;

		int bucket = Tricks.findHotbar(player.getInventory(), stack -> stack.isOf(Items.BUCKET));
		if (bucket < 0) {
			placed = null;
			return;
		}
		Vec3d eye = player.getEyePos();
		Vec3d aim = Vec3d.ofCenter(placed);
		if (eye.squaredDistanceTo(aim) > square(player.getBlockInteractionRange() - 0.3)) return;
		float realPitch = player.getPitch(), realYaw = player.getYaw();
		float[] rot = rotationTo(eye, aim, realYaw);
		boolean show = PvpTricksMod.config.mlgShow;
		if (Tricks.use(client, bucket, rot[0], rot[1], show)) {
			if (show) Visuals.flick(MathHelper.wrapDegrees(rot[0] - realYaw), rot[1] - realPitch, 2);
			placed = null;
		}
	}

	/** Najwyższy pełny blok pod hitboxem (środek i rogi), na którym gracz wyląduje. */
	private static BlockPos groundUnder(ClientWorld world, Box box, double vy) {
		double fromY = box.minY - 0.01;
		double toY = box.minY + vy - 1.0;
		BlockPos best = null;
		double[][] points = {
				{(box.minX + box.maxX) / 2, (box.minZ + box.maxZ) / 2},
				{box.minX + 0.01, box.minZ + 0.01}, {box.maxX - 0.01, box.minZ + 0.01},
				{box.minX + 0.01, box.maxZ - 0.01}, {box.maxX - 0.01, box.maxZ - 0.01}};
		for (double[] p : points) {
			for (int by = MathHelper.floor(fromY); by >= MathHelper.floor(toY); by--) {
				BlockPos pos = BlockPos.ofFloored(p[0], by, p[1]);
				if (!world.getBlockState(pos).getCollisionShape(world, pos).isEmpty()) {
					// Środek ma pierwszeństwo przy równej wysokości - tam celuje się najpewniej.
					if (best == null || pos.getY() > best.getY()) best = pos;
					break;
				}
			}
		}
		return best;
	}

	/**
	 * Yaw i pitch, pod którymi wzrok z oka trafia w podany punkt. Punkt prawie pionowo pod okiem:
	 * yaw zostaje prawdziwy, żeby kamera nie kręciła się na boki, tylko patrzyła w dół jak przy ręcznym MLG.
	 */
	static float[] rotationTo(Vec3d eye, Vec3d target, float realYaw) {
		double dx = target.x - eye.x, dy = target.y - eye.y, dz = target.z - eye.z;
		double flat = Math.sqrt(dx * dx + dz * dz);
		if (flat < 0.02) return new float[] {realYaw, dy < 0 ? 90f : -90f};
		float yaw = realYaw + MathHelper.wrapDegrees(
				(float) (MathHelper.atan2(dz, dx) * MathHelper.DEGREES_PER_RADIAN) - 90f - realYaw);
		float pitch = (float) -(MathHelper.atan2(dy, flat) * MathHelper.DEGREES_PER_RADIAN);
		return new float[] {yaw, MathHelper.clamp(pitch, -90f, 90f)};
	}

	private static double square(double d) {
		return d * d;
	}
}
