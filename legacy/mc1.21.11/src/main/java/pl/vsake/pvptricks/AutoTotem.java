package pl.vsake.pvptricks;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.ingame.InventoryScreen;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.screen.slot.SlotActionType;

/**
 * Auto totem: gdy w lewej ręce nie ma totemu (np. po zużyciu), mod wkłada tam następny z ekwipunku
 * (zamiana jak klawisz F w ekwipunku). Gdy lewa ręka trzyma coś innego (tarczę), robi to dopiero przy
 * HP poniżej progu; próg 20 znaczy "totem zawsze".
 */
public final class AutoTotem {
	private static int wait;

	private AutoTotem() {
	}

	public static void tick(MinecraftClient client) {
		Config cfg = PvpTricksMod.config;
		ClientPlayerEntity p = client.player;
		if (!cfg.autoTotem || p == null || client.interactionManager == null || p.isCreative() || p.isSpectator()) return;
		if (client.currentScreen != null && !(client.currentScreen instanceof InventoryScreen)) return;
		if (p.currentScreenHandler != p.playerScreenHandler) return;
		ItemStack off = p.getOffHandStack();
		if (off.isOf(Items.TOTEM_OF_UNDYING)) {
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
		client.interactionManager.clickSlot(p.playerScreenHandler.syncId, screenSlot, 40, SlotActionType.SWAP, p);
	}

	/** Najpierw plecak, potem hotbar (żeby nie zabierać totemu z ręki, w której go trzymasz). */
	private static int find(PlayerInventory inv) {
		for (int i = 9; i < 36; i++) {
			if (inv.getStack(i).isOf(Items.TOTEM_OF_UNDYING)) return i;
		}
		for (int i = 0; i < 9; i++) {
			if (i != inv.getSelectedSlot() && inv.getStack(i).isOf(Items.TOTEM_OF_UNDYING)) return i;
		}
		return -1;
	}

	public static void reset() {
		wait = 0;
	}
}
