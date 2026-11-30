package pl.vsake.pvptricks.mixin;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayNetworkHandler;
import net.minecraft.client.network.ClientPlayerInteractionManager;
import net.minecraft.component.type.PiercingWeaponComponent;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import pl.vsake.pvptricks.AttackTricks;
import pl.vsake.pvptricks.CartBow;
import pl.vsake.pvptricks.Friends;
import pl.vsake.pvptricks.LungeSwap;

@Mixin(ClientPlayerInteractionManager.class)
public abstract class ClientPlayerInteractionManagerMixin {
	@Shadow @Final private MinecraftClient client;
	@Shadow @Final private ClientPlayNetworkHandler networkHandler;

	@Shadow protected abstract void syncSelectedSlot();

	@Inject(method = "attackEntity", at = @At("HEAD"), cancellable = true)
	private void pvptricks$beforeAttack(PlayerEntity player, Entity target, CallbackInfo ci) {
		// Przyjaciel: atak w ogóle nie wychodzi (bez pakietu, bez zużycia naładowania ciosu).
		if (Friends.blocksHit(target)) {
			Friends.blocked(client, target);
			ci.cancel();
			return;
		}
		AttackTricks.before(networkHandler, player, target);
		pl.vsake.pvptricks.HitFx.onAttack(target);
		pl.vsake.pvptricks.ComboCounter.onAttack(target);
	}

	@Inject(method = "attackEntity", at = @At("RETURN"))
	private void pvptricks$afterAttack(PlayerEntity player, Entity target, CallbackInfo ci) {
		AttackTricks.after(networkHandler, player, this::syncSelectedSlot,
				() -> ((ClientPlayerInteractionManager) (Object) this).attackEntity(player, target));
	}

	@Inject(method = "attackWithPiercingWeapon", at = @At("HEAD"))
	private void pvptricks$beforeStab(PiercingWeaponComponent piercing, CallbackInfo ci) {
		if (client.player != null) LungeSwap.beforeStab(networkHandler, client.player);
	}

	@Inject(method = "attackWithPiercingWeapon", at = @At("RETURN"))
	private void pvptricks$afterStab(PiercingWeaponComponent piercing, CallbackInfo ci) {
		if (client.player != null) LungeSwap.afterStab(networkHandler, client.player);
	}

	@Inject(method = "stopUsingItem", at = @At("HEAD"))
	private void pvptricks$beforeRelease(PlayerEntity player, CallbackInfo ci) {
		CartBow.beforeRelease(player);
	}

	@Inject(method = "stopUsingItem", at = @At("RETURN"))
	private void pvptricks$afterRelease(PlayerEntity player, CallbackInfo ci) {
		CartBow.afterRelease(client);
	}
}
