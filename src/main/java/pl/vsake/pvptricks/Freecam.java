package pl.vsake.pvptricks;

import net.minecraft.ChatFormatting;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/**
 * Freecam: kamera odczepia się od gracza i lata swobodnie (WASD, spacja w górę, Shift w dół, Ctrl
 * szybciej). Gracz stoi w miejscu i nic nie robi: ruch, atak i użycie nie trafiają do gry. Widok jest
 * w trzeciej osobie, żeby było widać własną postać; po wyłączeniu wraca poprzedni.
 */
public final class Freecam {
	private static boolean active;
	private static Vec3 pos = Vec3.ZERO;
	private static Vec3 lastPos = Vec3.ZERO;
	private static float yaw;
	private static float pitch;
	private static CameraType previous = CameraType.FIRST_PERSON;

	private Freecam() {
	}

	public static boolean active() {
		return active;
	}

	public static void toggle(Minecraft client) {
		if (active) {
			stop(client);
		} else if (client.player != null) {
			// Najpierw wraca zwykły widok, żeby freecam nie zapamiętał kamery freelooka.
			Freelook.stop(client);
			active = true;
			pos = lastPos = client.gameRenderer.mainCamera().position();
			yaw = client.player.getYRot();
			pitch = client.player.getXRot();
			previous = client.options.getCameraType();
			client.options.setCameraType(CameraType.THIRD_PERSON_BACK);
		}
		Component name = Component.translatable("pvptricks.name.freecam");
		if (client.player != null) {
			client.player.sendOverlayMessage(active ? Component.translatable("pvptricks.msg.on", name).withStyle(ChatFormatting.GREEN)
					: Component.translatable("pvptricks.msg.off", name).withStyle(ChatFormatting.GRAY));
		}
	}

	public static void stop(Minecraft client) {
		if (!active) return;
		active = false;
		client.options.setCameraType(previous);
	}

	/** Początek ticka: atak i użycie nie idą do gry, póki kamera lata. */
	public static void startTick(Minecraft client) {
		if (!active) return;
		if (client.player == null || !client.player.isAlive()) {
			stop(client);
			return;
		}
		Options o = client.options;
		while (o.keyAttack.consumeClick()) {
		}
		while (o.keyUse.consumeClick()) {
		}
		o.keyAttack.setDown(false);
		o.keyUse.setDown(false);
	}

	/** Koniec ticka: ruch kamery z klawiszy (gracz dostaje puste wejście w KeyboardInputMixin). */
	public static void tick(Minecraft client) {
		if (!active) return;
		lastPos = pos;
		if (client.gui.screen() != null) return;
		Options o = client.options;
		double forward = (o.keyUp.isDown() ? 1 : 0) - (o.keyDown.isDown() ? 1 : 0);
		double strafe = (o.keyLeft.isDown() ? 1 : 0) - (o.keyRight.isDown() ? 1 : 0);
		double up = (o.keyJump.isDown() ? 1 : 0) - (o.keyShift.isDown() ? 1 : 0);
		double speed = PvpTricksMod.config.freecamSpeed / 10.0 * (o.keySprint.isDown() ? 2.5 : 1.0);
		float rad = yaw * Mth.DEG_TO_RAD;
		double sin = Mth.sin(rad);
		double cos = Mth.cos(rad);
		Vec3 move = new Vec3(-sin * forward + cos * strafe, up, cos * forward + sin * strafe);
		if (move.lengthSqr() > 1e-6) pos = pos.add(move.normalize().scale(speed));
	}

	/** Z myszy, zamiast obracać gracza. Ta sama czułość co Entity.changeLookDirection. */
	public static void look(double dx, double dy) {
		yaw += (float) dx * 0.15f;
		pitch = Mth.clamp(pitch + (float) dy * 0.15f, -90f, 90f);
	}

	public static Vec3 pos(float tickProgress) {
		return lastPos.lerp(pos, tickProgress);
	}

	public static float yaw() {
		return yaw;
	}

	public static float pitch() {
		return pitch;
	}

	public static void reset(Minecraft client) {
		stop(client);
	}
}
