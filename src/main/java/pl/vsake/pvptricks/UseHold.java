package pl.vsake.pvptricks;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Inventory;
import pl.vsake.pvptricks.mixin.InteractionManagerAccessor;

/**
 * Trzymanie prawego przycisku za gracza (tarcza, jabłko) bez ruszania klawisza: gra co tick chce
 * przerwać używanie, bo klawisz nie jest wciśnięty, a mixin na releaseUsingItem ją zatrzymuje.
 */
public final class UseHold {
	public enum Owner { SHIELD, APPLE }

	private static Owner owner;
	/** Slot, z którego używamy; -1 = lewa ręka. */
	private static int slot;
	private static int returnSlot;
	private static boolean releasing;

	private UseHold() {
	}

	public static Owner owner() {
		return owner;
	}

	/** Z mixinu: czy zatrzymać przerwanie używania przez grę. */
	public static boolean blocksRelease() {
		return owner != null && !releasing;
	}

	/** @param hotbarSlot slot hotbara albo -1 dla lewej ręki */
	static boolean start(Minecraft client, Owner who, int hotbarSlot) {
		LocalPlayer p = client.player;
		if (owner != null || p == null || client.gameMode == null || p.isUsingItem()) return false;
		Inventory inv = p.getInventory();
		returnSlot = inv.getSelectedSlot();
		slot = hotbarSlot;
		if (slot >= 0) inv.setSelectedSlot(slot);
		client.gameMode.useItem(p, slot >= 0 ? InteractionHand.MAIN_HAND : InteractionHand.OFF_HAND);
		if (!p.isUsingItem()) {
			restore(client, p);
			return false;
		}
		owner = who;
		return true;
	}

	static void stop(Minecraft client) {
		if (owner == null) return;
		LocalPlayer p = client.player;
		if (p != null && client.gameMode != null) {
			if (p.isUsingItem()) {
				releasing = true;
				try {
					client.gameMode.releaseUsingItem(p);
				} finally {
					releasing = false;
				}
			}
			restore(client, p);
		}
		owner = null;
	}

	private static void restore(Minecraft client, LocalPlayer p) {
		Inventory inv = p.getInventory();
		// Gracz sam zmienił slot w trakcie: zostaje tam, gdzie chciał.
		if (slot < 0 || inv.getSelectedSlot() != slot) return;
		inv.setSelectedSlot(returnSlot);
		((InteractionManagerAccessor) client.gameMode).pvptricks$syncSelectedSlot();
	}

	/** Koniec używania z innego powodu: zjedzone, tarcza wyłączona toporem, zmiana slotu, otwarty ekran. */
	public static void tick(Minecraft client) {
		if (owner == null) return;
		LocalPlayer p = client.player;
		if (p == null || !p.isAlive() || !p.isUsingItem() || client.gui.screen() != null
				|| slot >= 0 && p.getInventory().getSelectedSlot() != slot) stop(client);
	}

	public static void reset() {
		owner = null;
		releasing = false;
	}
}
