package pl.vsake.pvptricks;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.core.Holder;
import net.minecraft.network.protocol.game.ServerboundPunchPacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.phys.Vec3;

public final class Util {
	private Util() {
	}

	public static boolean hasEnchantment(ItemStack stack, ResourceKey<Enchantment> key) {
		for (Holder<Enchantment> entry : stack.getEnchantments().keySet()) {
			if (entry.is(key)) return true;
		}
		return false;
	}

	/** Poziom enchantu na przedmiocie, 0 gdy go nie ma. */
	public static int enchantmentLevel(ItemStack stack, ResourceKey<Enchantment> key) {
		for (Holder<Enchantment> entry : stack.getEnchantments().keySet()) {
			if (entry.is(key)) return stack.getEnchantments().getLevel(entry);
		}
		return 0;
	}

	/** Gracz, którego automaty mogą atakować: żywy, nie przyjaciel, nie z drużyny, nie w kreatywnym. */
	public static boolean isEnemy(LocalPlayer me, Player other) {
		return other != me && other.isAlive() && !other.isSpectator() && !other.isCreative()
				&& !Friends.is(other) && !me.isAlliedTo(other);
	}

	/** Najbliższy przeciwnik w zasięgu albo null. */
	public static Player nearestEnemy(Minecraft client, double range) {
		LocalPlayer me = client.player;
		if (me == null || client.level == null) return null;
		Player best = null;
		double bestD = range * range;
		for (Player other : client.level.players()) {
			double d = other.distanceToSqr(me);
			if (d < bestD && isEnemy(me, other)) {
				bestD = d;
				best = other;
			}
		}
		return best;
	}

	/** Przeciwnik najbliżej celownika (do 60 stopni), a gdy nikogo tam nie ma - najbliższy. */
	public static Player aimedEnemy(Minecraft client, double range) {
		LocalPlayer me = client.player;
		if (me == null || client.level == null) return null;
		Vec3 eye = me.getEyePosition(), look = me.getViewVector(1f);
		Player best = null;
		double bestCos = 0.5;
		for (Player other : client.level.players()) {
			if (other.distanceToSqr(me) > range * range || !isEnemy(me, other)) continue;
			double cos = other.getBoundingBox().getCenter().subtract(eye).normalize().dot(look);
			if (cos > bestCos) {
				bestCos = cos;
				best = other;
			}
		}
		return best != null ? best : nearestEnemy(client, range);
	}

	/** Ruch bytu w ostatnim ticku (cudzy gracz nie ma u nas prawdziwej prędkości). */
	public static Vec3 motion(net.minecraft.world.entity.Entity e) {
		return new Vec3(e.getX() - e.xo, e.getY() - e.yo, e.getZ() - e.zo);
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
