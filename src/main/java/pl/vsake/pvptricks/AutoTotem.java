package pl.vsake.pvptricks;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * Auto totem: gdy w lewej ręce nie ma totemu (np. po zużyciu), mod wkłada tam następny z ekwipunku
 * (zamiana jak klawisz F w ekwipunku). Gdy lewa ręka trzyma coś innego (tarczę), robi to dopiero przy
 * HP poniżej progu; próg 20 znaczy "totem zawsze".
 */
public final class AutoTotem {
	private static int wait;

	private AutoTotem() {
	}

	public static void tick(Minecraft client) {
		Config cfg = PvpTricksMod.config;
		LocalPlayer p = client.player;
		if (!cfg.autoTotem || p == null || client.gameMode == null || p.isCreative() || p.isSpectator()) return;
		if (client.gui.screen() != null && !(client.gui.screen() instanceof InventoryScreen)) return;
		if (p.containerMenu != p.inventoryMenu) return;
		ItemStack off = p.getOffhandItem();
		if (off.is(Items.TOTEM_OF_UNDYING)) {
			wait = 0;
			return;
		}
		float hp = p.getHealth() + p.getAbsorptionAmount();
		if (!off.isEmpty() && cfg.autoTotemHealth < 20 && hp > cfg.autoTotemHealth) return;
		int slot = find(p.getInventory());
		if (slot < 0) return;
		if (wait < cfg.autoTotemDelay) {
			wait++;
			return;
		}
		wait = 0;
		// Sloty ekranu ekwipunku: 9-35 to plecak, 36-44 hotbar; przycisk 40 = zamiana z lewą ręką.
		int screenSlot = slot < 9 ? 36 + slot : slot;
		client.gameMode.handleContainerInput(p.inventoryMenu.containerId, screenSlot, 40, ContainerInput.SWAP, p);
	}

	/** Najpierw plecak, potem hotbar (żeby nie zabierać totemu z ręki, w której go trzymasz). */
	private static int find(Inventory inv) {
		for (int i = 9; i < 36; i++) {
			if (inv.getItem(i).is(Items.TOTEM_OF_UNDYING)) return i;
		}
		for (int i = 0; i < 9; i++) {
			if (i != inv.getSelectedSlot() && inv.getItem(i).is(Items.TOTEM_OF_UNDYING)) return i;
		}
		return -1;
	}

	public static void reset() {
		wait = 0;
	}
}
