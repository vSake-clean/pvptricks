package pl.vsake.pvptricks;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.hud.InGameHud;
import net.minecraft.entity.effect.StatusEffect;
import net.minecraft.entity.effect.StatusEffectCategory;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffectUtil;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.text.Text;
import net.minecraft.util.Util;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** Efekty mikstur: ikona, nazwa z poziomem i czas; pod koniec (ostatnie 10 s) czas miga. */
public final class PotionHud extends HudElement {
	private static final int ROW = 20;
	private static final int PAD = 4;

	public static final PotionHud INSTANCE = new PotionHud();

	private PotionHud() {
		super("potions", "pvptricks.name.potions", 1f, 0f);
	}

	@Override
	public boolean enabled() {
		return PvpTricksMod.config.potionHud;
	}

	@Override
	public void setEnabled(boolean on) {
		PvpTricksMod.config.potionHud = on;
	}

	private record Row(RegistryEntry<StatusEffect> type, Text name, Text time, boolean harmful, boolean blink) {
	}

	private static List<Row> rows(MinecraftClient client, boolean preview) {
		List<Row> rows = new ArrayList<>();
		if (client.player != null) {
			float tickRate = client.world == null ? 20f : client.world.getTickManager().getTickRate();
			List<StatusEffectInstance> effects = new ArrayList<>(client.player.getStatusEffects());
			effects.sort(Comparator.comparingInt(StatusEffectInstance::getDuration));
			for (StatusEffectInstance e : effects) {
				if (!e.shouldShowIcon()) continue;
				Text name = e.getEffectType().value().getName().copy();
				if (e.getAmplifier() > 0) name = name.copy().append(" ").append(Text.translatable("enchantment.level." + (e.getAmplifier() + 1)));
				boolean ending = !e.isInfinite() && e.isDurationBelow(200);
				rows.add(new Row(e.getEffectType(), name, StatusEffectUtil.getDurationText(e, 1f, tickRate),
						e.getEffectType().value().getCategory() == StatusEffectCategory.HARMFUL, ending));
			}
		}
		if (rows.isEmpty() && preview) {
			rows.add(new Row(StatusEffects.SPEED, StatusEffects.SPEED.value().getName().copy().append(" II"), Text.literal("1:30"), false, false));
			rows.add(new Row(StatusEffects.STRENGTH, StatusEffects.STRENGTH.value().getName(), Text.literal("0:08"), false, true));
		}
		return rows;
	}

	@Override
	public boolean hasContent(MinecraftClient client) {
		return client.player != null && !client.player.getStatusEffects().isEmpty();
	}

	@Override
	public int width(MinecraftClient client, boolean preview) {
		TextRenderer font = client.textRenderer;
		int w = 60;
		for (Row r : rows(client, preview)) w = Math.max(w, Math.max(font.getWidth(r.name()), font.getWidth(r.time())));
		return PAD + 18 + 4 + w + PAD;
	}

	@Override
	public int height(MinecraftClient client, boolean preview) {
		return Math.max(1, rows(client, preview).size()) * ROW + 2 * PAD - 2;
	}

	@Override
	protected void draw(DrawContext c, MinecraftClient client, boolean preview) {
		TextRenderer font = client.textRenderer;
		List<Row> rows = rows(client, preview);
		int w = width(client, preview);
		panel(c, w, height(client, preview));
		boolean blinkOn = (Util.getMeasuringTimeMs() / 300) % 2 == 0;
		int y = PAD;
		for (Row r : rows) {
			c.drawGuiTexture(RenderPipelines.GUI_TEXTURED, InGameHud.getEffectTexture(r.type()), PAD, y, 18, 18);
			int color = r.harmful() ? 0xFFFF6B6B : 0xFF000000 | r.type().value().getColor();
			c.drawTextWithShadow(font, r.name(), PAD + 22, y, color);
			int timeColor = r.blink() ? (blinkOn ? 0xFFFF5555 : DIM) : DIM;
			c.drawTextWithShadow(font, r.time(), PAD + 22, y + 9, timeColor);
			y += ROW;
		}
	}
}
