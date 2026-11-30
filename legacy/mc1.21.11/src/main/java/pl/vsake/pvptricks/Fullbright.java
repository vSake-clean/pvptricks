package pl.vsake.pvptricks;

/** Fullbright: gra liczy światło tak, jakby wymiar był w pełni oświetlony (jaskinie i noc jak w dzień). */
public final class Fullbright {
	private Fullbright() {
	}

	/** Z LightmapTextureManager.update: jasność otoczenia wymiaru przesunięta ku 1 o ustawioną siłę. */
	public static float ambient(float original) {
		Config cfg = PvpTricksMod.config;
		if (!cfg.fullbright) return original;
		return original + (1f - original) * cfg.fullbrightStrength / 100f;
	}
}
