package pl.vsake.pvptricks.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.client.player.FirstPersonHandsAndItems;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import pl.vsake.pvptricks.Visuals;

@Mixin(FirstPersonHandsAndItems.class)
public abstract class HeldItemRendererMixin {
	/** Przedmiot w ręce w widoku z pierwszej osoby. */
	@ModifyExpressionValue(method = "tick",
			at = @At(value = "INVOKE", target = "Lnet/minecraft/client/player/LocalPlayer;getMainHandItem()Lnet/minecraft/world/item/ItemStack;"))
	private ItemStack pvptricks$shownStack(ItemStack stack) {
		LocalPlayer player = Minecraft.getInstance().player;
		return player == null ? stack : Visuals.displayedStack(player, stack);
	}
}
