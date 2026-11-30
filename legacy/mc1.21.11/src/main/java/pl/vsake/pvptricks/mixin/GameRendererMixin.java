package pl.vsake.pvptricks.mixin;

import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import pl.vsake.pvptricks.CosmicSky;
import pl.vsake.pvptricks.NoRender;

/** No render: przechylenie kamery po obrażeniach i animacja totemu; niebo Endu mimo mgły od smoka. */
@Mixin(GameRenderer.class)
public abstract class GameRendererMixin {
	@Inject(method = "tiltViewWhenHurt", at = @At("HEAD"), cancellable = true)
	private void pvptricks$hurtcam(MatrixStack matrices, float tickProgress, CallbackInfo ci) {
		if (NoRender.hurtcam()) ci.cancel();
	}

	@Inject(method = "showFloatingItem", at = @At("HEAD"), cancellable = true)
	private void pvptricks$totem(ItemStack stack, CallbackInfo ci) {
		if (NoRender.totem()) ci.cancel();
	}

	@ModifyArg(method = "renderWorld", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/render/WorldRenderer;render(Lnet/minecraft/client/util/memory/ObjectAllocator;Lnet/minecraft/client/render/RenderTickCounter;ZLnet/minecraft/client/render/Camera;Lorg/joml/Matrix4f;Lorg/joml/Matrix4f;Lorg/joml/Matrix4f;Lcom/mojang/blaze3d/buffers/GpuBufferSlice;Lorg/joml/Vector4f;Z)V"), index = 9)
	private boolean pvptricks$endSkyInFog(boolean renderSky) {
		return renderSky || CosmicSky.forcesEndSky();
	}
}
