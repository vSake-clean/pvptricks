package pl.vsake.pvptricks.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.client.gui.Hud;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import pl.vsake.pvptricks.Visuals;

@Mixin(Hud.class)
public abstract class InGameHudMixin {
	/** Efekty: gdy jest panel efektów, ikony gry mogą zniknąć. */
	@org.spongepowered.asm.mixin.injection.Inject(method = "extractEffects", at = @At("HEAD"), cancellable = true)
	private void pvptricks$effects(net.minecraft.client.gui.GuiGraphicsExtractor context, net.minecraft.client.DeltaTracker tickCounter,
			org.spongepowered.asm.mixin.injection.callback.CallbackInfo ci) {
		pl.vsake.pvptricks.Config cfg = pl.vsake.pvptricks.PvpTricksMod.config;
		if (cfg.potionHud && cfg.potionHudHideVanilla) ci.cancel();
	}

	/** No render: dynia i proszkowy śnieg na ekranie. */
	@org.spongepowered.asm.mixin.injection.Inject(method = "extractTextureOverlay", at = @At("HEAD"), cancellable = true)
	private void pvptricks$overlay(net.minecraft.client.gui.GuiGraphicsExtractor context, net.minecraft.resources.Identifier texture, float opacity,
			org.spongepowered.asm.mixin.injection.callback.CallbackInfo ci) {
		if (pl.vsake.pvptricks.NoRender.hidesOverlay(texture)) ci.cancel();
	}

	/** Własny celownik zamiast tego z gry. */
	@org.spongepowered.asm.mixin.injection.Inject(method = "extractCrosshair", at = @At("HEAD"), cancellable = true)
	private void pvptricks$crosshair(net.minecraft.client.gui.GuiGraphicsExtractor context, net.minecraft.client.DeltaTracker tickCounter,
			org.spongepowered.asm.mixin.injection.callback.CallbackInfo ci) {
		if (pl.vsake.pvptricks.Crosshair.render(context, net.minecraft.client.Minecraft.getInstance())) ci.cancel();
	}

	/** Ramka wybranego slotu na hotbarze. */
	@ModifyExpressionValue(method = "extractItemHotbar",
			at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/player/Inventory;getSelectedSlot()I"))
	private int pvptricks$shownSlot(int slot) {
		return Visuals.displayedSlot(slot);
	}
}
