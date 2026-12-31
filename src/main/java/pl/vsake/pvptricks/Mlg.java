package pl.vsake.pvptricks;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.attribute.EnvironmentAttributes;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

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

	public static void tick(Minecraft client) {
		LocalPlayer player = client.player;
		ClientLevel world = client.level;
		if (player == null || world == null || client.gameMode == null) return;
		if (placed != null) {
			pickUp(client, player, world);
			return;
		}
		if (!PvpTricksMod.config.mlg || client.gui.screen() != null) return;
		tryPlace(client, player, world);
	}

	private static void tryPlace(Minecraft client, LocalPlayer player, ClientLevel world) {
		Vec3 v = player.getDeltaMovement();
		if (player.onGround() || v.y >= -0.2 || player.isSpectator() || player.getAbilities().flying
				|| player.getAbilities().invulnerable || player.isPassenger() || player.isInWater()
				|| player.isInLava() || player.onClimbable() || player.hasEffect(MobEffects.SLOW_FALLING)
				|| player.hasEffect(MobEffects.LEVITATION)) {
			return;
		}
		int bucket = Tricks.findHotbar(player.getInventory(), stack -> stack.is(Items.WATER_BUCKET));
		if (bucket < 0) return;

		// Tor upadku tick po ticku, aż hitbox gracza na coś trafi.
		AABB box = player.getBoundingBox();
		double x = player.getX(), y = player.getY(), z = player.getZ();
		double vx = v.x, vy = v.y, vz = v.z;
		double gravity = player.getGravity();
		BlockPos ground = null;
		int ticks = 0;
		for (int i = 1; i <= 40 && ground == null; i++) {
			// stretch, a nie offset: przy ~4 kratkach na tick hitbox przeskoczyłby cienką platformę.
			AABB next = box.move(x - player.getX(), y - player.getY(), z - player.getZ()).expandTowards(vx, vy, vz);
			if (!world.noCollision(player, next)) {
				ground = groundUnder(world, box.move(x - player.getX(), y - player.getY(), z - player.getZ()), vy);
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
		double safe = player.getAttributeValue(Attributes.SAFE_FALL_DISTANCE);
		if (fall <= safe + 0.5 || player.getAttributeValue(Attributes.FALL_DAMAGE_MULTIPLIER) <= 0.0) return;

		BlockPos water = ground.above();
		BlockState groundState = world.getBlockState(ground);
		if (!groundState.getFluidState().isEmpty() || !world.getFluidState(water).isEmpty()) return;
		if (groundState.is(net.minecraft.world.level.block.Blocks.SLIME_BLOCK) || groundState.is(net.minecraft.world.level.block.Blocks.HAY_BLOCK)
				|| groundState.is(net.minecraft.world.level.block.Blocks.POWDER_SNOW)) {
			return;
		}
		if (!world.getBlockState(water).canBeReplaced()) return;
		if (evaporates(world, water)) return;

		// Celujemy w górną ścianę bloku, w punkt najbliższy graczowi.
		Vec3 eye = player.getEyePosition();
		Vec3 aim = new Vec3(
				Mth.clamp(eye.x, ground.getX() + 0.05, ground.getX() + 0.95),
				ground.getY() + 1.0,
				Mth.clamp(eye.z, ground.getZ() + 0.05, ground.getZ() + 0.95));
		if (eye.distanceToSqr(aim) > square(player.blockInteractionRange() - 0.05)) return;

		float realPitch = player.getXRot(), realYaw = player.getYRot();
		float[] rot = rotationTo(eye, aim, realYaw);
		boolean show = PvpTricksMod.config.mlgShow;
		if (!Tricks.use(client, bucket, rot[0], rot[1], show)) return;
		if (show) Visuals.flick(Mth.wrapDegrees(rot[0] - realYaw), rot[1] - realPitch, 3);
		placed = water;
		age = 0;
		landedFor = 0;
		seen = false;
	}

	/** Nether: woda od razu znika. */
	static boolean evaporates(ClientLevel world, BlockPos pos) {
		return world.environmentAttributes().getValue(EnvironmentAttributes.WATER_EVAPORATES, pos);
	}

	private static void pickUp(Minecraft client, LocalPlayer player, ClientLevel world) {
		boolean source = world.getFluidState(placed).is(FluidTags.WATER) && world.getFluidState(placed).isSource();
		if (source) seen = true;
		if (++age > GIVE_UP || (seen && !source)) {
			placed = null;
			return;
		}
		if (!source) return;
		boolean landed = player.onGround() || player.isInWater();
		landedFor = landed ? landedFor + 1 : 0;
		if (landedFor < PICKUP_DELAY || client.gui.screen() != null) return;

		int bucket = Tricks.findHotbar(player.getInventory(), stack -> stack.is(Items.BUCKET));
		if (bucket < 0) {
			placed = null;
			return;
		}
		Vec3 eye = player.getEyePosition();
		Vec3 aim = Vec3.atCenterOf(placed);
		if (eye.distanceToSqr(aim) > square(player.blockInteractionRange() - 0.3)) return;
		float realPitch = player.getXRot(), realYaw = player.getYRot();
		float[] rot = rotationTo(eye, aim, realYaw);
		boolean show = PvpTricksMod.config.mlgShow;
		if (Tricks.use(client, bucket, rot[0], rot[1], show)) {
			if (show) Visuals.flick(Mth.wrapDegrees(rot[0] - realYaw), rot[1] - realPitch, 2);
			placed = null;
		}
	}

	/** Najwyższy pełny blok pod hitboxem (środek i rogi), na którym gracz wyląduje. */
	private static BlockPos groundUnder(ClientLevel world, AABB box, double vy) {
		double fromY = box.minY - 0.01;
		double toY = box.minY + vy - 1.0;
		BlockPos best = null;
		double[][] points = {
				{(box.minX + box.maxX) / 2, (box.minZ + box.maxZ) / 2},
				{box.minX + 0.01, box.minZ + 0.01}, {box.maxX - 0.01, box.minZ + 0.01},
				{box.minX + 0.01, box.maxZ - 0.01}, {box.maxX - 0.01, box.maxZ - 0.01}};
		for (double[] p : points) {
			for (int by = Mth.floor(fromY); by >= Mth.floor(toY); by--) {
				BlockPos pos = BlockPos.containing(p[0], by, p[1]);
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
	static float[] rotationTo(Vec3 eye, Vec3 target, float realYaw) {
		double dx = target.x - eye.x, dy = target.y - eye.y, dz = target.z - eye.z;
		double flat = Math.sqrt(dx * dx + dz * dz);
		if (flat < 0.02) return new float[] {realYaw, dy < 0 ? 90f : -90f};
		float yaw = realYaw + Mth.wrapDegrees(
				(float) (Mth.atan2(dz, dx) * Mth.RAD_TO_DEG) - 90f - realYaw);
		float pitch = (float) -(Mth.atan2(dy, flat) * Mth.RAD_TO_DEG);
		return new float[] {yaw, Mth.clamp(pitch, -90f, 90f)};
	}

	private static double square(double d) {
		return d * d;
	}
}
