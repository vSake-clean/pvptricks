package pl.vsake.pvptricks;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;
import net.minecraft.ChatFormatting;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.util.Util;

/**
 * Dwa przesuwalne panele HUD: lista włączonych funkcji i lista bindów. Pozycja panelu to "kotwica"
 * zapisana jako ułamek ekranu: w prawej połowie ekranu kotwica jest prawą krawędzią panelu (tekst
 * wyrównany do prawej), w dolnej połowie - dolną (panel rośnie w górę). Dzięki temu panel przy krawędzi
 * zostaje przy niej, niezależnie od tego, ile ma linii, jak jest duży i jaki jest rozmiar okna.
 *
 * Wersja minimalistyczna: treść paneli powstaje najwyżej 20 razy na sekundę zamiast co klatkę.
 */
public final class HudPanels {
	public enum Panel { STATUS, BINDS }

	/** @param id id bindu dla linii panelu bindów, inaczej null */
	public record Line(Component text, int color, String id) {
		public Line(Component text, int color) {
			this(text, color, null);
		}
	}

	/** Prostokąt panelu na ekranie, w pikselach GUI (już po przeskalowaniu). */
	public record Rect(int x, int y, int w, int h) {
		public boolean contains(double px, double py) {
			return px >= x && px < x + w && py >= y && py < y + h;
		}
	}

	private record Bind(KeyMapping key, String nameKey, BooleanSupplier active) {
	}

	public static final float MIN_SCALE = 0.5f;
	public static final float MAX_SCALE = 2.0f;
	private static final int LINE = 10;
	private static final int MARGIN = 3;
	private static final List<Bind> BINDS = new ArrayList<>();

	private HudPanels() {
	}

	/** Rejestracja bindu do panelu; {@code active} mówi, czy funkcja jest teraz włączona/uzbrojona. */
	public static void bind(KeyMapping key, String nameKey, BooleanSupplier active) {
		BINDS.add(new Bind(key, nameKey, active));
	}

	/** Klawisz zarejestrowany pod daną nazwą funkcji albo null. */
	public static KeyMapping keyFor(String nameKey) {
		for (Bind bind : BINDS) {
			if (bind.nameKey().equals(nameKey)) return bind.key();
		}
		return null;
	}

	/** Wszystkie bindy moda w kolejności rejestracji: klucz nazwy -> klawisz. */
	public static java.util.Map<String, KeyMapping> keys() {
		java.util.Map<String, KeyMapping> keys = new java.util.LinkedHashMap<>();
		for (Bind bind : BINDS) keys.put(bind.nameKey(), bind.key());
		return keys;
	}

	/** Linie panelu bindów w grze (bez schowanych). */
	public static List<Line> bindLines() {
		return bindLines(false);
	}

	/** @param withHidden true na ekranie edycji: schowane bindy też są, przekreślone i szare */
	public static List<Line> bindLines(boolean withHidden) {
		List<String> hidden = PvpTricksMod.config.hudHiddenBinds;
		List<Line> lines = new ArrayList<>();
		for (Bind bind : BINDS) {
			if (bind.key().isUnbound()) continue;
			String id = bind.key().getName();
			MutableComponent key = Component.literal("[").append(bind.key().getTranslatedKeyMessage()).append("] ");
			MutableComponent name = Component.translatable(bind.nameKey());
			if (hidden.contains(id)) {
				if (!withHidden) continue;
				lines.add(new Line(key.append(name).withStyle(ChatFormatting.DARK_GRAY, ChatFormatting.STRIKETHROUGH), 0xFFFFFFFF, id));
				continue;
			}
			boolean on = bind.active().getAsBoolean();
			MutableComponent text = key.withStyle(on ? ChatFormatting.GREEN : ChatFormatting.GRAY)
					.append(name.withStyle(on ? ChatFormatting.GREEN : ChatFormatting.WHITE));
			lines.add(new Line(text, 0xFFFFFFFF, id));
		}
		return lines;
	}

	public static void toggleHidden(String id) {
		List<String> hidden = PvpTricksMod.config.hudHiddenBinds;
		if (!hidden.remove(id)) hidden.add(id);
	}

	public static float anchorX(Panel panel) {
		Config cfg = PvpTricksMod.config;
		return panel == Panel.STATUS ? cfg.hudStatusX : cfg.hudBindsX;
	}

	public static float anchorY(Panel panel) {
		Config cfg = PvpTricksMod.config;
		return panel == Panel.STATUS ? cfg.hudStatusY : cfg.hudBindsY;
	}

	public static float scale(Panel panel) {
		Config cfg = PvpTricksMod.config;
		return panel == Panel.STATUS ? cfg.hudStatusScale : cfg.hudBindsScale;
	}

	public static void setScale(Panel panel, float scale) {
		scale = Math.round(Math.clamp(scale, MIN_SCALE, MAX_SCALE) * 10f) / 10f;
		Config cfg = PvpTricksMod.config;
		if (panel == Panel.STATUS) cfg.hudStatusScale = scale;
		else cfg.hudBindsScale = scale;
	}

