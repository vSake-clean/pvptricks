package pl.vsake.pvptricks;

/**
 * Symulacja ruchu gracza tick po ticku, te same wzory co LivingEntity.tickMovement/travelMidAir
 * w 1.21.11 (zwykłe bloki, bez wody, efektów i schodów). Bez zależności od klas gry.
 */
public final class JumpSim {
	public interface Blocks {
		boolean solid(int x, int y, int z);
	}

	private static final double HALF = 0.3;
	private static final double HEIGHT = 1.8;
	private static final double EPS = 1.0e-7;
	private static final float RAD = (float) (Math.PI / 180.0);

	public double x, y, z;
	public double vx, vy, vz;
	public boolean onGround;
	public int jumpCooldown;
	/** Ustawiane, gdy ruch w poziomie albo w górę trafił w blok. */
	public boolean bumped;

	public JumpSim copy() {
		JumpSim s = new JumpSim();
		s.x = x; s.y = y; s.z = z;
		s.vx = vx; s.vy = vy; s.vz = vz;
		s.onGround = onGround;
		s.jumpCooldown = jumpCooldown;
		s.bumped = bumped;
		return s;
	}

	/**
	 * @param strafe +1 = w lewo (klawisz A), -1 = w prawo (D)
	 */
	public void step(Blocks world, float yaw, boolean forward, int strafe, boolean jump, boolean sprint) {
		if (jumpCooldown > 0) jumpCooldown--;
		if (vx * vx + vz * vz < 9.0e-6) {
			vx = 0.0;
			vz = 0.0;
		}
		if (Math.abs(vy) < 0.003) vy = 0.0;

		// KeyboardInput + ClientPlayerEntity.applyMovementSpeedFactors + LivingEntity (drugie 0.98)
		float ix = strafe;
		float iz = forward ? 1f : 0f;
		float len = (float) Math.sqrt(ix * ix + iz * iz);
		if (len > 0f) {
			ix /= len;
			iz /= len;
			float ax = Math.abs(ix), az = Math.abs(iz);
			float h = az > ax ? ax / az : az / ax;
			float scaled = Math.min(0.98f * (float) Math.sqrt(1f + h * h), 1f);
			ix *= scaled * 0.98f;
			iz *= scaled * 0.98f;
		}
		sprint &= forward;

		float sin = (float) Math.sin(yaw * RAD);
		float cos = (float) Math.cos(yaw * RAD);
		if (jump) {
			if (onGround && jumpCooldown == 0) {
				vy = Math.max(0.42f, vy);
				if (sprint) {
					vx += -sin * 0.2;
					vz += cos * 0.2;
				}
				jumpCooldown = 10;
			}
		} else {
			jumpCooldown = 0;
		}

		float slip = onGround ? 0.6f : 1.0f;
		float friction = slip * 0.91f;
		float speed = onGround
				? (sprint ? 0.13f : 0.1f) * (0.21600002f / (slip * slip * slip))
				: (sprint ? 0.025999999f : 0.02f);
		double lenSq = ix * ix + iz * iz;
		if (lenSq >= 1.0e-7) {
			double mx = ix, mz = iz;
			if (lenSq > 1.0) {
				double l = Math.sqrt(lenSq);
				mx /= l;
				mz /= l;
			}
			mx *= speed;
			mz *= speed;
			vx += mx * cos - mz * sin;
			vz += mz * cos + mx * sin;
		}

		move(world);

		vy = (vy - 0.08) * 0.98f;
		vx *= friction;
		vz *= friction;
	}

	private void move(Blocks world) {
		// Najpierw pion, potem dłuższa z osi poziomych - jak Entity.adjustMovementForCollisions.
		boolean landed = false;
		if (vy != 0.0) {
			double ny = y + vy;
			if (vy < 0.0) {
				int top = (int) Math.floor(y + EPS);
				int bottom = (int) Math.floor(ny);
				for (int cy = top - 1; cy >= bottom && !landed; cy--) {
					if (anySolid(world, x, z, cy)) {
						ny = cy + 1;
						landed = true;
					}
				}
			} else if (hits(world, x, ny, z)) {
				bumped = true;
				ny = y;
			}
			y = ny;
		}
		if (landed) vy = 0.0;
		onGround = landed;

		boolean xFirst = Math.abs(vx) >= Math.abs(vz);
		for (int pass = 0; pass < 2; pass++) {
			boolean doX = (pass == 0) == xFirst;
			double nx = doX ? x + vx : x;
			double nz = doX ? z : z + vz;
			if (hits(world, nx, y, nz)) {
				bumped = true;
				if (doX) vx = 0.0; else vz = 0.0;
			} else {
				x = nx;
				z = nz;
			}
		}
	}

	/** Czy pod graczem (na obecnej pozycji) jest blok, na którym stoi. */
	public boolean groundBelow(Blocks world) {
		return anySolid(world, x, z, (int) Math.floor(y + EPS) - 1);
	}

	private static boolean anySolid(Blocks world, double x, double z, int cy) {
		int x0 = (int) Math.floor(x - HALF + EPS), x1 = (int) Math.floor(x + HALF - EPS);
		int z0 = (int) Math.floor(z - HALF + EPS), z1 = (int) Math.floor(z + HALF - EPS);
		for (int cx = x0; cx <= x1; cx++) {
			for (int cz = z0; cz <= z1; cz++) {
				if (world.solid(cx, cy, cz)) return true;
			}
		}
		return false;
	}

	private static boolean hits(Blocks world, double x, double y, double z) {
		int y0 = (int) Math.floor(y + EPS), y1 = (int) Math.floor(y + HEIGHT - EPS);
		for (int cy = y0; cy <= y1; cy++) {
			if (anySolid(world, x, z, cy)) return true;
		}
		return false;
	}
}
