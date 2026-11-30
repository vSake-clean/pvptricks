package pl.vsake.pvptricks;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.text.Text;

/** Napis pod celownikiem: na co automat czeka, zanim puści hit. */
public final class Feedback {
	private static long ticks;
	private static Text waitText;
	private static int waitColor;
	private static long waitTick = -100;

	private Feedback() {
	}

	public static void tick() {
		ticks++;
	}

	public static void reset() {
		waitTick = -100;
	}

	/** Automat właśnie wstrzymuje hit; napis znika, gdy przestaje być odświeżany. */
	public static void waiting(Text text, int color) {
		waitText = text;
		waitColor = color;
		waitTick = ticks;
	}

	public static void render(DrawContext context, MinecraftClient client) {
		if (waitText != null && ticks - waitTick <= 2) {
			context.drawCenteredTextWithShadow(client.textRenderer, waitText,
					context.getScaledWindowWidth() / 2, context.getScaledWindowHeight() / 2 + 12, waitColor);
		}
	}
}
