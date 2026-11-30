package pl.vsake.pvptricks;

import net.minecraft.client.MinecraftClient;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.util.hit.HitResult;

/**
 * Anti-miss: kliknięcie ataku w powietrze (celownik nie jest ani na bycie, ani na bloku) nie idzie do
 * gry. Normalnie takie pudło resetuje naładowanie ciosu, więc następny hit byłby słabszy.
 */
public final class AntiMiss {
	private AntiMiss() {
	}

	/** Z MinecraftClient.doAttack: true, gdy to kliknięcie trzeba pominąć. */
	public static boolean blocks(MinecraftClient client) {
		Config cfg = PvpTricksMod.config;
		if (!cfg.antiMiss || client.player == null || client.player.isSpectator()) return false;
		HitResult hit = client.crosshairTarget;
		if (hit != null && hit.getType() != HitResult.Type.MISS) return false;
		return !cfg.antiMissWeaponOnly || client.player.getMainHandStack().contains(DataComponentTypes.WEAPON);
	}
}
