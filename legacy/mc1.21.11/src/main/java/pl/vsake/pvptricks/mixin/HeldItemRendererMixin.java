package pl.vsake.pvptricks.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.item.HeldItemRenderer;
import net.minecraft.item.ItemStack;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import pl.vsake.pvptricks.Visuals;

@Mixin(HeldItemRenderer.class)
public abstract class HeldItemRendererMixin {
	@Shadow @Final private MinecraftClient client;

	/** Przedmiot w ręce w widoku z pierwszej osoby. */
	@ModifyExpressionValue(method = "updateHeldItems",
			at = @At(value = "INVOKE", target = "Lnet/minecraft/client/network/ClientPlayerEntity;getMainHandStack()Lnet/minecraft/item/ItemStack;"))
	private ItemStack pvptricks$shownStack(ItemStack stack) {
		return client.player == null ? stack : Visuals.displayedStack(client.player, stack);
	}
}
