package pl.vsake.pvptricks;

import java.util.Locale;

/**
 * Symulacja samego ruchu wsparcia celowania (bez gry): klatka po klatce, w krokach myszy.
 * Sprawdza, że ruch to zawsze całe kroki, nie przestrzeliwuje celu o więcej niż pół kroku,
 * nie zależy od liczby klatek, a przy "tylko gdy ruszam myszą" i nieruchomej myszy jest zerowy.
 *
 * <pre>
 * ./gradlew compileJava --offline -q
 * CP="build/classes/java/main:$(sed -n 2p build/loom-cache/argFiles/runClientGameTest)"
 * mkdir -p /tmp/aimtest/pl/vsake/pvptricks && cp tools/AimHarness.java /tmp/aimtest/pl/vsake/pvptricks/
 * javac -d /tmp/aimtest/out -cp "$CP" /tmp/aimtest/pl/vsake/pvptricks/AimHarness.java
 * java -Xmx200m -cp "/tmp/aimtest/out:$CP" pl.vsake.pvptricks.AimHarness
 * </pre>
 */
public final class AimHarness {
	static int failures;

	public static void main(String[] args) {
		double step = 0.15; // czułość 50%
		int[] fpsList = {30, 60, 144, 300};
		System.out.println("tryb siła fps needMouse | czas do celu [s], kroki, maks. przestrzał [kroki], maks. prędkość [°/s]");
		for (boolean lock : new boolean[] {false, true}) {
			for (int strengthPct : new int[] {1, 10, 30, 60, 100}) {
				for (int fps : fpsList) {
					run(lock, strengthPct / 100.0, fps, step, false, 0.0, 25.0, -8.0);
				}
			}
		}
		// Tylko z ruchem myszy: mysz stoi -> zero; mysz rusza się 300 kroków/s -> najwyżej wielokrotność.
		for (boolean lock : new boolean[] {false, true}) {
			for (int strengthPct : new int[] {1, 30, 100}) {
				run(lock, strengthPct / 100.0, 144, step, true, 0.0, 25.0, -8.0);
				run(lock, strengthPct / 100.0, 144, step, true, 300.0, 25.0, -8.0);
			}
		}
		// Cel dokładnie pod celownikiem i cel pół kroku obok: nic się nie rusza.
		AimAssist.reset();
		AimAssist.advance(0.3, -0.4, 1.0 / 60, step, true, 0.5, false, 0, 1.0, 1.0);
		check("mniej niż pół kroku od celu: bez ruchu", AimAssist.lastStepX == 0 && AimAssist.lastStepY == 0);
		System.out.println(failures == 0 ? "RESULT: ALL PASSED" : "RESULT: " + failures + " FAILED");
		if (failures > 0) System.exit(1);
	}

	static void run(boolean lock, double strength, int fps, double step, boolean needMouse, double mouseSpeed, double yawDeg, double pitchDeg) {
		AimAssist.reset();
		double dt = 1.0 / fps;
		double errX = yawDeg / step, errY = pitchDeg / step; // w krokach
		double startX = errX, startY = errY;
		int frames = (int) (12.0 * fps);
		long total = 0;
		double overshoot = 0.0, maxSpeed = 0.0, reached = -1.0;
		double limitGain = lock ? 1.0 + 4.0 * strength : 0.4 + 1.6 * strength;
		boolean instant = lock && strength >= 0.999;
		for (int i = 0; i < frames; i++) {
			double time = i * dt;
			double pace = instant ? 1.0 : 1.0 + 0.25 * Math.sin(time * 3.3);
			AimAssist.advance(errX, errY, dt, step, lock, strength, needMouse, mouseSpeed, time, pace);
			int sx = AimAssist.lastStepX, sy = AimAssist.lastStepY;
			errX -= sx;
			errY -= sy;
			total += Math.abs(sx) + Math.abs(sy);
			maxSpeed = Math.max(maxSpeed, Math.hypot(sx, sy) * step / dt);
			if (Math.signum(errX) != Math.signum(startX) && errX != 0) overshoot = Math.max(overshoot, Math.abs(errX));
			if (Math.signum(errY) != Math.signum(startY) && errY != 0) overshoot = Math.max(overshoot, Math.abs(errY));
			if (reached < 0 && Math.abs(errX) < 0.5 && Math.abs(errY) < 0.5) reached = time + dt;
		}
		String name = String.format(Locale.ROOT, "%s %3.0f%% %3dfps %s", lock ? "LOCK  " : "ASSIST", strength * 100, fps,
				needMouse ? "mysz " + (int) mouseSpeed + "/s" : "-");
		System.out.println(String.format(Locale.ROOT, "%s | %6.2f s, %4d kroków, przestrzał %.2f, maks. %.0f°/s, zostało %.1f x %.1f",
				name, reached, total, overshoot, maxSpeed, errX, errY));
		check(name + ": bez przestrzelenia ponad pół kroku", overshoot <= 0.5 + 1e-9);
		if (needMouse && mouseSpeed == 0.0) {
			check(name + ": mysz stoi, więc zero kroków", total == 0);
		} else if (needMouse) {
			// Suma kroków nie większa niż dozwolona wielokrotność ruchu myszy (plus po kroku reszty na oś).
			check(name + ": najwyżej wielokrotność ruchu myszy", total <= mouseSpeed * 12.0 * limitGain * Math.sqrt(2) + 2);
			check(name + ": dochodzi do celu", reached > 0 || (!lock && strength < 0.05 && Math.abs(errX) < Math.abs(startX) * 0.3));
		} else {
			// Najsłabsza pomoc (1%) z założenia ledwo ciągnie: ma się zbliżać, nie musi dojść w 12 s.
			check(name + ": dochodzi do celu", reached > 0 || (!lock && strength < 0.05 && Math.abs(errX) < Math.abs(startX) * 0.3));
			double cap = instant ? Double.MAX_VALUE : (lock ? 200.0 + 1800.0 * strength : 30.0 + 570.0 * strength);
			// Jedna klatka może oddać resztę (do kroku na oś) ponad limit prędkości.
			check(name + ": w limicie prędkości", maxSpeed <= cap + Math.sqrt(2) * step / dt + 1e-6);
		}
	}

	static void check(String what, boolean ok) {
		if (!ok) {
			failures++;
			System.out.println("  FAIL  " + what);
		}
	}
}
