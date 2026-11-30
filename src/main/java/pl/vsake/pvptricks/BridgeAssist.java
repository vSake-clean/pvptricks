package pl.vsake.pvptricks;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.phys.Vec3;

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
	public static void frame(Minecraft client) {
		long now = System.nanoTime();
		float dt = lastFrame == 0 ? 0f : Math.min(0.1f, (now - lastFrame) / 1e9f);
		lastFrame = now;
		Config cfg = PvpTricksMod.config;
		LocalPlayer p = client.player;
		ClientLevel world = client.level;
		if (!cfg.bridgeAssist || p == null || world == null || client.gui.screen() != null || Freecam.active()) return;
		if (!(p.getMainHandItem().getItem() instanceof BlockItem) || !client.options.keyDown.isDown()) return;
		if (p.getXRot() < 45f || p.getAbilities().flying) return;

		Direction travel = Direction.fromYRot(p.getYRot() + 180f);
		BlockPos below = BlockPos.containing(p.getX(), p.getY() - 0.5, p.getZ());
		if (world.getBlockState(below).getCollisionShape(world, below).isEmpty()) {
			// Wisisz już nad pustką (kucając): blok, z którego schodzisz, jest za plecami.
			below = below.relative(travel.getOpposite());
			if (world.getBlockState(below).getCollisionShape(world, below).isEmpty()) return;
		}
		if (!world.getBlockState(below.relative(travel)).canBeReplaced()) return;

		Vec3 eye = p.getEyePosition();
		Vec3 face = Vec3.atCenterOf(below).add(Vec3.atLowerCornerOf(travel.getUnitVec3i()).scale(0.5));
		double along = eye.subtract(face).dot(Vec3.atLowerCornerOf(travel.getUnitVec3i()));
		float pitch;
		if (along > 0.03) {
			pitch = (float) (Mth.atan2(eye.y - face.y, along) * Mth.RAD_TO_DEG);
			pitch = Mth.clamp(pitch, 60f, 89.5f);
		} else {
			pitch = 82f;
		}
		float yaw = travel.getOpposite().toYRot();
		float k = 1f - (float) Math.exp(-dt * cfg.bridgeAssistStrength / 6f);
		float dyaw = Mth.wrapDegrees(yaw - p.getYRot());
		float dpitch = pitch - p.getXRot();
		p.setYRot(p.getYRot() + dyaw * k);
		p.setXRot(p.getXRot() + dpitch * k);
	}
}
