package pl.vsake.pvptricks;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemCooldowns;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Cooldowny: ikona i sekundy do końca dla wszystkiego z ekwipunku, co teraz czeka (perła, wind charge, tarcza...). */
public final class CooldownHud extends HudElement {
	private static final int S = 18;
	private static final int PAD = 4;
	private static final int TEXT_W = 26;

	public static final CooldownHud INSTANCE = new CooldownHud();

	/** @param ticks ile zostało, @param part jaka część cooldownu została (0-1) */
	record Row(ItemStack stack, float ticks, float part) {
	}

	private static List<Row> rows = List.of();

	private CooldownHud() {
		super("cooldowns", "pvptricks.name.cooldowns", 0f, 0.62f);
	}

	@Override
	public boolean enabled() {
		return PvpTricksMod.config.cooldownHud;
	}

	@Override
	public void setEnabled(boolean on) {
		PvpTricksMod.config.cooldownHud = on;
	}

	/** Raz na tick wystarczy: gra liczy cooldowny w tickach. */
	public static void tick(Minecraft client) {
		if (!PvpTricksMod.config.cooldownHud || client.player == null) {
			rows = List.of();
			return;
		}
		rows = collect(client.player.getInventory(), client.player.getCooldowns());
	}

	static List<Row> collect(Inventory inv, ItemCooldowns cooldowns) {
		List<Row> out = null;
		Set<Identifier> seen = null;
		for (int i = 0; i < inv.getContainerSize(); i++) {
			ItemStack stack = inv.getItem(i);
			if (stack.isEmpty()) continue;
			float now = cooldowns.getCooldownPercent(stack, 0f);
			if (now <= 0f) continue;
			if (out == null) {
				out = new ArrayList<>();
				seen = new HashSet<>();
			}
			if (!seen.add(cooldowns.getCooldownGroup(stack))) continue;
			// Gra podaje tylko ułamek; o ile maleje przez tick, tyle wynosi 1/cały czas.
			float step = now - cooldowns.getCooldownPercent(stack, 1f);
			out.add(new Row(stack, step <= 0f ? 0f : now / step, now));
		}
		return out == null ? List.of() : out;
	}

	private static List<Row> shown(boolean preview) {
		if (!rows.isEmpty() || !preview) return rows;
		return List.of(new Row(new ItemStack(Items.ENDER_PEARL), 126, 0.42f), new Row(new ItemStack(Items.SHIELD), 64, 0.64f));
	}

	@Override
	public boolean hasContent(Minecraft client) {
		return !rows.isEmpty();
	}

	@Override
	public int width(Minecraft client, boolean preview) {
		return 2 * PAD + S + TEXT_W;
	}

	@Override
	public int height(Minecraft client, boolean preview) {
		return 2 * PAD + Math.max(1, shown(preview).size()) * S;
	}

	@Override
	protected void draw(GuiGraphicsExtractor c, Minecraft client, boolean preview) {
		int w = width(client, preview);
		panel(c, w, height(client, preview));
		int y = PAD;
		for (Row r : shown(preview)) {
			c.item(r.stack(), PAD, y);
			float seconds = r.ticks() / 20f;
			c.text(client.font, String.format(Locale.ROOT, seconds < 10f ? "%.1fs" : "%.0fs", seconds), PAD + S + 2, y + 2, TEXT);
			int x = PAD + S + 2, full = TEXT_W - 4;
			c.fill(x, y + 12, x + full, y + 14, 0x60000000);
			c.fill(x, y + 12, x + Math.round(full * (1f - r.part())), y + 14, Theme.accent(x));
			y += S;
		}
	}

	public static void reset() {
		rows = List.of();
	}
}
