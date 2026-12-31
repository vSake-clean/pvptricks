package pl.vsake.pvptricks;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.item.equipment.Equippable;

/**
 * Auto armor: zakłada najlepszą zbroję z ekwipunku, po jednej części naraz. Liczy pancerz, twardość i enchanty,
 * a część prawie zepsutą wymienia na zdrowszą. Nie rusza elytry ani klątwy uwiązania.
 */
public final class AutoArmor {
	/** Kolejność i sloty okna ekwipunku: hełm 5, klata 6, spodnie 7, buty 8. */
	private static final EquipmentSlot[] SLOTS = {EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.HEAD, EquipmentSlot.FEET};
	private static final int[] MENU = {6, 7, 5, 8};
	/** Tyle ocena musi być lepsza, żeby zmieniać (inaczej dwie równe części krążyłyby w kółko). */
	private static final double BETTER = 0.05;
	private static final double WORN_OUT = 100;
	private static final int MAX_TRIES = 3;

	private static int wait;
	private static int tries;
	private static int lastSlot = -1;

	private AutoArmor() {
	}

	static EquipmentSlot slotOf(ItemStack stack) {
		Equippable equippable = stack.get(DataComponents.EQUIPPABLE);
		return equippable == null || stack.has(DataComponents.GLIDER) ? null : equippable.slot();
	}

	/** Ocena części zbroi; 0 dla czegoś, co nie chroni (dynia, głowa). */
	static double score(ItemStack stack, EquipmentSlot slot) {
		if (stack.isEmpty()) return 0;
		ItemAttributeModifiers mods = stack.getOrDefault(DataComponents.ATTRIBUTE_MODIFIERS, ItemAttributeModifiers.EMPTY);
		double armor = mods.compute(Attributes.ARMOR, 0, slot);
		if (armor <= 0) return 0;
		// Punkt pancerza i poziom Protection zdejmują po 4% obrażeń; twardość pomaga tylko przy mocnych ciosach.
		double score = armor + 0.4 * mods.compute(Attributes.ARMOR_TOUGHNESS, 0, slot)
				+ 0.5 * 10 * mods.compute(Attributes.KNOCKBACK_RESISTANCE, 0, slot)
				+ Util.enchantmentLevel(stack, Enchantments.PROTECTION)
				+ 0.5 * Util.enchantmentLevel(stack, Enchantments.BLAST_PROTECTION)
				+ 0.3 * Util.enchantmentLevel(stack, Enchantments.PROJECTILE_PROTECTION)
				+ 0.2 * Util.enchantmentLevel(stack, Enchantments.FEATHER_FALLING)
				+ 0.1 * Util.enchantmentLevel(stack, Enchantments.UNBREAKING);
		// Przy równych częściach wygrywa mniej zużyta, ale dopiero różnica ponad jedną czwartą coś zmienia.
		score += 0.2 * ArmorHud.percent(stack) / 100.0;
		int min = PvpTricksMod.config.autoArmorDurability;
		if (min > 0 && stack.isDamageableItem() && ArmorHud.percent(stack) <= min) score -= WORN_OUT;
		return score;
	}

	public static void tick(Minecraft client) {
		Config cfg = PvpTricksMod.config;
		LocalPlayer p = client.player;
		if (!cfg.autoArmor || p == null || client.gameMode == null || p.isCreative() || p.isSpectator() || !p.isAlive()
				|| client.gui.screen() != null || p.containerMenu != p.inventoryMenu) {
			reset();
			return;
		}
		if (wait > 0) {
			wait--;
			return;
		}
		if (p.isUsingItem() || !p.inventoryMenu.getCarried().isEmpty()) return;
		Inventory inv = p.getInventory();
		for (int i = 0; i < SLOTS.length; i++) {
			ItemStack worn = p.getItemBySlot(SLOTS[i]);
			if (!worn.isEmpty() && slotOf(worn) == null && (cfg.autoArmorKeepElytra || !worn.has(DataComponents.GLIDER))) continue;
			if (Util.enchantmentLevel(worn, Enchantments.BINDING_CURSE) > 0) continue;
			int from = best(inv, SLOTS[i], worn.isEmpty() ? 0 : score(worn, SLOTS[i]), worn.isEmpty());
			if (from < 0) continue;
			// Serwer cofa zmianę (np. arena pilnuje ekwipunku): po paru próbach odpoczynek zamiast klikania w kółko.
			tries = lastSlot == i ? tries + 1 : 1;
			lastSlot = i;
			if (tries > MAX_TRIES) {
				tries = 0;
				wait = 200;
				return;
			}
			equip(client, p, from, MENU[i], worn.isEmpty());
			wait = cfg.autoArmorDelay + Util.rttTicks(client);
			return;
		}
		lastSlot = -1;
		tries = 0;
	}

	/** Slot ekwipunku (0-35) z częścią lepszą niż noszona albo -1. */
	static int best(Inventory inv, EquipmentSlot slot, double worn, boolean empty) {
		int found = -1;
		double top = empty ? Double.NEGATIVE_INFINITY : worn + BETTER;
		for (int i = 0; i < 36; i++) {
			ItemStack s = inv.getItem(i);
			if (s.isEmpty() || slotOf(s) != slot || Util.enchantmentLevel(s, Enchantments.BINDING_CURSE) > 0) continue;
			double score = score(s, slot);
			if (score == 0 || score <= top) continue;
			top = score;
			found = i;
		}
		return found;
	}

	private static void equip(Minecraft client, LocalPlayer p, int from, int armorSlot, boolean empty) {
		int id = p.inventoryMenu.containerId;
		if (from < 9) {
			// Z hotbara: jak najechanie na slot zbroi i wciśnięcie cyfry.
			client.gameMode.handleContainerInput(id, armorSlot, from, ContainerInput.SWAP, p);
		} else if (empty) {
			client.gameMode.handleContainerInput(id, from, 0, ContainerInput.QUICK_MOVE, p);
		} else {
			client.gameMode.handleContainerInput(id, from, 0, ContainerInput.PICKUP, p);
			client.gameMode.handleContainerInput(id, armorSlot, 0, ContainerInput.PICKUP, p);
			client.gameMode.handleContainerInput(id, from, 0, ContainerInput.PICKUP, p);
		}
	}

	public static void reset() {
		wait = 0;
		tries = 0;
		lastSlot = -1;
	}
}
