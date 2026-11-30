package pl.vsake.pvptricks.mixin;

import net.minecraft.client.input.Input;
import net.minecraft.client.input.KeyboardInput;
import net.minecraft.util.PlayerInput;
import net.minecraft.util.math.Vec2f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import pl.vsake.pvptricks.Freecam;

/** Freecam: klawisze ruchu sterują kamerą, gracz dostaje puste wejście i stoi w miejscu. */
@Mixin(KeyboardInput.class)
public abstract class KeyboardInputMixin extends Input {
	@Inject(method = "tick", at = @At("TAIL"))
	private void pvptricks$freecam(CallbackInfo ci) {
		if (!Freecam.active()) return;
		this.playerInput = PlayerInput.DEFAULT;
		this.movementVector = Vec2f.ZERO;
	}
}
