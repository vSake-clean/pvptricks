package pl.vsake.pvptricks;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Util;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffectUtil;
import net.minecraft.world.effect.MobEffects;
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

	private record Row(Holder<MobEffect> type, Component name, Component time, boolean harmful, boolean blink) {
	}

	private static List<Row> rows(Minecraft client, boolean preview) {
		List<Row> rows = new ArrayList<>();
		if (client.player != null) {
			float tickRate = client.level == null ? 20f : client.level.tickRateManager().tickrate();
			List<MobEffectInstance> effects = new ArrayList<>(client.player.getActiveEffects());
			effects.sort(Comparator.comparingInt(MobEffectInstance::getDuration));
			for (MobEffectInstance e : effects) {
				if (!e.showIcon()) continue;
				Component name = e.getEffect().value().getDisplayName().copy();
				if (e.getAmplifier() > 0) name = name.copy().append(" ").append(Component.translatable("enchantment.level." + (e.getAmplifier() + 1)));
				boolean ending = !e.isInfiniteDuration() && e.endsWithin(200);
				rows.add(new Row(e.getEffect(), name, MobEffectUtil.formatDuration(e, 1f, tickRate),
						e.getEffect().value().getCategory() == MobEffectCategory.HARMFUL, ending));
			}
		}
		if (rows.isEmpty() && preview) {
			rows.add(new Row(MobEffects.SPEED, MobEffects.SPEED.value().getDisplayName().copy().append(" II"), Component.literal("1:30"), false, false));
			rows.add(new Row(MobEffects.STRENGTH, MobEffects.STRENGTH.value().getDisplayName(), Component.literal("0:08"), false, true));
		}
		return rows;
	}

	@Override
	public boolean hasContent(Minecraft client) {
		return client.player != null && !client.player.getActiveEffects().isEmpty();
	}

	@Override
	public int width(Minecraft client, boolean preview) {
		Font font = client.font;
		int w = 60;
		for (Row r : rows(client, preview)) w = Math.max(w, Math.max(font.width(r.name()), font.width(r.time())));
		return PAD + 18 + 4 + w + PAD;
	}

	@Override
	public int height(Minecraft client, boolean preview) {
		return Math.max(1, rows(client, preview).size()) * ROW + 2 * PAD - 2;
	}

	@Override
	protected void draw(GuiGraphicsExtractor c, Minecraft client, boolean preview) {
		Font font = client.font;
		List<Row> rows = rows(client, preview);
		int w = width(client, preview);
		panel(c, w, height(client, preview));
		boolean blinkOn = (Util.getMillis() / 300) % 2 == 0;
		int y = PAD;
		for (Row r : rows) {
			c.blitSprite(RenderPipelines.GUI_TEXTURED, net.minecraft.client.gui.Hud.getMobEffectSprite(r.type()), PAD, y, 18, 18);
			int color = r.harmful() ? 0xFFFF6B6B : 0xFF000000 | r.type().value().getColor();
			c.text(font, r.name(), PAD + 22, y, color);
			int timeColor = r.blink() ? (blinkOn ? 0xFFFF5555 : DIM) : DIM;
			c.text(font, r.time(), PAD + 22, y + 9, timeColor);
			y += ROW;
		}
	}
}
