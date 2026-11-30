package pl.vsake.pvptricks.mixin;

import net.minecraft.client.renderer.LightmapRenderStateExtractor;
import net.minecraft.client.renderer.state.LightmapRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import pl.vsake.pvptricks.Fullbright;

/** Fullbright: mapa światła liczona jak przy widzeniu w ciemności, z siłą z ustawień. */
@Mixin(LightmapRenderStateExtractor.class)
public abstract class LightmapTextureManagerMixin {
	@Inject(method = "extract", at = @At("TAIL"))
	private void pvptricks$fullbright(LightmapRenderState state, float partialTicks, CallbackInfo ci) {
		if (state.needsUpdate) state.nightVisionEffectIntensity = Fullbright.nightVision(state.nightVisionEffectIntensity);
	}
}
