package pl.vsake.pvptricks;

import net.minecraft.client.gui.GuiGraphicsExtractor;

/** Wariant moda. Wersja minimalistyczna ma własną klasę o tej nazwie w src/minimal (patrz build.gradle). */
public final class Flavor {
	/** Czy jest kosmiczne niebo, tło ClickGUI i menu główne (oraz ich ustawienia w GUI). */
	public static final boolean COSMIC = true;

	private Flavor() {
	}

	/** Kosmiczne tło ClickGUI; false, gdy trzeba narysować zwykłe. */
	public static boolean guiBackdrop(GuiGraphicsExtractor context, int width, int height) {
		return PvpTricksMod.config.guiCosmicBackground && CosmicSky.drawBackdrop(context, width, height, false);
	}
}