	/** Gdzie leży panel o podanych liniach przy obecnej kotwicy i wielkości. */
	public static Rect rect(Panel panel, List<Line> lines, Font font, int screenW, int screenH) {
		float s = scale(panel);
		int raw = 0;
		for (Line line : lines) raw = Math.max(raw, font.width(line.text()));
		int w = (int) Math.ceil(raw * s);
		int h = (int) Math.ceil((Math.max(1, lines.size()) * LINE - 1) * s);
		float fx = anchorX(panel), fy = anchorY(panel);
		int ax = Math.round(fx * screenW), ay = Math.round(fy * screenH);
		int x = fx > 0.5f ? ax - w : ax;
		int y = fy > 0.5f ? ay - h : ay;
		x = Math.clamp(x, MARGIN, Math.max(MARGIN, screenW - w - MARGIN));
		y = Math.clamp(y, MARGIN, Math.max(MARGIN, screenH - h - MARGIN));
		return new Rect(x, y, w, h);
	}

	/** Prostokąt elementu o wielkości w x h przy kotwicy (fx, fy), tak jak dla paneli. */
	public static Rect anchored(float fx, float fy, int w, int h, int screenW, int screenH) {
		int ax = Math.round(fx * screenW), ay = Math.round(fy * screenH);
		int x = fx > 0.5f ? ax - w : ax;
		int y = fy > 0.5f ? ay - h : ay;
		x = Math.clamp(x, MARGIN, Math.max(MARGIN, screenW - w - MARGIN));
		y = Math.clamp(y, MARGIN, Math.max(MARGIN, screenH - h - MARGIN));
		return new Rect(x, y, w, h);
	}

	/** Kotwica {fx, fy} dla elementu, którego lewy górny róg ma być w (x, y). */
	public static float[] anchorFor(int x, int y, int w, int h, int screenW, int screenH) {
		x = Math.clamp(x, MARGIN, Math.max(MARGIN, screenW - w - MARGIN));
		y = Math.clamp(y, MARGIN, Math.max(MARGIN, screenH - h - MARGIN));
		boolean right = x + w / 2f > screenW / 2f;
		boolean bottom = y + h / 2f > screenH / 2f;
		return new float[] {(right ? x + w : x) / (float) screenW, (bottom ? y + h : y) / (float) screenH};
	}

	/** Która linia panelu jest pod punktem (px, py), albo -1. */
	public static int lineAt(Panel panel, List<Line> lines, Rect rect, double px, double py) {
		if (!rect.contains(px, py)) return -1;
		int index = (int) Math.floor((py - rect.y()) / (LINE * scale(panel)));
		return index >= 0 && index < lines.size() ? index : -1;
	}

	/** Przesunięcie panelu tak, żeby jego lewy górny róg był w (x, y); zapisuje kotwicę. */
	public static void moveTo(Panel panel, int x, int y, int w, int h, int screenW, int screenH) {
		x = Math.clamp(x, MARGIN, Math.max(MARGIN, screenW - w - MARGIN));
		y = Math.clamp(y, MARGIN, Math.max(MARGIN, screenH - h - MARGIN));
		boolean right = x + w / 2f > screenW / 2f;
		boolean bottom = y + h / 2f > screenH / 2f;
		float fx = (right ? x + w : x) / (float) screenW;
		float fy = (bottom ? y + h : y) / (float) screenH;
		Config cfg = PvpTricksMod.config;
		if (panel == Panel.STATUS) {
			cfg.hudStatusX = fx;
			cfg.hudStatusY = fy;
		} else {
			cfg.hudBindsX = fx;
			cfg.hudBindsY = fy;
		}
	}

	public static void draw(GuiGraphicsExtractor context, Font font, Panel panel, List<Line> lines, Rect rect) {
		boolean alignRight = anchorX(panel) > 0.5f;
		float s = scale(panel);
		float innerW = rect.w() / s;
		context.pose().pushMatrix();
		context.pose().translate(rect.x(), rect.y());
		context.pose().scale(s, s);
		int y = 0;
		for (Line line : lines) {
			int x = alignRight ? Math.round(innerW - font.width(line.text())) : 0;
			context.text(font, line.text(), x, y, line.color());
			y += LINE;
		}
		context.pose().popMatrix();
	}

	private static final long REFRESH_MS = 50;
	private static List<Line> statusCache = List.of();
	private static List<Line> bindCache = List.of();
	private static long statusTime = -REFRESH_MS;
	private static long bindTime = -REFRESH_MS;

	/** Z HUD gry. Te same obiekty Component przez kilka klatek: gra pamięta w nich ułożony tekst. */
	public static void render(GuiGraphicsExtractor context, Minecraft client, Supplier<List<Line>> statusLines) {
		Config cfg = PvpTricksMod.config;
		int w = context.guiWidth(), h = context.guiHeight();
		long now = Util.getMillis();
		if (cfg.hudShowStatus) {
			if (now - statusTime >= REFRESH_MS) {
				statusTime = now;
				statusCache = statusLines.get();
			}
			if (!statusCache.isEmpty()) {
				draw(context, client.font, Panel.STATUS, statusCache, rect(Panel.STATUS, statusCache, client.font, w, h));
			}
		}
		if (cfg.hudShowBinds) {
			if (now - bindTime >= REFRESH_MS) {
				bindTime = now;
				bindCache = bindLines();
			}
			if (!bindCache.isEmpty()) {
				draw(context, client.font, Panel.BINDS, bindCache, rect(Panel.BINDS, bindCache, client.font, w, h));
			}
		}
	}
}
