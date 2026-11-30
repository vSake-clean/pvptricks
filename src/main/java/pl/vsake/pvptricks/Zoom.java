package pl.vsake.pvptricks;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.Locale;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * Zoom pod klawiszem (domyślnie C): przytrzymanie albo przełącznik. FOV dzielony jest przez
 * przybliżenie, kółko myszy w trakcie zooma zmienia przybliżenie zamiast slotu, a czułość myszy
 * maleje razem z nim. Przejście jest płynne (wykładniczo w skali logarytmicznej, więc 2x->4x trwa
 * tyle samo co 4x->8x) albo natychmiastowe.
 */
public final class Zoom {
	private static final double MIN = 1.0;
	/** Bez praktycznego limitu; ten tylko pilnuje, żeby FOV nie spadł do zera. */
	private static final double MAX = 10000.0;
	/** Jeden ząbek kółka mnoży przybliżenie przez tyle. */
	private static final double SCROLL_STEP = 1.2;
	private static final long LABEL_NANOS = 1_200_000_000L;

	private static KeyMapping key;
	private static boolean toggled;
	/** Przybliżenie ustawione kółkiem w tym zoomie; mniej niż 1 = jeszcze nie ruszane. */
	private static double scrolled = -1;
	/** Przybliżenie na ekranie (z animacją). */
	private static double shown = 1.0;
	private static long lastFrame;
	private static long labelUntil;
	private static boolean wasActive;

	private Zoom() {
	}

	public static void init(KeyMapping zoomKey) {
		key = zoomKey;
	}

	/** F3+C to kombinacja gry (kopiowanie pozycji) - wtedy zoom nie reaguje. */
	private static boolean f3Down(Minecraft client) {
		return InputConstants.isKeyDown(InputConstants.KEY_F3);
	}

	/** Koniec ticka: przełącznik w trybie "wciśnij, żeby włączyć". */
	public static void tick(Minecraft client) {
		Config cfg = PvpTricksMod.config;
		while (key.consumeClick()) {
			if (cfg.zoom && cfg.zoomToggle && !f3Down(client)) toggled = !toggled;
		}
		if (!cfg.zoom || !cfg.zoomToggle || client.player == null) toggled = false;
		boolean on = active();
		if (wasActive && !on && !cfg.zoomKeepScroll) scrolled = -1;
		wasActive = on;
	}

	public static boolean active() {
		Minecraft client = Minecraft.getInstance();
		Config cfg = PvpTricksMod.config;
		if (!cfg.zoom || key == null || client.player == null) return false;
		if (cfg.zoomToggle) return toggled;
		return key.isDown() && client.gui.screen() == null && !f3Down(client);
	}

	private static double target() {
		if (!active()) return 1.0;
		return scrolled >= MIN ? scrolled : PvpTricksMod.config.zoomFactor;
	}

	/** Z Camera.calculateFov, raz na klatkę. */
	public static float fov(float fov) {
		long now = System.nanoTime();
		double dt = lastFrame == 0 ? 0.0 : Math.min((now - lastFrame) / 1.0e9, 0.1);
		lastFrame = now;
		Config cfg = PvpTricksMod.config;
		double goal = target();
		if (!cfg.zoomAnim || cfg.zoomAnimMs <= 0) {
			shown = goal;
		} else {
			// Po zoomAnimMs zostaje ok. 1% drogi.
			double k = 1.0 - Math.exp(-dt * 4.6 / (cfg.zoomAnimMs / 1000.0));
			shown = Math.exp(Math.log(shown) + (Math.log(goal) - Math.log(shown)) * k);
			if (Math.abs(shown - goal) < goal * 0.002) shown = goal;
		}
		return shown <= 1.0 ? fov : (float) (fov / shown);
	}

	/** Mnożnik ruchu myszy: przy 4x kamera obraca się 4 razy wolniej, więc celownik nie skacze. */
	public static double sensitivity() {
		return PvpTricksMod.config.zoomSlowMouse && shown > 1.0 ? 1.0 / shown : 1.0;
	}

	/** Z MouseHandler.onScroll (bez otwartego ekranu): true, gdy kółko poszło na zoom, a nie na hotbar. */
	public static boolean scroll(double amount) {
		Config cfg = PvpTricksMod.config;
		if (!cfg.zoomScroll || !active() || amount == 0.0) return false;
		double from = scrolled >= MIN ? scrolled : cfg.zoomFactor;
		scrolled = Math.clamp(from * Math.pow(SCROLL_STEP, Math.signum(amount)), MIN, MAX);
		labelUntil = System.nanoTime() + LABEL_NANOS;
		return true;
	}

	/** Pod celownikiem przez chwilę po kręceniu kółkiem: aktualne przybliżenie. */
	public static void render(GuiGraphicsExtractor context, Minecraft client) {
		if (!active() || System.nanoTime() > labelUntil) return;
		String text = String.format(Locale.ROOT, "%.1f×", target());
		context.centeredText(client.font, net.minecraft.network.chat.Component.literal(text), context.guiWidth() / 2, context.guiHeight() / 2 + 14, 0xFFFFFFFF);
	}

	public static void reset() {
		toggled = false;
		scrolled = -1;
	}
}
