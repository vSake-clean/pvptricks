package pl.vsake.pvptricks.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import pl.vsake.pvptricks.CosmicSky;
import pl.vsake.pvptricks.NoRender;

/** No render: przechylenie kamery po obrażeniach; niebo Endu mimo mgły od smoka. */
@Mixin(GameRenderer.class)
public abstract class GameRendererMixin {
	@Inject(method = "bobHurt", at = @At("HEAD"), cancellable = true)
	private void pvptricks$hurtcam(CameraRenderState camera, PoseStack matrices, CallbackInfo ci) {
		if (NoRender.hurtcam()) ci.cancel();
	}

	@ModifyArg(method = "renderLevel", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/LevelRenderer;render(Lcom/mojang/blaze3d/resource/GraphicsResourceAllocator;ZLnet/minecraft/client/renderer/state/level/CameraRenderState;Lcom/mojang/renderpearl/api/buffers/GpuBufferSlice;Lorg/joml/Vector4f;ZZ)V"), index = 5)
	private boolean pvptricks$endSkyInFog(boolean renderSky) {
		return renderSky || CosmicSky.forcesEndSky();
	}
}
