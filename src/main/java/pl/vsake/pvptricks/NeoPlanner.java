package pl.vsake.pvptricks;

import java.util.Random;

/**
 * Szuka sekwencji wejść (yaw, strafe, skok tick po ticku), która z bieżącej pozycji okrąża
 * ścianę stojącą na drodze (1-3 bloki długości) i ląduje na bloku tuż za nią - parkourowy skok
 * "360"/neo z krótkiego rozbiegu. Losuje parametry toru, a obiecujące poprawia małymi zmianami
 * (wspinaczka po ocenie "jak blisko było"), każdy wariant sprawdzając w {@link JumpSim}.
 */
public final class NeoPlanner {
	public static final int MAX_TICKS = 48;
	private static final int BRAKE_TICKS = 10;
	private static final int CLIMB_STEPS = 260;
	/** Udany tor dostaje tę wartość plus celność (od -2 do 0); nieudane mają wynik ujemny. */
	private static final double SUCCESS = 10.0;

	public static final class Plan {
		public final float[] yaw = new float[MAX_TICKS];
		public final byte[] strafe = new byte[MAX_TICKS];
		public final boolean[] jump = new boolean[MAX_TICKS];
		/** Pozycja po każdym ticku według symulacji. */
		public final double[] x = new double[MAX_TICKS];
		public final double[] y = new double[MAX_TICKS];
		public final double[] z = new double[MAX_TICKS];
		public int ticks;
		public double score;
		/** +1 = okrążenie lewą stroną, -1 = prawą. */
		public int side;
	}

	/** Parametry toru: obrót startowy, dwa tempa skrętu, tick zmiany, dwa strafe, tick skoku, liczba skoków. */
	private static final int YAW0 = 0, TURN_A = 1, TURN_B = 2, SWITCH = 3, STRAFE_A = 4, STRAFE_B = 5, JUMP = 6, JUMPS = 7;
	private static final double[] STEP = {8.0, 3.0, 4.0, 2.0, 0.7, 0.7, 1.5, 0.0};

	private record Task(JumpSim.Blocks world, JumpSim start, float forward, double dirX, double dirZ,
			double wallX, double wallZ, double landY) {
	}

	private NeoPlanner() {
	}

	/**
	 * @param start    stan gracza (stoi na ziemi)
	 * @param forward  yaw kierunku skoku (wielokrotność 90)
	 * @param wallX    środek ostatniego bloku omijanej ściany
	 * @param landY    wysokość, na której gracz ma wylądować (wierzch bloku za ścianą)
	 * @param side     +1 lewa, -1 prawa, 0 obie
	 * @param maxNanos budżet czasu na szukanie
	 */
	public static Plan plan(JumpSim.Blocks world, JumpSim start, float forward, double wallX, double wallZ,
			double landY, int side, long maxNanos, Random random) {
		double rad = Math.toRadians(forward);
		Task task = new Task(world, start, forward, -Math.sin(rad), Math.cos(rad), wallX, wallZ, landY);
		long deadline = System.nanoTime() + maxNanos;
		Plan best = null;
		Plan scratch = new Plan();
		int found = 0;

		while (System.nanoTime() < deadline && found < 12) {
			int s = side != 0 ? side : (random.nextBoolean() ? 1 : -1);
			// Lewa strona: start bokiem/skosem w lewo (yaw mniejszy od kierunku skoku), potem skręt w prawo (yaw rośnie).
			double[] q = {
					-s * (10.0 + random.nextDouble() * 110.0),
					s * (3.0 + random.nextDouble() * 21.0),
					s * (-6.0 + random.nextDouble() * 36.0),
					4 + random.nextInt(21),
					random.nextInt(3) - 1,
					random.nextInt(3) - 1,
					1 + random.nextInt(12),
					random.nextInt(8) == 0 ? 2 : 1,
			};
			double value = simulate(task, q, null);
			// Słabe losowania odrzucamy od razu, żeby czas szedł na te, które prawie się udały.
			if (value < -4.0 && random.nextInt(4) != 0) continue;
			double[] trial = new double[q.length];
			for (int i = 0; i < CLIMB_STEPS && System.nanoTime() < deadline; i++) {
				System.arraycopy(q, 0, trial, 0, q.length);
				for (int k = 0; k < JUMPS; k++) {
					if (random.nextInt(3) == 0) trial[k] += random.nextGaussian() * STEP[k];
				}
				trial[STRAFE_A] = Math.clamp(trial[STRAFE_A], -1.0, 1.0);
				trial[STRAFE_B] = Math.clamp(trial[STRAFE_B], -1.0, 1.0);
				trial[SWITCH] = Math.clamp(trial[SWITCH], 0.0, MAX_TICKS);
				trial[JUMP] = Math.clamp(trial[JUMP], 0.0, 20.0);
				// Strona okrążania nie może się zmienić.
				if (Math.signum(trial[YAW0]) != Math.signum(q[YAW0]) && trial[YAW0] != 0.0) continue;
				double v = simulate(task, trial, null);
				if (v >= value) {
					value = v;
					System.arraycopy(trial, 0, q, 0, q.length);
				}
			}
			if (value < SUCCESS - 5.0) continue;
			found++;
			simulate(task, q, scratch);
			scratch.side = q[YAW0] < 0 ? 1 : -1;
			if (best == null || scratch.score > best.score) {
				Plan swap = best == null ? new Plan() : best;
				best = scratch;
				scratch = swap;
			}
		}
		return best;
	}

