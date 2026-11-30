package pl.vsake.pvptricks.mixin;

import com.mojang.blaze3d.buffers.GpuBufferSlice;
import net.minecraft.client.render.SkyRendering;
import net.minecraft.client.render.WorldRenderer;
import net.minecraft.client.render.state.SkyRenderState;
import net.minecraft.world.dimension.DimensionType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import pl.vsake.pvptricks.CosmicSky;

/**
 * Warstwa kosmosu na końcu przebiegu nieba (w Endzie czarna dziura). Nie w SkyRendering.renderCelestialBodies,
 * bo mody od skyboxów (np. Skyboxify) pomijają to wywołanie i rysują własne słońce, księżyc i gwiazdy.
 * RETURN, nie TAIL: gałąź Endu ma własny return, a TAIL łapie tylko ostatni (Overworldu).
 */
@Mixin(WorldRenderer.class)
public abstract class WorldRendererMixin {
	@Inject(method = "method_62215", at = @At("RETURN"))
	private static void pvptricks$cosmicSky(GpuBufferSlice fog, SkyRenderState state, SkyRendering sky, CallbackInfo ci) {
		if (state.skybox == DimensionType.Skybox.OVERWORLD) CosmicSky.render(state);
		else if (state.skybox == DimensionType.Skybox.END) CosmicSky.renderEnd(state);
	}
}
