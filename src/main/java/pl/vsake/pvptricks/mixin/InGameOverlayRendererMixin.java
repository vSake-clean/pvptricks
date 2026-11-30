package pl.vsake.pvptricks.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.ScreenEffectRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.state.level.PlayerRenderState;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import pl.vsake.pvptricks.NoRender;

/** No render: ogień i nakładka wody na ekranie. */
@Mixin(ScreenEffectRenderer.class)
public abstract class InGameOverlayRendererMixin {
	@Inject(method = "submitFire", at = @At("HEAD"), cancellable = true)
	private static void pvptricks$fire(PoseStack matrices, SubmitNodeCollector collector, TextureAtlasSprite sprite, CallbackInfo ci) {
		if (NoRender.fire()) ci.cancel();
	}

	@Inject(method = "submitWater", at = @At("HEAD"), cancellable = true)
	private static void pvptricks$water(PlayerRenderState.WaterOverlay overlay, PoseStack matrices, SubmitNodeCollector collector, CallbackInfo ci) {
		if (NoRender.water()) ci.cancel();
	}
}
