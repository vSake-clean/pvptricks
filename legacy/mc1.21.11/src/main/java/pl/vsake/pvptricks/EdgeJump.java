package pl.vsake.pvptricks;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.option.GameOptions;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.util.math.Box;

/**
 * Skok w ostatnim ticku: gdy gracz zbiega z krawędzi, mod wciska skok dokładnie w ticku, w którym
 * stopy są już za krawędzią, a gra jeszcze liczy go jako stojącego (pion sprawdza się przed ruchem
 * w poziomie, więc pierwszy tick za krawędzią to ostatnia chwila na skok). Daje najdłuższy możliwy skok.
 */
public final class EdgeJump {
	/** Spadek mniejszy niż tyle (schody, płyty) nie jest krawędzią. */
	private static final double MIN_DROP = 0.6;

	private static boolean pressed;

	private EdgeJump() {
	}

	/** Początek ticka klienta: zanim gra odczyta klawisze, z których policzy ruch. */
	public static void startTick(MinecraftClient client) {
		if (pressed) release(client);
		ClientPlayerEntity player = client.player;
		Config cfg = PvpTricksMod.config;
		if (!cfg.edgeJump || player == null || client.world == null || client.currentScreen != null) return;
		if (!player.isOnGround() || player.isSneaking() || player.hasVehicle() || player.isTouchingWater()
				|| player.isInLava() || player.isClimbing() || player.getAbilities().flying || player.isGliding()
				|| Easy360.active()) {
			return;
		}
		GameOptions options = client.options;
		if (options.jumpKey.isPressed()) return;
		boolean moving = options.forwardKey.isPressed() || options.backKey.isPressed()
				|| options.leftKey.isPressed() || options.rightKey.isPressed();
		if (!moving || (cfg.edgeJumpSprintOnly && !player.isSprinting())) return;

		// Gra uznaje gracza za stojącego, ale pod obecną pozycją nie ma już ziemi: to ten tick.
		Box box = player.getBoundingBox();
		if (!client.world.isSpaceEmpty(player, box.offset(0.0, -0.08, 0.0))) return;
		if (!client.world.isSpaceEmpty(player, box.stretch(0.0, -MIN_DROP, 0.0))) return;
		options.jumpKey.setPressed(true);
		pressed = true;
	}

	/** Koniec ticka: skok już poszedł, klawisz wraca do tego, co gracz trzyma naprawdę. */
	public static void endTick(MinecraftClient client) {
		if (pressed) release(client);
	}

	private static void release(MinecraftClient client) {
		pressed = false;
		client.options.jumpKey.setPressed(false);
		KeyBinding.updatePressedStates();
	}

	public static void reset() {
		pressed = false;
	}
}
