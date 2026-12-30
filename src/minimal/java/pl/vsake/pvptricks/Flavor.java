package pl.vsake.pvptricks;

import net.minecraft.client.gui.GuiGraphicsExtractor;

/** Wersja minimalistyczna: bez kosmicznego nieba, tła i menu. */
public final class Flavor {
	public static final boolean COSMIC = false;

	private Flavor() {
	}

	public static boolean guiBackdrop(GuiGraphicsExtractor context, int width, int height) {
		return false;
	}
}
