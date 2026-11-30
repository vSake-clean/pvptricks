package pl.vsake.pvptricks;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;

/** Podgląd ekwipunku (27 slotów nad hotbarem) i licznik najważniejszych rzeczy do PvP. */
public final class InventoryHud extends HudElement {
	private static final int S = 18;
	private static final int PAD = 4;
	private static final Item[] COUNTED = {Items.TOTEM_OF_UNDYING, Items.ENDER_PEARL, Items.GOLDEN_APPLE, Items.WIND_CHARGE, Items.EXPERIENCE_BOTTLE};

	public static final InventoryHud INSTANCE = new InventoryHud();

	private InventoryHud() {
		super("inventory", "pvptricks.name.inventory", 1f, 0.55f);
	}

	@Override
	public boolean enabled() {
		return PvpTricksMod.config.inventoryHud;
	}

	@Override
	public void setEnabled(boolean on) {
		PvpTricksMod.config.inventoryHud = on;
	}

	@Override
	public int width(MinecraftClient client, boolean preview) {
		return 9 * S + 2 * PAD;
	}

	@Override
	public int height(MinecraftClient client, boolean preview) {
		int h = 2 * PAD;
		if (PvpTricksMod.config.inventoryHudGrid) h += 3 * S;
		if (PvpTricksMod.config.inventoryHudSummary) h += S + (PvpTricksMod.config.inventoryHudGrid ? 3 : 0);
		return Math.max(h, 2 * PAD + S);
	}

	private static int count(PlayerInventory inv, Item item) {
		int n = 0;
		for (int i = 0; i < inv.size(); i++) {
			ItemStack s = inv.getStack(i);
			if (s.isOf(item) || item == Items.GOLDEN_APPLE && s.isOf(Items.ENCHANTED_GOLDEN_APPLE)) n += s.getCount();
		}
		return n;
	}

	@Override
	protected void draw(DrawContext c, MinecraftClient client, boolean preview) {
		Config cfg = PvpTricksMod.config;
		int w = width(client, preview);
		panel(c, w, height(client, preview));
		if (client.player == null) return;
		PlayerInventory inv = client.player.getInventory();
		int y = PAD;
		if (cfg.inventoryHudGrid) {
			for (int row = 0; row < 3; row++) {
				for (int col = 0; col < 9; col++) {
					int x = PAD + col * S;
					c.fill(x + 1, y + row * S + 1, x + S - 1, y + row * S + S - 1, 0x30FFFFFF);
					ItemStack stack = inv.getStack(9 + row * 9 + col);
					c.drawItem(stack, x + 1, y + row * S + 1);
					c.drawStackOverlay(client.textRenderer, stack, x + 1, y + row * S + 1);
				}
			}
			y += 3 * S + 3;
			if (cfg.inventoryHudSummary) Theme.hGradient(c, PAD, y - 2, w - PAD, y - 1, 0, 0x80);
		}
		if (cfg.inventoryHudSummary) {
			int x = PAD;
			for (Item item : COUNTED) {
				int n = count(inv, item);
				ItemStack icon = new ItemStack(item);
				c.drawItem(icon, x + 1, y + 1);
				String text = String.valueOf(n);
				c.drawStackOverlay(client.textRenderer, icon, x + 1, y + 1, n == 0 ? "§c0" : text);
				x += S + 13;
			}
		}
	}
}
