package pl.vsake.pvptricks;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayNetworkHandler;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.PiercingWeaponComponent;
import net.minecraft.enchantment.Enchantments;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.network.packet.c2s.play.PlayerMoveC2SPacket;
import net.minecraft.util.Hand;
import pl.vsake.pvptricks.mixin.InteractionManagerAccessor;

/**
 * Lunge swap: pchnięcie włócznią wysłane w jednym ticku ze zmianą slotu tam i z powrotem.
 * Serwer liczy minimalne naładowanie pchnięcia z szybkości ataku przedmiotu trzymanego
 * przed swapem (atrybuty przelicza dopiero w ticku), więc "timer" włóczni nie obowiązuje.
 */
public final class LungeSwap {
	private static boolean spoofedYaw;

	private LungeSwap() {
	}

	/** Czy kliknięcie z nie-włócznią w ręce ma zostać zamienione na pchnięcie włócznią z hotbara. */
	public static boolean active() {
		return PvpTricksMod.config.lungeAlways || PvpTricksMod.lungeArmed || displacementActive();
	}

	public static boolean displacementActive() {
		return PvpTricksMod.config.ldirAlways || PvpTricksMod.ldirArmed;
	}

	/**
	 * Lunge displacement: serwer liczy kierunek lunge (i samego pchnięcia) ze swojego obrotu gracza,
	 * więc tuż przed pakietem pchnięcia dostaje inny yaw, a zaraz po nim prawdziwy.
	 */
	public static void beforeStab(ClientPlayNetworkHandler net, PlayerEntity player) {
		if (!displacementActive()) return;
		PvpTricksMod.ldirArmed = false;
		float offset = PvpTricksMod.config.lungeYawOffset();
		if (offset == 0f) return;
		net.sendPacket(new PlayerMoveC2SPacket.LookAndOnGround(
				player.getYaw() + offset, player.getPitch(), player.isOnGround(), player.horizontalCollision));
		spoofedYaw = true;
		Config cfg = PvpTricksMod.config;
		if (cfg.ldirShow) Visuals.flick(offset);
	}

	public static void afterStab(ClientPlayNetworkHandler net, PlayerEntity player) {
		if (!spoofedYaw) return;
		spoofedYaw = false;
		net.sendPacket(new PlayerMoveC2SPacket.LookAndOnGround(
				player.getYaw(), player.getPitch(), player.isOnGround(), player.horizontalCollision));
	}

	/** Slot hotbara z włócznią; preferuje taką z enchantem Lunge. -1 gdy brak. */
	public static int findSpear(PlayerInventory inv) {
		int any = -1;
		for (int i = 0; i < PlayerInventory.getHotbarSize(); i++) {
			ItemStack stack = inv.getStack(i);
			if (!stack.contains(DataComponentTypes.PIERCING_WEAPON)) continue;
			if (Util.hasEnchantment(stack, Enchantments.LUNGE)) return i;
			if (any < 0) any = i;
		}
		return any;
	}

	/** @return true, jeśli kliknięcie zostało zamienione na pchnięcie włócznią. */
	public static boolean tryLunge(MinecraftClient client) {
		if (!active()) return false;
		ClientPlayerEntity player = client.player;
		if (player == null || client.interactionManager == null) return false;
		if (client.attackCooldown > 0 || player.isRiding() || player.isSpectator()) return false;

		PlayerInventory inv = player.getInventory();
		if (player.getMainHandStack().contains(DataComponentTypes.PIERCING_WEAPON)) return false; // zwykłe pchnięcie
		int spearSlot = findSpear(inv);
		if (spearSlot < 0) return false;
		ItemStack spear = inv.getStack(spearSlot);
		PiercingWeaponComponent piercing = spear.get(DataComponentTypes.PIERCING_WEAPON);
		if (piercing == null) return false;
		// Naładowanie liczone z atrybutów aktualnie trzymanego przedmiotu - tak samo policzy je serwer.
		if (player.isBelowMinimumAttackCharge(spear, 0)) return false;

		int previous = inv.getSelectedSlot();
		Config cfg = PvpTricksMod.config;
		boolean lunge = cfg.lungeAlways || PvpTricksMod.lungeArmed;
		if (lunge ? cfg.lungeShow : cfg.ldirShow) Visuals.showSlot(spearSlot);
		inv.setSelectedSlot(spearSlot);
		client.interactionManager.attackWithPiercingWeapon(piercing); // zmiana slotu + pakiet STAB
		player.swingHand(Hand.MAIN_HAND);
		inv.setSelectedSlot(previous);
		((InteractionManagerAccessor) client.interactionManager).pvptricks$syncSelectedSlot();

		PvpTricksMod.lungeArmed = false;
		return true;
	}
}
