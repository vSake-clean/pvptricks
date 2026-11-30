package pl.vsake.pvptricks.mixin;

import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.damage.DamageSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import pl.vsake.pvptricks.AutoHit;

@Mixin(LivingEntity.class)
public abstract class LivingEntityMixin {
	@Inject(method = "onDamaged", at = @At("HEAD"))
	private void pvptricks$onDamaged(DamageSource source, CallbackInfo ci) {
		LivingEntity self = (LivingEntity) (Object) this;
		if (self.getEntityWorld().isClient()) {
			AutoHit.onDamaged(self, source);
		}
	}
}
