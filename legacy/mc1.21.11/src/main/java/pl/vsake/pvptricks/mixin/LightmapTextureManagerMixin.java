package pl.vsake.pvptricks.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.world.dimension.DimensionType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import pl.vsake.pvptricks.Fullbright;

/** Fullbright: jasność otoczenia wymiaru, z której gra liczy mapę światła. */
@Mixin(LightmapTextureManager.class)
public abstract class LightmapTextureManagerMixin {
	@WrapOperation(method = "update", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/dimension/DimensionType;ambientLight()F"))
	private float pvptricks$fullbright(DimensionType dimension, Operation<Float> original) {
		return Fullbright.ambient(original.call(dimension));
	}
}
