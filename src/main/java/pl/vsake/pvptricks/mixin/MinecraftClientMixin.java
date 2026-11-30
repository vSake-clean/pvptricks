package pl.vsake.pvptricks.mixin;

import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import pl.vsake.pvptricks.AimAssist;
import pl.vsake.pvptricks.AutoHit;
import pl.vsake.pvptricks.Friends;
import pl.vsake.pvptricks.LungeSwap;
import pl.vsake.pvptricks.PlayerEsp;

@Mixin(Minecraft.class)
public abstract class MinecraftClientMixin {
	@Inject(method = "startAttack", at = @At("HEAD"), cancellable = true)
	private void pvptricks$onDoAttack(CallbackInfoReturnable<Boolean> cir) {
		Minecraft self = (Minecraft) (Object) this;
		AimAssist.onAttackPressed();
		if (Friends.blocksStab(self)) {
			cir.setReturnValue(false);
		} else if (AutoHit.shouldHoldClick(self)) {
			cir.setReturnValue(false);
		} else if (LungeSwap.tryLunge(self)) {
			cir.setReturnValue(true);
		} else if (pl.vsake.pvptricks.AntiMiss.blocks(self)) {
			cir.setReturnValue(false);
		}
	}

	/** ESP z obrysem: gra rysuje gracza tak, jakby miał efekt świecenia (widać go przez ściany). */
	@Inject(method = "shouldEntityAppearGlowing", at = @At("RETURN"), cancellable = true)
	private void pvptricks$espOutline(Entity entity, CallbackInfoReturnable<Boolean> cir) {
		if (!cir.getReturnValueZ() && (PlayerEsp.glows(entity) || pl.vsake.pvptricks.HitFx.glows(entity))) cir.setReturnValue(true);
	}
}
