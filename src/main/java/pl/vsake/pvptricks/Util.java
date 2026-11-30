package pl.vsake.pvptricks;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.core.Holder;
import net.minecraft.network.protocol.game.ServerboundPunchPacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;

public final class Util {
	private Util() {
	}

	public static boolean hasEnchantment(ItemStack stack, ResourceKey<Enchantment> key) {
		for (Holder<Enchantment> entry : stack.getEnchantments().keySet()) {
			if (entry.is(key)) return true;
		}
		return false;
	}

	/** Machnięcie po ataku jak w Minecraft.startAttack (26.x): animacja z przedmiotu i pakiet uderzenia. */
	public static void punch(LocalPlayer player) {
		player.swing(InteractionHand.MAIN_HAND, player.getMainHandItem().getAttackAnimation(), false);
		player.connection.send(ServerboundPunchPacket.INSTANCE);
	}

	/** Ping w obie strony zaokrąglony do ticków (0 w singlu). */
	public static int rttTicks(Minecraft client) {
		ClientPacketListener net = client.getConnection();
		if (net == null || client.player == null) return 0;
		PlayerInfo entry = net.getPlayerInfo(client.player.getUUID());
		int ms = entry == null ? 0 : Math.max(0, entry.getLatency());
		return Math.min(10, (ms + 25) / 50);
	}
}
