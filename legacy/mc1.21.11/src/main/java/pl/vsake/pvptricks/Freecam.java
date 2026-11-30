package pl.vsake.pvptricks;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.GameOptions;
import net.minecraft.client.option.Perspective;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

/**
 * Freecam: kamera odczepia się od gracza i lata swobodnie (WASD, spacja w górę, Shift w dół, Ctrl
 * szybciej). Gracz stoi w miejscu i nic nie robi: ruch, atak i użycie nie trafiają do gry. Widok jest
 * w trzeciej osobie, żeby było widać własną postać; po wyłączeniu wraca poprzedni.
 */
public final class Freecam {
	private static boolean active;
	private static Vec3d pos = Vec3d.ZERO;
	private static Vec3d lastPos = Vec3d.ZERO;
	private static float yaw;
	private static float pitch;
	private static Perspective previous = Perspective.FIRST_PERSON;

	private Freecam() {
	}

	public static boolean active() {
		return active;
	}

	public static void toggle(MinecraftClient client) {
		if (active) {
			stop(client);
		} else if (client.player != null) {
			active = true;
			pos = lastPos = client.gameRenderer.getCamera().getCameraPos();
			yaw = client.player.getYaw();
			pitch = client.player.getPitch();
			previous = client.options.getPerspective();
			client.options.setPerspective(Perspective.THIRD_PERSON_BACK);
		}
		Text name = Text.translatable("pvptricks.name.freecam");
		if (client.player != null) {
			client.player.sendMessage(active ? Text.translatable("pvptricks.msg.on", name).formatted(Formatting.GREEN)
					: Text.translatable("pvptricks.msg.off", name).formatted(Formatting.GRAY), true);
		}
	}

	public static void stop(MinecraftClient client) {
		if (!active) return;
		active = false;
		client.options.setPerspective(previous);
	}

	/** Początek ticka: atak i użycie nie idą do gry, póki kamera lata. */
	public static void startTick(MinecraftClient client) {
		if (!active) return;
		if (client.player == null || !client.player.isAlive()) {
			stop(client);
			return;
		}
		GameOptions o = client.options;
		while (o.attackKey.wasPressed()) {
		}
		while (o.useKey.wasPressed()) {
		}
		o.attackKey.setPressed(false);
		o.useKey.setPressed(false);
	}

	/** Koniec ticka: ruch kamery z klawiszy (gracz dostaje puste wejście w KeyboardInputMixin). */
	public static void tick(MinecraftClient client) {
		if (!active) return;
		lastPos = pos;
		if (client.currentScreen != null) return;
		GameOptions o = client.options;
		double forward = (o.forwardKey.isPressed() ? 1 : 0) - (o.backKey.isPressed() ? 1 : 0);
		double strafe = (o.leftKey.isPressed() ? 1 : 0) - (o.rightKey.isPressed() ? 1 : 0);
		double up = (o.jumpKey.isPressed() ? 1 : 0) - (o.sneakKey.isPressed() ? 1 : 0);
		double speed = PvpTricksMod.config.freecamSpeed / 10.0 * (o.sprintKey.isPressed() ? 2.5 : 1.0);
		float rad = yaw * MathHelper.RADIANS_PER_DEGREE;
		double sin = MathHelper.sin(rad);
		double cos = MathHelper.cos(rad);
		Vec3d move = new Vec3d(-sin * forward + cos * strafe, up, cos * forward + sin * strafe);
		if (move.lengthSquared() > 1e-6) pos = pos.add(move.normalize().multiply(speed));
	}

	/** Z myszy, zamiast obracać gracza. Ta sama czułość co Entity.changeLookDirection. */
	public static void look(double dx, double dy) {
		yaw += (float) dx * 0.15f;
		pitch = MathHelper.clamp(pitch + (float) dy * 0.15f, -90f, 90f);
	}

	public static Vec3d pos(float tickProgress) {
		return lastPos.lerp(pos, tickProgress);
	}

	public static float yaw() {
		return yaw;
	}

	public static float pitch() {
		return pitch;
	}

	public static void reset(MinecraftClient client) {
		stop(client);
	}
}
