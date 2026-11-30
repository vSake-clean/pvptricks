package pl.vsake.pvptricks;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.util.ARGB;
import net.minecraft.util.Util;
import com.mojang.blaze3d.platform.InputConstants;

import java.util.ArrayDeque;
import java.util.Deque;

/** Keystrokes: WASD, LPM/PPM z CPS i spacja; wciśnięty klawisz wypełnia się kolorem akcentu. */
public final class Keystrokes extends HudElement {
	private static final int K = 18;
	private static final int G = 2;
	private static final int W = 3 * K + 2 * G;

	public static final Keystrokes INSTANCE = new Keystrokes();

	private static final Deque<Long> LEFT = new ArrayDeque<>();
	private static final Deque<Long> RIGHT = new ArrayDeque<>();
	private final float[] anim = new float[7];
	private long lastFrame = Util.getMillis();

	private Keystrokes() {
		super("keystrokes", "pvptricks.name.keystrokes", 0f, 0.42f);
	}

	@Override
	public boolean enabled() {
		return PvpTricksMod.config.keystrokes;
	}

	@Override
	public void setEnabled(boolean on) {
		PvpTricksMod.config.keystrokes = on;
	}

	/** Z Mouse.onMouseButton: wciśnięcie przycisku w grze (bez otwartego ekranu). */
	public static void click(int button) {
		long now = Util.getMillis();
		if (button == InputConstants.MOUSE_BUTTON_LEFT) LEFT.addLast(now);
		else if (button == InputConstants.MOUSE_BUTTON_RIGHT) RIGHT.addLast(now);
	}

	private static int cps(Deque<Long> clicks) {
		long now = Util.getMillis();
		while (!clicks.isEmpty() && now - clicks.peekFirst() > 1000) clicks.pollFirst();
		return clicks.size();
	}

	@Override
	public int width(Minecraft client, boolean preview) {
		return W;
	}

	@Override
	public int height(Minecraft client, boolean preview) {
		return 3 * K + 3 * G + 10;
	}

	@Override
	protected void draw(GuiGraphicsExtractor c, Minecraft client, boolean preview) {
		long now = Util.getMillis();
		float dt = Math.min(0.1f, (now - lastFrame) / 1000f);
		lastFrame = now;
		Options o = client.options;
		Font font = client.font;
		KeyMapping[] keys = {o.keyUp, o.keyLeft, o.keyDown, o.keyRight, o.keyAttack, o.keyUse, o.keyJump};
		for (int i = 0; i < keys.length; i++) {
			boolean down = keys[i].isDown() && client.gui.screen() == null;
			anim[i] += ((down ? 1f : 0f) - anim[i]) * Math.min(1f, dt * 18f);
		}
		key(c, font, K + G, 0, K, K, label(o.keyUp), anim[0]);
		key(c, font, 0, K + G, K, K, label(o.keyLeft), anim[1]);
		key(c, font, K + G, K + G, K, K, label(o.keyDown), anim[2]);
		key(c, font, 2 * (K + G), K + G, K, K, label(o.keyRight), anim[3]);
		int half = (W - G) / 2;
		int y = 2 * (K + G);
		key(c, font, 0, y, half, K, "LMB", anim[4], y + 2);
		key(c, font, half + G, y, W - half - G, K, "RMB", anim[5], y + 2);
		String l = cps(LEFT) + " CPS";
		String r = cps(RIGHT) + " CPS";
		drawSmall(c, font, l, half / 2, y + 11, anim[4]);
		drawSmall(c, font, r, half + G + (W - half - G) / 2, y + 11, anim[5]);
		y += K + G;
		key(c, font, 0, y, W, 10, "", anim[6]);
		c.fill(W / 2 - 8, y + 4, W / 2 + 8, y + 5, ARGB.srgbLerp(anim[6], DIM, 0xFFFFFFFF));
	}

	private static String label(KeyMapping key) {
		String s = key.getTranslatedKeyMessage().getString();
		return s.length() > 3 ? s.substring(0, 3) : s;
	}

	private static void key(GuiGraphicsExtractor c, Font font, int x, int y, int w, int h, String text, float a) {
		key(c, font, x, y, w, h, text, a, y + (h - 8) / 2);
	}

	private static void key(GuiGraphicsExtractor c, Font font, int x, int y, int w, int h, String text, float a, int textY) {
		Theme.round2(c, x, y, w, h, BG);
		if (a > 0.02f) Theme.hGradient(c, x + 1, y + 1, x + w - 1, y + h - 1, x, Math.round(0xE0 * a));
		if (!text.isEmpty()) {
			c.text(font, text, x + (w - font.width(text)) / 2, textY, ARGB.srgbLerp(a, TEXT, 0xFFFFFFFF));
		}
	}

	private static void drawSmall(GuiGraphicsExtractor c, Font font, String text, int cx, int y, float a) {
		c.pose().pushMatrix();
		c.pose().translate(cx, y);
		c.pose().scale(0.5f, 0.5f);
		c.text(font, text, -font.width(text) / 2, 0, ARGB.srgbLerp(a, DIM, 0xFFFFFFFF));
		c.pose().popMatrix();
	}
}
