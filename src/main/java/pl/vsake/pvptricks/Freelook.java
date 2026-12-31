package pl.vsake.pvptricks;

import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;

/**
 * Freelook: kamera krąży wokół gracza, a on dalej patrzy i biegnie w swoją stronę (WASD działa
 * względem niego, nie kamery). Mysz obraca tylko kamerę, więc serwer nie widzi jej ruchu.
 * Postać obracają wtedy tylko moduły, które celują same (wsparcie celowania, Bridge assist).
 */
public final class Freelook {
	/** Krótsze wciśnięcie to kliknięcie, dłuższe to przytrzymanie. */
	private static final long CLICK_NANOS = 250_000_000L;

	private static KeyMapping key;
	private static boolean active;
	/** Klawisz, który włączył kamerę, jest jeszcze wciśnięty. */
	private static boolean held;
	private static boolean wasDown;
	private static long pressedAt;
	private static float yaw;
	private static float pitch;
	private static CameraType previous = CameraType.FIRST_PERSON;

	private Freelook() {
	}

	public static void init(KeyMapping freelookKey) {
		key = freelookKey;
	}

	public static boolean active() {
		return active;
	}

	/** Raz na klatkę, zanim ruch myszy trafi do gracza: pierwszy ruch po wciśnięciu obraca już kamerę. */
	public static void update(Minecraft client) {
		if (key != null) update(client, System.nanoTime());
	}

	private static void update(Minecraft client, long now) {
		boolean clicked = false;
		while (key.consumeClick()) clicked = true;
		boolean down = key.isDown();
		// Trzymany klawisz powtarza kliknięcia, liczy się tylko pierwsze.
		boolean pressed = clicked && !wasDown;
		wasDown = down;
		if (client.player == null || client.level == null || !client.player.isAlive()
				|| client.getCameraEntity() != client.player || Freecam.active()) {
			stop(client);
			return;
		}
		if (pressed && active) {
			stop(client);
			return;
		}
		if (pressed) start(client, now);
		if (active && held && !down) {
			held = false;
			boolean click = now - pressedAt < CLICK_NANOS;
			Config.LookKey mode = PvpTricksMod.config.freelookKey;
			if (mode == Config.LookKey.HOLD || mode == Config.LookKey.BOTH && !click) stop(client);
		}
	}

	private static void start(Minecraft client, long now) {
		active = held = true;
		pressedAt = now;
		yaw = client.player.getYRot();
		pitch = client.player.getXRot();
		previous = client.options.getCameraType();
		client.options.setCameraType(CameraType.THIRD_PERSON_BACK);
	}

	public static void stop(Minecraft client) {
		if (!active) return;
		active = held = false;
		client.options.setCameraType(previous);
	}

	/** Z myszy, zamiast obracać gracza. Ta sama czułość co Entity.turn. */
	public static void look(double dx, double dy) {
		yaw += (float) dx * 0.15f;
		pitch = Mth.clamp(pitch + (float) dy * 0.15f, -90f, 90f);
	}

	public static float yaw() {
		return yaw;
	}

	public static float pitch() {
		return pitch;
	}
}
