package pl.vsake.pvptricks;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.entity.LivingEntity;
import net.minecraft.world.GameMode;

/**
 * Własny celownik w kolorze akcentu: cztery ramiona z przerwą, opcjonalna kropka i czarny obrys.
 * Pod spodem pasek naładowania ciosu; gdy cios jest pełny, a celownik na żywym celu, ramiona
 * zbliżają się do środka.
 */
public final class Crosshair {
	private static float spread;

	private Crosshair() {
	}

	/** Z InGameHud.renderCrosshair: true, gdy narysował własny (wtedy gra swojego nie rysuje). */
	public static boolean render(DrawContext c, MinecraftClient client) {
		Config cfg = PvpTricksMod.config;
		if (!cfg.crosshair || client.player == null || client.interactionManager == null) return false;
		if (!client.options.getPerspective().isFirstPerson()) return true;
		if (client.interactionManager.getCurrentGameMode() == GameMode.SPECTATOR) return true;

		int cx = c.getScaledWindowWidth() / 2;
		int cy = c.getScaledWindowHeight() / 2;
		int len = cfg.crosshairLength;
		int t = cfg.crosshairThickness;
		float cooldown = client.player.getAttackCooldownProgress(0f);
		boolean ready = cooldown >= 1f && client.targetedEntity instanceof LivingEntity target && target.isAlive();
		spread += ((ready ? -1f : 0f) - spread) * 0.25f;
		int gap = Math.max(0, cfg.crosshairGap + Math.round(spread * Math.min(cfg.crosshairGap, 2)));
		int a = -(t / 2);
		int b = a + t;

		if (cfg.crosshairOutline) {
			int o = 0xC0000000;
			arms(c, cx, cy, gap, len, a, b, true, o);
			if (cfg.crosshairDot) c.fill(cx + a - 1, cy + a - 1, cx + b + 1, cy + b + 1, o);
		}
		arms(c, cx, cy, gap, len, a, b, false, 0);
		if (cfg.crosshairDot) c.fill(cx + a, cy + a, cx + b, cy + b, Theme.accent(0));

		if (cfg.crosshairCooldown && cooldown < 1f) {
			int w = 16;
			int x = cx - w / 2;
			int y = cy + gap + len + 4;
			c.fill(x - 1, y - 1, x + w + 1, y + 2, 0xA0000000);
			Theme.hGradient(c, x, y, x + Math.round(w * cooldown), y + 1, 0, 0xFF);
		}
		return true;
	}

	/** Ramiona; z obrysem: te same prostokąty powiększone o 1 px w każdą stronę. */
	private static void arms(DrawContext c, int cx, int cy, int gap, int len, int a, int b, boolean outline, int color) {
		int e = outline ? 1 : 0;
		int[][] rects = {
				{cx - gap - len, cy + a, cx - gap, cy + b},
				{cx + gap + 1, cy + a, cx + gap + 1 + len, cy + b},
				{cx + a, cy - gap - len, cx + b, cy - gap},
				{cx + a, cy + gap + 1, cx + b, cy + gap + 1 + len},
		};
		for (int i = 0; i < rects.length; i++) {
			int[] r = rects[i];
			c.fill(r[0] - e, r[1] - e, r[2] + e, r[3] + e, outline ? color : Theme.accent(i * 12));
		}
	}
}
