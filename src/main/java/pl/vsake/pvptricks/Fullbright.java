package pl.vsake.pvptricks;

/** Fullbright: gra liczy światło tak, jakby wymiar był w pełni oświetlony (jaskinie i noc jak w dzień). */
public final class Fullbright {
	private Fullbright() {
	}

	/** Z LightmapRenderStateExtractor.extract: siła widzenia w ciemności podciągnięta do ustawionej siły. */
	public static float nightVision(float original) {
		Config cfg = PvpTricksMod.config;
		if (!cfg.fullbright) return original;
		return Math.max(original, cfg.fullbrightStrength / 100f);
	}
}
