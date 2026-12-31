package pl.vsake.pvptricks;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;

/**
 * Podgląd "jakbym robił to sam": techniki dzieją się w jednym ticku, a tutaj powstaje ich obraz -
 * kamera przelatuje na kąt wysłany serwerowi i wraca, a ręka i hotbar przez chwilę pokazują
 * przedmiot, na który mod przeskoczył. Liczone co klatkę z Camera.update.
 */
public final class Visuals {
	private static final double IN_TICKS = 2.0;
	private static final double OUT_TICKS = 4.0;
	/** Tyle ticków ręka i hotbar pokazują podmieniony slot. */
	private static final int SLOT_TICKS = 6;

	private static long ticks;
	private static double now;

	private static boolean flickActive;
	private static boolean flickFresh;
	private static double flickStart;
	private static double flickHold;
	private static float flickYaw;
	private static float flickPitch;

	private static float cameraYaw;
	private static float cameraPitch;

	/** Zmiana yaw ustawiona w tym ticku przez Easy 360 - kamera dochodzi do niej płynnie w ciągu ticka. */
	private static float turnStep;

	private static int shownSlot = -1;
	private static long shownUntil;

	private Visuals() {
	}

	public static void tick() {
		ticks++;
	}

	/** Kamera przelatuje o podany kąt, zostaje tam i wraca. Celowanie i ruch się nie zmieniają. */
	public static void flick(float yawOffset, float pitchOffset, int holdTicks) {
		if (yawOffset == 0f && pitchOffset == 0f) return;
		flickYaw = yawOffset;
		flickPitch = pitchOffset;
		flickHold = holdTicks;
		flickActive = true;
		flickFresh = true;
	}

	public static void flick(float yawOffset) {
		flick(yawOffset, 0f, 2);
	}

	public static void turnStep(float delta) {
		turnStep = delta;
	}

	/** Ręka i hotbar przez chwilę pokazują ten slot, choć naprawdę wybrany jest już poprzedni. */
	public static void showSlot(int slot) {
		shownSlot = slot;
		shownUntil = ticks + SLOT_TICKS;
	}

	public static int displayedSlot(int real) {
		return shownSlot >= 0 && ticks < shownUntil ? shownSlot : real;
	}

	public static ItemStack displayedStack(LocalPlayer player, ItemStack real) {
		if (shownSlot < 0 || ticks >= shownUntil) return real;
		return player.getInventory().getItem(shownSlot);
	}

	public static void reset() {
		flickActive = false;
		cameraYaw = cameraPitch = 0f;
		turnStep = 0f;
		shownSlot = -1;
	}

	/** Z Camera.update, przed odczytaniem obrotu gracza. */
	public static void frame(Entity focused, float tickProgress) {
		cameraYaw = cameraPitch = 0f;
		LocalPlayer player = Minecraft.getInstance().player;
		if (player == null || focused != player) return;
		now = Math.max(now, ticks + tickProgress);

		if (turnStep != 0f) cameraYaw -= turnStep * (1f - Math.clamp(tickProgress, 0f, 1f));

		if (flickActive) {
			if (flickFresh) {
				flickFresh = false;
				flickStart = now;
			}
			double age = now - flickStart;
			double amount;
			if (age < IN_TICKS) {
				amount = smooth(age / IN_TICKS);
			} else if (age < IN_TICKS + flickHold) {
				amount = 1.0;
			} else {
				double t = (age - IN_TICKS - flickHold) / OUT_TICKS;
				if (t >= 1.0) {
					flickActive = false;
					amount = 0.0;
				} else {
					amount = 1.0 - smooth(t);
				}
			}
			cameraYaw += (float) (flickYaw * amount);
			cameraPitch += (float) (flickPitch * amount);
		}
	}

	private static double smooth(double t) {
		return t * t * (3.0 - 2.0 * t);
	}

	public static float cameraYaw(float yaw) {
		return Freelook.active() ? Freelook.yaw() : yaw + cameraYaw;
	}

	public static float cameraPitch(float pitch) {
		if (Freelook.active()) return Freelook.pitch();
		return cameraPitch == 0f ? pitch : Math.clamp(pitch + cameraPitch, -90f, 90f);
	}
}
