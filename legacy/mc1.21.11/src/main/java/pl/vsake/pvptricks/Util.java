package pl.vsake.pvptricks;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayNetworkHandler;
import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.enchantment.Enchantment;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.entry.RegistryEntry;

public final class Util {
	private Util() {
	}

	public static boolean hasEnchantment(ItemStack stack, RegistryKey<Enchantment> key) {
		for (RegistryEntry<Enchantment> entry : stack.getEnchantments().getEnchantments()) {
			if (entry.matchesKey(key)) return true;
		}
		return false;
	}

	/** Ping w obie strony zaokrąglony do ticków (0 w singlu). */
	public static int rttTicks(MinecraftClient client) {
		ClientPlayNetworkHandler net = client.getNetworkHandler();
		if (net == null || client.player == null) return 0;
		PlayerListEntry entry = net.getPlayerListEntry(client.player.getUuid());
		int ms = entry == null ? 0 : Math.max(0, entry.getLatency());
		return Math.min(10, (ms + 25) / 50);
	}
}
