package pl.vsake.pvptricks;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;

/**
 * Auto sprint: gdy idziesz do przodu i gra pozwoliłaby ci sprintować (głód, brak ślepoty, nie kucasz,
 * nie jesz, nie wchodzisz w ścianę), mod włącza sprint jak trzymany Ctrl. Gra sama go wyłącza, gdy
 * warunki przestają być spełnione, więc trafienie, kucnięcie czy ściana działają jak zwykle.
 */
public final class AutoSprint {
	private AutoSprint() {
	}

	/** Koniec ticka: sprint wejdzie do pakietu ruchu w następnym ticku, jak po wciśnięciu Ctrl. */
	public static void tick(MinecraftClient client) {
		ClientPlayerEntity p = client.player;
		if (!PvpTricksMod.config.autoSprint || p == null || Freecam.active() || p.isSprinting()) return;
		if (!p.input.hasForwardMovement() || p.input.playerInput.backward()) return;
		boolean food = p.getHungerManager().getFoodLevel() > 6 || p.getAbilities().allowFlying;
		if (!food || p.hasStatusEffect(net.minecraft.entity.effect.StatusEffects.BLINDNESS) || p.isSneaking()
				|| p.isUsingItem() || p.horizontalCollision || p.hasVehicle() || p.isGliding()
				|| p.isTouchingWater() && !p.isSubmergedInWater()) {
			return;
		}
		p.setSprinting(true);
	}
}
