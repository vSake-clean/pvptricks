package pl.vsake.pvptricks;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;

import java.util.ArrayList;
import java.util.List;

/**
 * Przesuwalny element HUD (watermark, keystrokes, efekty, ekwipunek, współrzędne, combo). Miejsce to
 * kotwica jak przy panelach HUD, zapisana w {@code Config.hudElements} razem z wielkością. Rysuje
 * się we własnych współrzędnych od (0, 0), a skalę i przesunięcie dokłada {@link #render}.
 */
public abstract class HudElement {
	public static final List<HudElement> ALL = new ArrayList<>();

	public static final int BG = 0xD8111116;
	public static final int TEXT = 0xFFEDEDF5;
	public static final int DIM = 0xFF8C8C9A;

	public final String id;
	public final String nameKey;
	private final float defX;
	private final float defY;

	protected HudElement(String id, String nameKey, float defX, float defY) {
		this.id = id;
		this.nameKey = nameKey;
		this.defX = defX;
		this.defY = defY;
		ALL.add(this);
	}

	public abstract boolean enabled();

	public abstract void setEnabled(boolean on);

	/** Wymiary bez skali; {@code preview} na ekranie edycji, gdy nie ma czego pokazać. */
	public abstract int width(MinecraftClient client, boolean preview);

	public abstract int height(MinecraftClient client, boolean preview);

	/** Czy jest coś do narysowania w grze (np. są efekty). */
	public boolean hasContent(MinecraftClient client) {
		return true;
	}

	protected abstract void draw(DrawContext c, MinecraftClient client, boolean preview);

	public Config.HudPos pos() {
		return PvpTricksMod.config.hudElements.computeIfAbsent(id, k -> {
			Config.HudPos p = new Config.HudPos();
			p.x = defX;
			p.y = defY;
			p.scale = 1f;
			return p;
		});
	}

	public void resetPos() {
		PvpTricksMod.config.hudElements.remove(id);
	}

	public HudPanels.Rect rect(MinecraftClient client, int screenW, int screenH, boolean preview) {
		Config.HudPos p = pos();
		int w = (int) Math.ceil(width(client, preview) * p.scale);
		int h = (int) Math.ceil(height(client, preview) * p.scale);
		return HudPanels.anchored(p.x, p.y, w, h, screenW, screenH);
	}

	public void moveTo(int x, int y, HudPanels.Rect r, int screenW, int screenH) {
		float[] a = HudPanels.anchorFor(x, y, r.w(), r.h(), screenW, screenH);
		pos().x = a[0];
		pos().y = a[1];
	}

	public void setScale(float scale) {
		pos().scale = Math.round(Math.clamp(scale, HudPanels.MIN_SCALE, HudPanels.MAX_SCALE) * 10f) / 10f;
	}

	/** Czy element stoi w prawej połowie ekranu (wtedy rośnie w lewo). */
	protected boolean rightSide() {
		return pos().x > 0.5f;
	}

	public void render(DrawContext c, MinecraftClient client, HudPanels.Rect r, boolean preview) {
		float s = pos().scale;
		c.getMatrices().pushMatrix();
		c.getMatrices().translate(r.x(), r.y());
		c.getMatrices().scale(s, s);
		draw(c, client, preview);
		c.getMatrices().popMatrix();
	}

	/** Z HUD gry: wszystkie włączone elementy (bez F3). */
	public static void renderAll(DrawContext c, MinecraftClient client) {
		if (client.getDebugHud().shouldShowDebugHud()) return;
		int w = c.getScaledWindowWidth(), h = c.getScaledWindowHeight();
		for (HudElement e : ALL) {
			if (!e.enabled() || !e.hasContent(client)) continue;
			e.render(c, client, e.rect(client, w, h, false), false);
		}
	}

	/** Tło panelu w stylu klienta: zaokrąglony prostokąt i linia akcentu na dole. */
	protected static void panel(DrawContext c, int w, int h) {
		Theme.round2(c, -1, -1, w + 2, h + 2, 0x50000000);
		Theme.round2(c, 0, 0, w, h, BG);
		Theme.hGradient(c, 2, h - 1, w - 2, h, 0, 0xFF);
	}
}
