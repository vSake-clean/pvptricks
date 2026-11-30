package pl.vsake.pvptricks;

import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.Identifier;

/** No render: wyłącza rzeczy, które zasłaniają widok w walce. */
public final class NoRender {
	private NoRender() {
	}

	private static boolean on() {
		return PvpTricksMod.config.noRender;
	}

	public static boolean fire() {
		return on() && PvpTricksMod.config.noRenderFire;
	}

	public static boolean water() {
		return on() && PvpTricksMod.config.noRenderWater;
	}

	public static boolean hurtcam() {
		return on() && PvpTricksMod.config.noRenderHurtcam;
	}

	public static boolean totem() {
		return on() && PvpTricksMod.config.noRenderTotem;
	}

	public static boolean hidesOverlay(Identifier texture) {
		if (!on() || !PvpTricksMod.config.noRenderPumpkin || texture == null) return false;
		String path = texture.getPath();
		return path.contains("pumpkinblur") || path.contains("powder_snow_outline");
	}

	public static boolean hidesParticle(ParticleOptions effect) {
		if (!on() || !PvpTricksMod.config.noRenderExplosions) return false;
		return effect.getType() == ParticleTypes.EXPLOSION || effect.getType() == ParticleTypes.EXPLOSION_EMITTER;
	}
}
