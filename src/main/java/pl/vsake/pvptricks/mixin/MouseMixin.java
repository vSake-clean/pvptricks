package pl.vsake.pvptricks.mixin;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.Minecraft;
import net.minecraft.client.MouseHandler;
import net.minecraft.client.player.LocalPlayer;
import pl.vsake.pvptricks.AimAssist;
import pl.vsake.pvptricks.Freecam;
import pl.vsake.pvptricks.Freelook;
import pl.vsake.pvptricks.Zoom;

@Mixin(MouseHandler.class)
public abstract class MouseMixin {
	@Shadow @Final private Minecraft minecraft;
	@Shadow private double accumulatedDX;
	@Shadow private double accumulatedDY;

	@Unique private double pvptricks$movedX;
	@Unique private double pvptricks$movedY;

	/** Ruch myszy z tej klatki, zanim gra go zużyje i wyzeruje. */
	@Inject(method = "handleAccumulatedMovement", at = @At("HEAD"))
	private void pvptricks$mouseMoved(CallbackInfo ci) {
		Freelook.update(minecraft);
		pvptricks$movedX = accumulatedDX;
		pvptricks$movedY = accumulatedDY;
	}

	/** Raz na klatkę, zaraz po tym, jak gra obróciła kamerę ruchem myszy. */
	@Inject(method = "handleAccumulatedMovement", at = @At("TAIL"))
	private void pvptricks$aim(CallbackInfo ci) {
		// Freelook: nic nie obraca gracza, póki kamera krąży wokół niego.
		if (Freelook.active()) return;
		if (!Freecam.active()) AimAssist.frame(minecraft, pvptricks$movedX, pvptricks$movedY);
		pl.vsake.pvptricks.BridgeAssist.frame(minecraft);
	}

	/** Keystrokes: wciśnięcia przycisków myszy w grze, do CPS. */
	@Inject(method = "onButton", at = @At("HEAD"))
	private void pvptricks$click(long window, net.minecraft.client.input.MouseButtonInfo input, int action, CallbackInfo ci) {
		if (action == 1 && minecraft.gui.screen() == null) pl.vsake.pvptricks.Keystrokes.click(input.button());
	}

	/** Freecam i freelook: mysz obraca kamerę, a gracz zostaje tak, jak patrzył. */
	@WrapOperation(method = "turnPlayer", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/client/player/LocalPlayer;turn(DD)V"))
	private void pvptricks$freecamLook(LocalPlayer player, double dx, double dy, Operation<Void> original) {
		// Zoom: wolniejsza mysz przy przybliżeniu.
		double slow = Zoom.sensitivity();
		dx *= slow;
		dy *= slow;
		if (Freecam.active()) Freecam.look(dx, dy);
		else if (Freelook.active()) Freelook.look(dx, dy);
		else original.call(player, dx, dy);
	}

	/** Zoom: kółko w trakcie zooma zmienia przybliżenie zamiast slotu w hotbarze. */
	@Inject(method = "onScroll", at = @At("HEAD"), cancellable = true)
	private void pvptricks$zoomScroll(long handle, double xoffset, double yoffset, CallbackInfo ci) {
		if (minecraft.gui.screen() == null && minecraft.player != null && Zoom.scroll(yoffset)) ci.cancel();
	}
}
