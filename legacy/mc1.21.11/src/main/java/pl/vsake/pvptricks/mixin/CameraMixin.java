package pl.vsake.pvptricks.mixin;

import net.minecraft.client.render.Camera;
import net.minecraft.entity.Entity;
import net.minecraft.world.World;
import net.minecraft.util.math.Vec3d;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import pl.vsake.pvptricks.BedPearl;
import pl.vsake.pvptricks.BlockEsp;
import pl.vsake.pvptricks.HitFx;
import pl.vsake.pvptricks.Freecam;
import pl.vsake.pvptricks.ItemEsp;
import pl.vsake.pvptricks.StorageEsp;
import pl.vsake.pvptricks.JumpCheck;
import pl.vsake.pvptricks.PearlPath;
import pl.vsake.pvptricks.PlayerEsp;
import pl.vsake.pvptricks.Visuals;

@Mixin(Camera.class)
public abstract class CameraMixin {
	private static final String SET_ROTATION = "Lnet/minecraft/client/render/Camera;setRotation(FF)V";

	@Shadow
	protected abstract void setRotation(float yaw, float pitch);

	@Shadow
	protected abstract void setPos(Vec3d pos);

	@Inject(method = "update", at = @At("HEAD"))
	private void pvptricks$frame(World area, Entity focusedEntity, boolean thirdPerson, boolean inverseView, float tickProgress, CallbackInfo ci) {
		Visuals.frame(focusedEntity, tickProgress);
		PearlPath.frame(focusedEntity, tickProgress);
		JumpCheck.frame(focusedEntity);
		BedPearl.frame(focusedEntity);
		PlayerEsp.frame(focusedEntity, tickProgress);
		StorageEsp.frame(focusedEntity, tickProgress);
		ItemEsp.frame(focusedEntity, tickProgress);
		BlockEsp.frame(focusedEntity, tickProgress);
		HitFx.frame();
	}

	/** Freecam: po tym, jak gra ustawiła kamerę za graczem, przenosi ją tam, gdzie lata. */
	@Inject(method = "update", at = @At("TAIL"))
	private void pvptricks$freecam(World area, Entity focusedEntity, boolean thirdPerson, boolean inverseView, float tickProgress, CallbackInfo ci) {
		if (!Freecam.active()) return;
		setRotation(Freecam.yaw(), Freecam.pitch());
		setPos(Freecam.pos(tickProgress));
	}

	// Dwa pierwsze setRotation w update() ustawiają obrót z gracza (w wagoniku i poza nim).
	@ModifyArg(method = "update", index = 0, at = @At(value = "INVOKE", target = SET_ROTATION, ordinal = 0))
	private float pvptricks$yawInCart(float yaw) {
		return Visuals.cameraYaw(yaw);
	}

	@ModifyArg(method = "update", index = 1, at = @At(value = "INVOKE", target = SET_ROTATION, ordinal = 0))
	private float pvptricks$pitchInCart(float pitch) {
		return Visuals.cameraPitch(pitch);
	}

	@ModifyArg(method = "update", index = 0, at = @At(value = "INVOKE", target = SET_ROTATION, ordinal = 1))
	private float pvptricks$yaw(float yaw) {
		return Visuals.cameraYaw(yaw);
	}

	@ModifyArg(method = "update", index = 1, at = @At(value = "INVOKE", target = SET_ROTATION, ordinal = 1))
	private float pvptricks$pitch(float pitch) {
		return Visuals.cameraPitch(pitch);
	}
}
