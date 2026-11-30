package pl.vsake.pvptricks.mixin;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.Mouse;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.network.ClientPlayerEntity;
import pl.vsake.pvptricks.AimAssist;
import pl.vsake.pvptricks.Freecam;

@Mixin(Mouse.class)
public abstract class MouseMixin {
	@Shadow @Final private MinecraftClient client;
	@Shadow private double cursorDeltaX;
	@Shadow private double cursorDeltaY;

	@Unique private double pvptricks$movedX;
	@Unique private double pvptricks$movedY;

	/** Ruch myszy z tej klatki, zanim gra go zużyje i wyzeruje. */
	@Inject(method = "tick", at = @At("HEAD"))
	private void pvptricks$mouseMoved(CallbackInfo ci) {
		pvptricks$movedX = cursorDeltaX;
		pvptricks$movedY = cursorDeltaY;
	}

	/** Raz na klatkę, zaraz po tym, jak gra obróciła kamerę ruchem myszy. */
	@Inject(method = "tick", at = @At("TAIL"))
	private void pvptricks$aim(CallbackInfo ci) {
		if (!Freecam.active()) AimAssist.frame(client, pvptricks$movedX, pvptricks$movedY);
		pl.vsake.pvptricks.BridgeAssist.frame(client);
	}

	/** Keystrokes: wciśnięcia przycisków myszy w grze, do CPS. */
	@Inject(method = "onMouseButton", at = @At("HEAD"))
	private void pvptricks$click(long window, net.minecraft.client.input.MouseInput input, int action, CallbackInfo ci) {
		if (action == 1 && client.currentScreen == null) pl.vsake.pvptricks.Keystrokes.click(input.button());
	}

	/** Freecam: mysz obraca kamerę, a gracz zostaje tak, jak patrzył. */
	@WrapOperation(method = "updateMouse", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/client/network/ClientPlayerEntity;changeLookDirection(DD)V"))
	private void pvptricks$freecamLook(ClientPlayerEntity player, double dx, double dy, Operation<Void> original) {
		if (Freecam.active()) Freecam.look(dx, dy);
		else original.call(player, dx, dy);
	}
}
