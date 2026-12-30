package pl.vsake.pvptricks;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;
import net.minecraft.util.Util;

/**
 * Wspólny wygląd Shake Client: kolor akcentu, zaokrąglone prostokąty, tekst gradientem i logo.
 *
 * Wersja minimalistyczna: gradient z szerszych pasków i logo z odcinków zamiast pojedynczych pikseli,
 * czyli kilka razy mniej prostokątów na klatkę. Bez logo menu głównego.
 */
public final class Theme {
	public static final String NAME = "Shake";
	public static final String SUFFIX = "Client";
	public static final String VERSION = FabricLoader.getInstance().getModContainer("pvptricks")
			.map(mod -> mod.getMetadata().getVersion().getFriendlyString()).orElse("?");

	/** Logo: litera S w nawiasach "drgania", 13 x 7 pikseli. */
	private static final String[] LOGO = {
			"....#####....",
			".#.##...##.#.",
			"#..##.......#",
			"#...#####...#",
			"#.......##..#",
			".#.##...##.#.",
			"....#####....",
	};
	public static final int LOGO_W = 13;
	public static final int LOGO_H = 7;

	private Theme() {
	}

	/** Kolor akcentu w danym miejscu (px od lewej krawędzi elementu), płynący w czasie. */
	public static int accent(int offset) {
		float t = (Util.getMillis() % 1_000_000L) / 1000f;
		Config.GuiAccent a = PvpTricksMod.config.guiAccent;
		if (a == Config.GuiAccent.RAINBOW) {
			float hue = (t * 0.12f + offset * 0.003f) % 1f;
			return Mth.hsvToArgb(hue, 0.65f, 1f, 0xFF);
		}
		float k = (Mth.sin(t * 1.8f - offset * 0.035f) + 1f) / 2f;
		return ARGB.srgbLerp(k, a.from, a.to);
	}

	private static final int STRIP = 6;

	/** Poziomy gradient akcentu paskami po {@link #STRIP} px. */
	public static void hGradient(GuiGraphicsExtractor c, int x1, int y1, int x2, int y2, int offset, int alpha) {
		for (int i = x1; i < x2; i += STRIP) {
			c.fill(i, y1, Math.min(i + STRIP, x2), y2, ARGB.color(alpha, accent(offset + i - x1)));
		}
	}

	/** Prostokąt z rogami ściętymi o 2 px (bez nakładania się półprzezroczystych pasów). */
	public static void round2(GuiGraphicsExtractor c, int x, int y, int w, int h, int color) {
		if (w < 4 || h < 4) {
			c.fill(x, y, x + w, y + h, color);
			return;
		}
		c.fill(x + 2, y, x + w - 2, y + h, color);
		c.fill(x + 1, y + 1, x + 2, y + h - 1, color);
		c.fill(x + w - 2, y + 1, x + w - 1, y + h - 1, color);
		c.fill(x, y + 2, x + 1, y + h - 2, color);
		c.fill(x + w - 1, y + 2, x + w, y + h - 2, color);
	}

	public static void round1(GuiGraphicsExtractor c, int x, int y, int w, int h, int color) {
		c.fill(x + 1, y, x + w - 1, y + h, color);
		c.fill(x, y + 1, x + 1, y + h - 1, color);
		c.fill(x + w - 1, y + 1, x + w, y + h - 1, color);
	}

	/** Tekst, w którym każda litera ma kolor akcentu ze swojego miejsca. Zwraca szerokość. */
	public static int gradientText(GuiGraphicsExtractor c, Font font, String text, int x, int y, int offset) {
		int cx = x;
		for (int i = 0; i < text.length(); i++) {
			String ch = String.valueOf(text.charAt(i));
			c.text(font, ch, cx, y, accent(offset + cx - x));
			cx += font.width(ch);
		}
		return cx - x;
	}

	/**
	 * Logo z pikseli o boku {@code pixel}. Co ~3 s litera S przez chwilę drga na boki (stąd nazwa),
	 * nawiasy zostają w miejscu.
	 */
	public static void logo(GuiGraphicsExtractor c, int x, int y, int pixel, boolean shake) {
		int jitter = 0;
		if (shake) {
			long t = Util.getMillis() % 3000L;
			if (t < 360) jitter = (t / 60) % 2 == 0 ? 1 : -1;
		}
		for (int row = 0; row < LOGO_H; row++) {
			String line = LOGO[row];
			for (int col = 0; col < LOGO_W; ) {
				if (line.charAt(col) != '#') {
					col++;
					continue;
				}
				boolean letter = col >= 3 && col <= 9;
				int end = col + 1;
				while (end < LOGO_W && line.charAt(end) == '#' && (end >= 3 && end <= 9) == letter) end++;
				int px = x + col * pixel + (letter ? jitter * Math.max(1, pixel / 2) : 0);
				int py = y + row * pixel;
				int color = accent((col + end - 1) * pixel / 2 + row * 2);
				c.fill(px, py, px + (end - col) * pixel, py + pixel, letter ? color : ARGB.color(0xB0, color));
				col = end;
			}
		}
	}
}
