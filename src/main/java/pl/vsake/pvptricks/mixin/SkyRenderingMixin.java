package pl.vsake.pvptricks.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.commands.RenderPass;
import net.minecraft.client.renderer.SkyRenderer;
import net.minecraft.client.renderer.state.level.SkyRenderState;
import net.minecraft.world.level.MoonPhase;
import net.minecraft.world.level.dimension.DimensionType;
import org.joml.Vector3fc;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import pl.vsake.pvptricks.CosmicSky;

/**
 * Kosmiczne niebo: kolor nieba nocą, opcjonalnie bez gwiazd i płaskiego księżyca gry (rysuje je shader),
 * a na końcu przebiegu nieba warstwa kosmosu (w Endzie czarna dziura).
 */
@Mixin(SkyRenderer.class)
public abstract class SkyRenderingMixin {
	@ModifyVariable(method = "renderSkyDisc", at = @At("HEAD"), argsOnly = true)
	private Vector3fc pvptricks$skyColor(Vector3fc color) {
		return CosmicSky.skyColor(color);
	}

	@Inject(method = "renderStars", at = @At("HEAD"), cancellable = true)
	private void pvptricks$stars(RenderPass pass, float brightness, PoseStack matrices, CallbackInfo ci) {
		if (CosmicSky.hidesVanillaStars()) ci.cancel();
	}

	@Inject(method = "renderMoon", at = @At("HEAD"), cancellable = true)
	private void pvptricks$moon(RenderPass pass, MoonPhase phase, float alpha, PoseStack matrices, CallbackInfo ci) {
		if (CosmicSky.hidesVanillaMoon()) ci.cancel();
	}

	/** RETURN, nie TAIL: gałąź Endu ma własny return. Przebieg nieba gry jest już wtedy zamknięty. */
	@Inject(method = "render", at = @At("RETURN"))
	private void pvptricks$cosmicSky(GpuBufferSlice fog, SkyRenderState state, CallbackInfo ci) {
		if (state.skybox == DimensionType.Skybox.OVERWORLD) CosmicSky.render(state);
		else if (state.skybox == DimensionType.Skybox.END) CosmicSky.renderEnd(state);
	}
}
