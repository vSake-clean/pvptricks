package pl.vsake.pvptricks;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.PiercingWeapon;
import net.minecraft.world.item.enchantment.Enchantments;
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
	public static void beforeStab(ClientPacketListener net, Player player) {
		if (!displacementActive()) return;
		PvpTricksMod.ldirArmed = false;
		float offset = PvpTricksMod.config.lungeYawOffset();
		if (offset == 0f) return;
		net.send(new ServerboundMovePlayerPacket.Rot(
				player.getYRot() + offset, player.getXRot(), player.onGround(), player.horizontalCollision));
		spoofedYaw = true;
		Config cfg = PvpTricksMod.config;
		if (cfg.ldirShow) Visuals.flick(offset);
	}

	public static void afterStab(ClientPacketListener net, Player player) {
		if (!spoofedYaw) return;
		spoofedYaw = false;
		net.send(new ServerboundMovePlayerPacket.Rot(
				player.getYRot(), player.getXRot(), player.onGround(), player.horizontalCollision));
	}

	/** Slot hotbara z włócznią; preferuje taką z enchantem Lunge. -1 gdy brak. */
	public static int findSpear(Inventory inv) {
		int any = -1;
		for (int i = 0; i < Inventory.getSelectionSize(); i++) {
			ItemStack stack = inv.getItem(i);
			if (!stack.has(DataComponents.PIERCING_WEAPON)) continue;
			if (Util.hasEnchantment(stack, Enchantments.LUNGE)) return i;
			if (any < 0) any = i;
		}
		return any;
	}

	/** @return true, jeśli kliknięcie zostało zamienione na pchnięcie włócznią. */
	public static boolean tryLunge(Minecraft client) {
		if (!active()) return false;
		LocalPlayer player = client.player;
		if (player == null || client.gameMode == null) return false;
		if (client.missTime > 0 || player.isHandsBusy() || player.isSpectator()) return false;

		Inventory inv = player.getInventory();
		if (player.getMainHandItem().has(DataComponents.PIERCING_WEAPON)) return false; // zwykłe pchnięcie
		int spearSlot = findSpear(inv);
		if (spearSlot < 0) return false;
		ItemStack spear = inv.getItem(spearSlot);
		PiercingWeapon piercing = spear.get(DataComponents.PIERCING_WEAPON);
		if (piercing == null) return false;
		// Naładowanie liczone z atrybutów aktualnie trzymanego przedmiotu - tak samo policzy je serwer.
		if (player.cannotAttackWithItem(spear, 0)) return false;

		int previous = inv.getSelectedSlot();
		Config cfg = PvpTricksMod.config;
		boolean lunge = cfg.lungeAlways || PvpTricksMod.lungeArmed;
		if (lunge ? cfg.lungeShow : cfg.ldirShow) Visuals.showSlot(spearSlot);
		inv.setSelectedSlot(spearSlot);
		client.gameMode.piercingAttack(spear.getAttackAnimation(), piercing); // zmiana slotu + pakiet STAB + machnięcie
		inv.setSelectedSlot(previous);
		((InteractionManagerAccessor) client.gameMode).pvptricks$syncSelectedSlot();

		PvpTricksMod.lungeArmed = false;
		return true;
	}
}
