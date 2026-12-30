package pl.vsake.pvptricks;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * Auto refill: gdy stack na hotbarze się kończy, dokłada z plecaka taki sam przedmiot. Pusty slot
 * uzupełnia tym, co w nim było, dopóki sam nie ruszysz ekwipunku.
 */
public final class AutoRefill {
	private static final ItemStack[] LAST = new ItemStack[9];
	private static int wait;

	private AutoRefill() {
	}

	private static boolean wanted(ItemStack s) {
		Config cfg = PvpTricksMod.config;
		return cfg.refillPearls && s.is(Items.ENDER_PEARL) || cfg.refillWind && s.is(Items.WIND_CHARGE)
				|| cfg.refillGapples && (s.is(Items.GOLDEN_APPLE) || s.is(Items.ENCHANTED_GOLDEN_APPLE));
	}

	public static void tick(Minecraft client) {
		Config cfg = PvpTricksMod.config;
		LocalPlayer p = client.player;
		if (!cfg.autoRefill || p == null || client.gameMode == null || p.isCreative() || p.isSpectator()
				|| client.gui.screen() != null || p.containerMenu != p.inventoryMenu) {
			reset();
			return;
		}
		if (wait > 0) wait--;
		Inventory inv = p.getInventory();
		for (int i = 0; i < 9; i++) {
			ItemStack now = inv.getItem(i);
			if (!now.isEmpty()) LAST[i] = wanted(now) ? now.copy() : null;
		}
		if (wait > 0 || p.isUsingItem() || !p.inventoryMenu.getCarried().isEmpty()) return;
		for (int i = 0; i < 9; i++) {
			ItemStack like = LAST[i];
			if (like == null || !wanted(like)) continue;
			ItemStack now = inv.getItem(i);
			if (now.getCount() > cfg.refillThreshold || !now.isEmpty() && now.getCount() >= now.getMaxStackSize()) continue;
			int from = largest(inv, like);
			if (from < 0) continue;
			int id = p.inventoryMenu.containerId;
			if (now.isEmpty()) {
				client.gameMode.handleContainerInput(id, from, i, ContainerInput.SWAP, p);
			} else {
				// Podnieś, dołóż do stacka, resztę odłóż na miejsce. Sloty 36-44 to hotbar.
				client.gameMode.handleContainerInput(id, from, 0, ContainerInput.PICKUP, p);
				client.gameMode.handleContainerInput(id, 36 + i, 0, ContainerInput.PICKUP, p);
				if (!p.inventoryMenu.getCarried().isEmpty()) {
					client.gameMode.handleContainerInput(id, from, 0, ContainerInput.PICKUP, p);
				}
			}
			wait = cfg.refillDelay;
			return;
		}
	}

	private static int largest(Inventory inv, ItemStack like) {
		int best = -1, count = 0;
		for (int i = 9; i < 36; i++) {
			ItemStack s = inv.getItem(i);
			if (s.getCount() > count && ItemStack.isSameItemSameComponents(s, like)) {
				best = i;
				count = s.getCount();
			}
		}
		return best;
	}

	public static void reset() {
		java.util.Arrays.fill(LAST, null);
		wait = 0;
	}
}
