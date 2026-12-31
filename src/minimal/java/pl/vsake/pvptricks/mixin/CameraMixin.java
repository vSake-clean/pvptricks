package pl.vsake.pvptricks.mixin;

import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import pl.vsake.pvptricks.BedPearl;
import pl.vsake.pvptricks.BlockEsp;
import pl.vsake.pvptricks.HitFx;
import pl.vsake.pvptricks.Freecam;
import pl.vsake.pvptricks.ItemEsp;
import pl.vsake.pvptricks.StorageEsp;
import pl.vsake.pvptricks.JumpCheck;
import pl.vsake.pvptricks.PearlPath;
import pl.vsake.pvptricks.PlayerEsp;
import pl.vsake.pvptricks.ViewCull;
import pl.vsake.pvptricks.Visuals;
import pl.vsake.pvptricks.Zoom;

@Mixin(Camera.class)
public abstract class CameraMixin {
	@Shadow
	private Entity entity;

	@Shadow
	public abstract float getCameraEntityPartialTicks(DeltaTracker deltaTracker);

	@Shadow
	protected abstract void setRotation(float yaw, float pitch);

	@Shadow
	protected abstract void setPosition(Vec3 pos);

	// 26.x: Camera.update ustawia kamerę za graczem w alignWithEntity (z ułamkiem klatki), potem liczy frustum.
	@Inject(method = "alignWithEntity", at = @At("HEAD"))
	private void pvptricks$frame(float tickProgress, CallbackInfo ci) {
		Visuals.frame(entity, tickProgress);
	}

	/** Koniec Camera.update: stożek widzenia tej klatki jest gotowy, więc to, co poza ekranem, można pominąć. */
	@Inject(method = "update", at = @At("TAIL"))
	private void pvptricks$draw(DeltaTracker deltaTracker, CallbackInfo ci) {
		Entity focusedEntity = entity;
		float tickProgress = getCameraEntityPartialTicks(deltaTracker);
		ViewCull.update((Camera) (Object) this);
		PearlPath.frame(focusedEntity, tickProgress);
		JumpCheck.frame(focusedEntity);
		BedPearl.frame(focusedEntity);
		PlayerEsp.frame(focusedEntity, tickProgress);
		StorageEsp.frame(focusedEntity, tickProgress);
		ItemEsp.frame(focusedEntity, tickProgress);
		BlockEsp.frame(focusedEntity, tickProgress);
		HitFx.frame();
		pl.vsake.pvptricks.KillFx.frame();
		pl.vsake.pvptricks.BowAim.frame(focusedEntity, tickProgress);
	}

	/** Freecam: po tym, jak gra ustawiła kamerę za graczem, przenosi ją tam, gdzie lata. */
	@Inject(method = "alignWithEntity", at = @At("TAIL"))
	private void pvptricks$freecam(float tickProgress, CallbackInfo ci) {
		if (!Freecam.active()) return;
		setRotation(Freecam.yaw(), Freecam.pitch());
		setPosition(Freecam.pos(tickProgress));
	}

	// Dwa pierwsze setRotation w alignWithEntity() ustawiają obrót z gracza (w wagoniku i poza nim).
	@ModifyArg(method = "alignWithEntity", index = 0, at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Camera;setRotation(FF)V", ordinal = 0))
	private float pvptricks$yawInCart(float yaw) {
		return Visuals.cameraYaw(yaw);
	}

	@ModifyArg(method = "alignWithEntity", index = 1, at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Camera;setRotation(FF)V", ordinal = 0))
	private float pvptricks$pitchInCart(float pitch) {
		return Visuals.cameraPitch(pitch);
	}

	@ModifyArg(method = "alignWithEntity", index = 0, at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Camera;setRotation(FF)V", ordinal = 1))
	private float pvptricks$yaw(float yaw) {
		return Visuals.cameraYaw(yaw);
	}

	@ModifyArg(method = "alignWithEntity", index = 1, at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Camera;setRotation(FF)V", ordinal = 1))
	private float pvptricks$pitch(float pitch) {
		return Visuals.cameraPitch(pitch);
	}

	/** Zoom: FOV świata dzielony przez przybliżenie (ręka ma osobny FOV i zostaje bez zmian). */
	@Inject(method = "calculateFov", at = @At("RETURN"), cancellable = true)
	private void pvptricks$zoom(float partialTicks, CallbackInfoReturnable<Float> cir) {
		cir.setReturnValue(Zoom.fov(cir.getReturnValueF()));
	}
}
