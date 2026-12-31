package pl.vsake.pvptricks;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Util;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * Wytrzymałość zbroi (i przedmiotów w rękach): ikona i ile jej zostało, od zielonego do czerwonego. Gdy część
 * spadnie poniżej progu, miga i raz ostrzega dźwiękiem oraz napisem.
 */
public final class ArmorHud extends HudElement {
	static final EquipmentSlot[] ARMOR = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
	private static final EquipmentSlot[] HANDS = {EquipmentSlot.MAINHAND, EquipmentSlot.OFFHAND};
	private static final int S = 18;
	private static final int PAD = 4;

	public static final ArmorHud INSTANCE = new ArmorHud();

	/** O tych częściach już ostrzegł; wraca po naprawie albo zmianie na inną. */
	private static final boolean[] WARNED = new boolean[ARMOR.length];

	private ArmorHud() {
		super("armor", "pvptricks.name.armorhud", 0.86f, 1f);
	}

	@Override
	public boolean enabled() {
		return PvpTricksMod.config.armorHud;
	}

	@Override
	public void setEnabled(boolean on) {
		PvpTricksMod.config.armorHud = on;
	}

	/** Ile procent wytrzymałości zostało; 100 dla rzeczy, które się nie psują. */
	static int percent(ItemStack stack) {
		int max = stack.getMaxDamage();
		if (!stack.isDamageableItem() || max <= 0) return 100;
		return Math.clamp((int) Math.ceil(100.0 * (max - stack.getDamageValue()) / max), 0, 100);
	}

	/** Zielony przy pełnej, przez żółty, do czerwonego przy zerze. */
	static int color(int percent) {
		float f = Math.clamp(percent / 100f, 0f, 1f);
		int r = Math.round(255 * Math.min(1f, 2f - 2f * f)), g = Math.round(85 + 170 * Math.min(1f, 2f * f));
		return 0xFF000000 | r << 16 | g << 8 | 0x55;
	}

	private static List<ItemStack> stacks(Minecraft client, boolean preview) {
		List<ItemStack> out = new ArrayList<>();
		LocalPlayer p = client.player;
		if (p != null) {
			for (EquipmentSlot slot : ARMOR) if (!p.getItemBySlot(slot).isEmpty()) out.add(p.getItemBySlot(slot));
			if (PvpTricksMod.config.armorHudHands) {
				for (EquipmentSlot slot : HANDS) if (p.getItemBySlot(slot).isDamageableItem()) out.add(p.getItemBySlot(slot));
			}
		}
		if (out.isEmpty() && preview) {
			int[] left = {90, 62, 35, 9};
			var items = List.of(Items.NETHERITE_HELMET, Items.NETHERITE_CHESTPLATE, Items.NETHERITE_LEGGINGS, Items.NETHERITE_BOOTS);
			for (int i = 0; i < items.size(); i++) {
				ItemStack s = new ItemStack(items.get(i));
				s.setDamageValue(s.getMaxDamage() * (100 - left[i]) / 100);
				out.add(s);
			}
		}
		return out;
	}

	private static String text(ItemStack stack) {
		if (!stack.isDamageableItem()) return "∞";
		return PvpTricksMod.config.armorHudMode == Config.ArmorHudMode.POINTS
				? String.valueOf(stack.getMaxDamage() - stack.getDamageValue()) : percent(stack) + "%";
	}

	private static int cell(Minecraft client, List<ItemStack> stacks) {
		int w = 0;
		for (ItemStack s : stacks) w = Math.max(w, client.font.width(text(s)));
		return w;
	}

	@Override
	public boolean hasContent(Minecraft client) {
		return !stacks(client, false).isEmpty();
	}

	@Override
	public int width(Minecraft client, boolean preview) {
		List<ItemStack> stacks = stacks(client, preview);
		int cell = cell(client, stacks);
		return PvpTricksMod.config.armorHudFlat ? 2 * PAD + Math.max(1, stacks.size()) * (Math.max(S, cell) + 4) - 4 : 2 * PAD + S + 3 + cell;
	}

	@Override
	public int height(Minecraft client, boolean preview) {
		return PvpTricksMod.config.armorHudFlat ? 2 * PAD + S + 9 : 2 * PAD + Math.max(1, stacks(client, preview).size()) * S;
	}

	@Override
	protected void draw(GuiGraphicsExtractor c, Minecraft client, boolean preview) {
		Config cfg = PvpTricksMod.config;
		List<ItemStack> stacks = stacks(client, preview);
		panel(c, width(client, preview), height(client, preview));
		int cell = Math.max(S, cell(client, stacks));
		boolean blink = (Util.getMillis() / 250) % 2 == 0;
		int x = PAD, y = PAD;
		for (ItemStack s : stacks) {
			int left = percent(s);
			String text = text(s);
			int color = left <= cfg.armorHudWarn && s.isDamageableItem() && blink ? 0xFFFF3030 : color(left);
			if (cfg.armorHudFlat) {
				int mid = x + cell / 2;
				c.item(s, mid - 8, y + 1);
				c.itemDecorations(client.font, s, mid - 8, y + 1);
				c.text(client.font, text, mid - client.font.width(text) / 2, y + S, color);
				x += cell + 4;
			} else {
				c.item(s, x + 1, y + 1);
				c.itemDecorations(client.font, s, x + 1, y + 1);
				c.text(client.font, text, x + S + 3, y + 5, color);
				y += S;
			}
		}
	}

	/** Ostrzeżenie, gdy część zbroi zaraz pęknie. */
	public static void tick(Minecraft client) {
		Config cfg = PvpTricksMod.config;
		LocalPlayer p = client.player;
		if (!cfg.armorHud || cfg.armorHudWarn <= 0 || p == null) return;
		for (int i = 0; i < ARMOR.length; i++) {
			ItemStack s = p.getItemBySlot(ARMOR[i]);
			boolean low = !s.isEmpty() && s.isDamageableItem() && percent(s) <= cfg.armorHudWarn;
			if (low && !WARNED[i]) {
				p.sendOverlayMessage(Component.translatable("pvptricks.msg.armor.low", s.getHoverName(), percent(s)).withStyle(ChatFormatting.RED));
				p.playSound(SoundEvents.ITEM_BREAK.value(), 0.7f, 1.4f);
			}
			WARNED[i] = low;
		}
	}

	public static void reset() {
		java.util.Arrays.fill(WARNED, false);
	}
}
