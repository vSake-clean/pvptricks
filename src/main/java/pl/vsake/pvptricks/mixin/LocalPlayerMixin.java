package pl.vsake.pvptricks.mixin;

import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import pl.vsake.pvptricks.NoRender;

/** No render: animacja totemu na środku ekranu (26.x: start w LocalPlayer, nie w GameRenderer). */
@Mixin(LocalPlayer.class)
public abstract class LocalPlayerMixin {
	@Inject(method = "displayItemActivation", at = @At("HEAD"), cancellable = true)
	private void pvptricks$totem(ItemStack stack, CallbackInfo ci) {
		if (NoRender.totem()) ci.cancel();
	}
}
