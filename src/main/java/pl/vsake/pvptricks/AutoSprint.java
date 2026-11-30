package pl.vsake.pvptricks;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;

/**
 * Auto sprint: gdy idziesz do przodu i gra pozwoliłaby ci sprintować (głód, brak ślepoty, nie kucasz,
 * nie jesz, nie wchodzisz w ścianę), mod włącza sprint jak trzymany Ctrl. Gra sama go wyłącza, gdy
 * warunki przestają być spełnione, więc trafienie, kucnięcie czy ściana działają jak zwykle.
 */
public final class AutoSprint {
	private AutoSprint() {
	}

	/** Koniec ticka: sprint wejdzie do pakietu ruchu w następnym ticku, jak po wciśnięciu Ctrl. */
	public static void tick(Minecraft client) {
		LocalPlayer p = client.player;
		if (!PvpTricksMod.config.autoSprint || p == null || Freecam.active() || p.isSprinting()) return;
		if (!p.input.hasForwardImpulse() || p.input.keyPresses.backward()) return;
		boolean food = p.getFoodData().getFoodLevel() > 6 || p.getAbilities().mayfly;
		if (!food || p.hasEffect(net.minecraft.world.effect.MobEffects.BLINDNESS) || p.isShiftKeyDown()
				|| p.isUsingItem() || p.horizontalCollision || p.isPassenger() || p.isFallFlying()
				|| p.isInWater() && !p.isUnderWater()) {
			return;
		}
		p.setSprinting(true);
	}
}