	/**
	 * Odgrywa tor w symulacji. Zwraca {@link #SUCCESS} + celność dla udanego, a dla nieudanego
	 * ujemną ocenę tego, jak blisko było (im bliżej zera, tym bliżej lądowania za ścianą).
	 */
	private static double simulate(Task task, double[] q, Plan out) {
		JumpSim p = task.start.copy();
		p.bumped = false;
		float yaw = task.forward + (float) q[YAW0];
		int switchTick = (int) Math.round(q[SWITCH]);
		int strafeA = (int) Math.round(q[STRAFE_A]);
		int strafeB = (int) Math.round(q[STRAFE_B]);
		int jumpTick = (int) Math.round(q[JUMP]);
		int jumps = (int) q[JUMPS];
		double floor = Math.min(task.start.y, task.landY) - 0.6;
		int done = 0;
		int t;
		for (t = 0; t < MAX_TICKS; t++) {
			boolean jump = t >= jumpTick && done < jumps;
			boolean wasGround = p.onGround;
			int strafe = t < switchTick ? strafeA : strafeB;
			if (out != null) {
				out.yaw[t] = yaw;
				out.strafe[t] = (byte) strafe;
				out.jump[t] = jump;
			}
			p.step(task.world, yaw, true, strafe, jump, true);
			if (out != null) {
				out.x[t] = p.x;
				out.y[t] = p.y;
				out.z[t] = p.z;
			}
			if (wasGround && !p.onGround && jump) done++;
			if (p.bumped || p.y < floor) {
				// Ocena: jak daleko od środka bloku do lądowania był gracz, gdy tor się posypał.
				double miss = Math.abs(along(task, p) - 1.0) + Math.abs(lateral(task, p));
				return (p.bumped ? -6.0 : -3.0) - miss;
			}
			if (done == jumps && p.onGround) break;
			yaw += (float) (t < switchTick ? q[TURN_A] : q[TURN_B]);
		}
		if (t >= MAX_TICKS) return -10.0;
		if (out != null) out.ticks = t + 1;
		double along = along(task, p);
		double lateral = lateral(task, p);
		if (Math.abs(p.y - task.landY) > 0.01 || along < 0.8 - 1.0e-6 || Math.abs(lateral) > 0.75) {
			// Wylądował, ale nie tam: przed ścianą, obok bloku albo na złej wysokości.
			return -1.0 + Math.min(along - 0.8, 0.0) - Math.max(Math.abs(lateral) - 0.75, 0.0)
					- Math.abs(p.y - task.landY);
		}

		// Po lądowaniu puszczamy klawisze - gracz nie może ześlizgnąć się z bloku.
		for (int k = 0; k < BRAKE_TICKS; k++) {
			p.step(task.world, yaw, false, 0, false, false);
			if (p.bumped) return -1.0;
		}
		along = along(task, p);
		lateral = lateral(task, p);
		if (!p.onGround || Math.abs(p.y - task.landY) > 0.01 || along < 0.8 || Math.abs(lateral) > 0.75) {
			return -0.5 - Math.max(Math.abs(lateral) - 0.75, 0.0) - Math.max(1.0 - along, 0.0);
		}
		// Im bliżej środka bloku za przeszkodą, tym większy zapas na niedokładność.
		double score = -(lateral * lateral + (along - 1.0) * (along - 1.0));
		if (out != null) out.score = score;
		return SUCCESS + score;
	}

	private static double along(Task task, JumpSim p) {
		return (p.x - task.wallX) * task.dirX + (p.z - task.wallZ) * task.dirZ;
	}

	private static double lateral(Task task, JumpSim p) {
		return (p.x - task.wallX) * -task.dirZ + (p.z - task.wallZ) * task.dirX;
	}
}
