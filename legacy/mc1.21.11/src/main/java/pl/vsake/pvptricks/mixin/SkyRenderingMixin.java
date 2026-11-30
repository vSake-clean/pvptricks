package pl.vsake.pvptricks.mixin;

import net.minecraft.client.render.SkyRendering;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.world.MoonPhase;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import pl.vsake.pvptricks.CosmicSky;

/**
 * Kosmiczne niebo: kolor nieba nocą, opcjonalnie bez gwiazd i płaskiego księżyca gry (rysuje je shader,
 * WorldRendererMixin).
 */
@Mixin(SkyRendering.class)
public abstract class SkyRenderingMixin {
	@ModifyVariable(method = "renderTopSky", at = @At("HEAD"), argsOnly = true)
	private int pvptricks$skyColor(int color) {
		return CosmicSky.skyColor(color);
	}

	@Inject(method = "renderStars", at = @At("HEAD"), cancellable = true)
	private void pvptricks$stars(float brightness, MatrixStack matrices, CallbackInfo ci) {
		if (CosmicSky.hidesVanillaStars()) ci.cancel();
	}

	@Inject(method = "renderMoon", at = @At("HEAD"), cancellable = true)
	private void pvptricks$moon(MoonPhase phase, float alpha, MatrixStack matrices, CallbackInfo ci) {
		if (CosmicSky.hidesVanillaMoon()) ci.cancel();
	}
}
