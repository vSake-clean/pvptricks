package pl.vsake.pvptricks.mixin;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.boss.enderdragon.EndCrystal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.component.PiercingWeapon;
import net.minecraft.world.item.component.SwingAnimation;
import net.minecraft.world.phys.BlockHitResult;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import pl.vsake.pvptricks.AttackTricks;
import pl.vsake.pvptricks.AutoCrystal;
import pl.vsake.pvptricks.CartBow;
import pl.vsake.pvptricks.Friends;
import pl.vsake.pvptricks.LungeSwap;
import pl.vsake.pvptricks.UseHold;

@Mixin(MultiPlayerGameMode.class)
public abstract class ClientPlayerInteractionManagerMixin {
	@Shadow @Final private Minecraft minecraft;
	@Shadow @Final private ClientPacketListener connection;

	@Shadow protected abstract void ensureHasSentCarriedItem();

	@Inject(method = "attack", at = @At("HEAD"), cancellable = true)
	private void pvptricks$beforeAttack(Player player, Entity target, CallbackInfo ci) {
		// Przyjaciel: atak w ogóle nie wychodzi (bez pakietu, bez zużycia naładowania ciosu).
		if (Friends.blocksHit(target)) {
			Friends.blocked(minecraft, target);
			ci.cancel();
			return;
		}
		// Kryształ: techniki uzbrojone na jeden hit czekają na przeciwnika.
		if (target instanceof EndCrystal) return;
		AttackTricks.before(connection, player, target);
		pl.vsake.pvptricks.HitFx.onAttack(target);
		pl.vsake.pvptricks.ComboCounter.onAttack(target);
		pl.vsake.pvptricks.KillFx.onAttack(target);
		pl.vsake.pvptricks.TargetHud.onFight(target);
		pl.vsake.pvptricks.WebTrap.onAttack(target);
	}

	@Inject(method = "attack", at = @At("RETURN"))
	private void pvptricks$afterAttack(Player player, Entity target, CallbackInfo ci) {
		if (target instanceof EndCrystal) return;
		AttackTricks.after(connection, player, this::ensureHasSentCarriedItem,
				() -> ((MultiPlayerGameMode) (Object) this).attack(player, target));
	}

	@Inject(method = "piercingAttack", at = @At("HEAD"))
	private void pvptricks$beforeStab(SwingAnimation animation, PiercingWeapon piercing, CallbackInfo ci) {
		if (minecraft.player != null) LungeSwap.beforeStab(connection, minecraft.player);
	}

	@Inject(method = "piercingAttack", at = @At("RETURN"))
	private void pvptricks$afterStab(SwingAnimation animation, PiercingWeapon piercing, CallbackInfo ci) {
		if (minecraft.player != null) LungeSwap.afterStab(connection, minecraft.player);
	}

	@Inject(method = "useItemOn", at = @At("HEAD"))
	private void pvptricks$useOn(LocalPlayer player, InteractionHand hand, BlockHitResult hit, CallbackInfoReturnable<InteractionResult> cir) {
		AutoCrystal.onUseItemOn(player, hand, hit);
	}

	@Inject(method = "releaseUsingItem", at = @At("HEAD"), cancellable = true)
	private void pvptricks$beforeRelease(Player player, CallbackInfo ci) {
		if (UseHold.blocksRelease()) {
			ci.cancel();
			return;
		}
		CartBow.beforeRelease(player);
	}

	@Inject(method = "releaseUsingItem", at = @At("RETURN"))
	private void pvptricks$afterRelease(Player player, CallbackInfo ci) {
		CartBow.afterRelease(minecraft);
	}
}
