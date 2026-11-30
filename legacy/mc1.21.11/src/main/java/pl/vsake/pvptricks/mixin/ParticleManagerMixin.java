package pl.vsake.pvptricks.mixin;

import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleManager;
import net.minecraft.particle.ParticleEffect;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import pl.vsake.pvptricks.NoRender;

/** No render: cząsteczki wybuchów. */
@Mixin(ParticleManager.class)
public abstract class ParticleManagerMixin {
	@Inject(method = "addParticle(Lnet/minecraft/particle/ParticleEffect;DDDDDD)Lnet/minecraft/client/particle/Particle;",
			at = @At("HEAD"), cancellable = true)
	private void pvptricks$explosions(ParticleEffect effect, double x, double y, double z, double vx, double vy, double vz,
			CallbackInfoReturnable<Particle> cir) {
		if (NoRender.hidesParticle(effect)) cir.setReturnValue(null);
	}
}
