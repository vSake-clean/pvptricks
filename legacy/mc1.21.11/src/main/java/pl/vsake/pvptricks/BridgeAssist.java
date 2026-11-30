package pl.vsake.pvptricks;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.item.BlockItem;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

/**
 * Bridge assist: przy mostkowaniu tyłem (blok w ręce, wciśnięte S, patrzysz w dół) celownik płynnie
 * dochodzi do bocznej ściany bloku, na którym stoisz, od strony pustki. Wtedy PPM stawia blok
 * dokładnie tam, gdzie trzeba. Kierunek wyrównuje do najbliższej osi. Klikasz sam.
 */
public final class BridgeAssist {
	private static long lastFrame;

	private BridgeAssist() {
	}

	/** Raz na klatkę, po ruchu myszy. */
	public static void frame(MinecraftClient client) {
		long now = System.nanoTime();
		float dt = lastFrame == 0 ? 0f : Math.min(0.1f, (now - lastFrame) / 1e9f);
		lastFrame = now;
		Config cfg = PvpTricksMod.config;
		ClientPlayerEntity p = client.player;
		ClientWorld world = client.world;
		if (!cfg.bridgeAssist || p == null || world == null || client.currentScreen != null || Freecam.active()) return;
		if (!(p.getMainHandStack().getItem() instanceof BlockItem) || !client.options.backKey.isPressed()) return;
		if (p.getPitch() < 45f || p.getAbilities().flying) return;

		Direction travel = Direction.fromHorizontalDegrees(p.getYaw() + 180f);
		BlockPos below = BlockPos.ofFloored(p.getX(), p.getY() - 0.5, p.getZ());
		if (world.getBlockState(below).getCollisionShape(world, below).isEmpty()) {
			// Wisisz już nad pustką (kucając): blok, z którego schodzisz, jest za plecami.
			below = below.offset(travel.getOpposite());
			if (world.getBlockState(below).getCollisionShape(world, below).isEmpty()) return;
		}
		if (!world.getBlockState(below.offset(travel)).isReplaceable()) return;

		Vec3d eye = p.getEyePos();
		Vec3d face = Vec3d.ofCenter(below).add(Vec3d.of(travel.getVector()).multiply(0.5));
		double along = eye.subtract(face).dotProduct(Vec3d.of(travel.getVector()));
		float pitch;
		if (along > 0.03) {
			pitch = (float) (MathHelper.atan2(eye.y - face.y, along) * MathHelper.DEGREES_PER_RADIAN);
			pitch = MathHelper.clamp(pitch, 60f, 89.5f);
		} else {
			pitch = 82f;
		}
		float yaw = travel.getOpposite().getPositiveHorizontalDegrees();
		float k = 1f - (float) Math.exp(-dt * cfg.bridgeAssistStrength / 6f);
		float dyaw = MathHelper.wrapDegrees(yaw - p.getYaw());
		float dpitch = pitch - p.getPitch();
		p.setYaw(p.getYaw() + dyaw * k);
		p.setPitch(p.getPitch() + dpitch * k);
	}
}
