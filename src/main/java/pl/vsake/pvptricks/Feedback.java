package pl.vsake.pvptricks;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

/** Napis pod celownikiem: na co automat czeka, zanim puści hit. */
public final class Feedback {
	private static long ticks;
	private static Component waitText;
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
	public static void waiting(Component text, int color) {
		waitText = text;
		waitColor = color;
		waitTick = ticks;
	}

	public static void render(GuiGraphicsExtractor context, Minecraft client) {
		if (waitText != null && ticks - waitTick <= 2) {
			context.centeredText(client.font, waitText,
					context.guiWidth() / 2, context.guiHeight() / 2 + 12, waitColor);
		}
	}
}
