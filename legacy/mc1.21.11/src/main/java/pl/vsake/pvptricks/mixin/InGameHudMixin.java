package pl.vsake.pvptricks.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.client.gui.hud.InGameHud;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import pl.vsake.pvptricks.Visuals;

@Mixin(InGameHud.class)
public abstract class InGameHudMixin {
	/** Efekty: gdy jest panel efektów, ikony gry mogą zniknąć. */
	@org.spongepowered.asm.mixin.injection.Inject(method = "renderStatusEffectOverlay", at = @At("HEAD"), cancellable = true)
	private void pvptricks$effects(net.minecraft.client.gui.DrawContext context, net.minecraft.client.render.RenderTickCounter tickCounter,
			org.spongepowered.asm.mixin.injection.callback.CallbackInfo ci) {
		pl.vsake.pvptricks.Config cfg = pl.vsake.pvptricks.PvpTricksMod.config;
		if (cfg.potionHud && cfg.potionHudHideVanilla) ci.cancel();
	}

	/** No render: dynia i proszkowy śnieg na ekranie. */
	@org.spongepowered.asm.mixin.injection.Inject(method = "renderOverlay", at = @At("HEAD"), cancellable = true)
	private void pvptricks$overlay(net.minecraft.client.gui.DrawContext context, net.minecraft.util.Identifier texture, float opacity,
			org.spongepowered.asm.mixin.injection.callback.CallbackInfo ci) {
		if (pl.vsake.pvptricks.NoRender.hidesOverlay(texture)) ci.cancel();
	}

	/** Własny celownik zamiast tego z gry. */
	@org.spongepowered.asm.mixin.injection.Inject(method = "renderCrosshair", at = @At("HEAD"), cancellable = true)
	private void pvptricks$crosshair(net.minecraft.client.gui.DrawContext context, net.minecraft.client.render.RenderTickCounter tickCounter,
			org.spongepowered.asm.mixin.injection.callback.CallbackInfo ci) {
		if (pl.vsake.pvptricks.Crosshair.render(context, net.minecraft.client.MinecraftClient.getInstance())) ci.cancel();
	}

	/** Ramka wybranego slotu na hotbarze. */
	@ModifyExpressionValue(method = "renderHotbar",
			at = @At(value = "INVOKE", target = "Lnet/minecraft/entity/player/PlayerInventory;getSelectedSlot()I"))
	private int pvptricks$shownSlot(int slot) {
		return Visuals.displayedSlot(slot);
	}
}
