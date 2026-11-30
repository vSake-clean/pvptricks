package pl.vsake.pvptricks;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.phys.AABB;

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
	public static void startTick(Minecraft client) {
		if (pressed) release(client);
		LocalPlayer player = client.player;
		Config cfg = PvpTricksMod.config;
		if (!cfg.edgeJump || player == null || client.level == null || client.gui.screen() != null) return;
		if (!player.onGround() || player.isShiftKeyDown() || player.isPassenger() || player.isInWater()
				|| player.isInLava() || player.onClimbable() || player.getAbilities().flying || player.isFallFlying()
				|| Easy360.active()) {
			return;
		}
		Options options = client.options;
		if (options.keyJump.isDown()) return;
		boolean moving = options.keyUp.isDown() || options.keyDown.isDown()
				|| options.keyLeft.isDown() || options.keyRight.isDown();
		if (!moving || (cfg.edgeJumpSprintOnly && !player.isSprinting())) return;

		// Gra uznaje gracza za stojącego, ale pod obecną pozycją nie ma już ziemi: to ten tick.
		AABB box = player.getBoundingBox();
		if (!client.level.noCollision(player, box.move(0.0, -0.08, 0.0))) return;
		if (!client.level.noCollision(player, box.expandTowards(0.0, -MIN_DROP, 0.0))) return;
		options.keyJump.setDown(true);
		pressed = true;
	}

	/** Koniec ticka: skok już poszedł, klawisz wraca do tego, co gracz trzyma naprawdę. */
	public static void endTick(Minecraft client) {
		if (pressed) release(client);
	}

	private static void release(Minecraft client) {
		pressed = false;
		client.options.keyJump.setDown(false);
		KeyMapping.setAll();
	}

	public static void reset() {
		pressed = false;
	}
}
