package pl.vsake.pvptricks;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Random;

/**
 * Tekstury kosmicznego nieba liczone raz, w osobnym wątku (bez klas gry, więc da się je też policzyć
 * w zwykłej JVM do podglądu).
 * <ul>
 * <li>Droga Mleczna w układzie galaktycznym (długość x szerokość galaktyczna): R = poświata gwiazd,
 * G = pył (ciemne przerwy), B i A = dwie barwy mgławic. Wartości zapisane jako pierwiastek, shader je
 * podnosi do kwadratu (lepsza precyzja słabych świateł).</li>
 * <li>Powtarzalny szum 2D do planety i zorzy.</li>
 * </ul>
 */
public final class CosmicBake {
	public static final int MW_W = 3072;
	public static final int MW_H = 768;
	/** Szerokość galaktyczna pokryta teksturą (radiany, w obie strony). Shader ma tę samą stałą. */
	public static final float MW_LAT = (float) Math.toRadians(42.0);
	public static final int NOISE = 256;

	private static final float PI = (float) Math.PI;
	private static final float TAU = PI * 2f;

	// Układ gwiazd gry: oś obrotu to lokalne X, słońce stoi w +Y, księżyc w -Y (o północy w zenicie).
	/** Środek galaktyki: wysoko nad horyzontem o północy, z dala od księżyca. */
	public static final float[] GAL_CENTER = normalize(0.35f, -0.80f, 0.48f);
	/** Normalna płaszczyzny galaktyki: pas przecina niebo po skosie. */
	public static final float[] GAL_NORMAL = orthogonal(GAL_CENTER, 1f, 0.2f, -0.3f);
	/** Planeta: ok. 50° od zenitu o północy, daleko od środka galaktyki. */
	public static final float[] PLANET_DIR = normalize(-0.25f, -0.62f, -0.74f);
	/** Oś obrotu planety i pierścieni, pochylona o 25° od kierunku patrzenia. */
	public static final float[] PLANET_AXIS = tilted(PLANET_DIR, (float) Math.toRadians(65.0));
	public static final float PLANET_RADIUS = 0.06f;
	/** Promień kątowy księżyca. */
	public static final float MOON_RADIUS = 0.052f;

	// End: niebo się nie obraca, kierunki w układzie świata.
	/** Czarna dziura: patrząc ze spawnu na wyspę główną (na zachód), ok. 20° nad horyzontem. */
	public static final float[] HOLE_DIR = normalize(-0.93f, 0.36f, 0.12f);
	/** Odległość kamery od dziury w promieniach horyzontu: od niej zależy wielkość dziury na niebie. */
	public static final float HOLE_DISTANCE = 26f;
	/** Normalna dysku akrecyjnego: widziany prawie z boku (9° nad płaszczyzną), lekko przechylony. */
	public static final float[] HOLE_DISK = diskNormal(HOLE_DIR, (float) Math.toRadians(9.0), (float) Math.toRadians(12.0));
	/** Droga Mleczna w Endzie biegnie tuż obok dziury: ugięte światło robi z niej łuk. */
	public static final float[] END_GAL_CENTER = normalize(-0.7f, -0.05f, 0.71f);
	public static final float[] END_GAL_NORMAL = bandNormal(END_GAL_CENTER, HOLE_DIR, 0.3f);
	/** Tło GUI: kamera celuje między jądro galaktyki a pierwszą mgławicę. */
	public static final float[] GUI_TARGET = galactic(0.3f, 0.06f);

	/** Środki mgławic: długość, szerokość galaktyczna, promień kątowy (radiany). */
	private static final float[][] NEBULAE = {
			{0.62f, 0.11f, 0.21f},
			{-1.30f, -0.13f, 0.25f},
			{2.50f, 0.19f, 0.18f},
	};

	private final int[] perm = new int[512];

	private CosmicBake(long seed) {
		int[] p = new int[256];
		for (int i = 0; i < 256; i++) p[i] = i;
		Random random = new Random(seed);
		for (int i = 255; i > 0; i--) {
			int j = random.nextInt(i + 1);
			int t = p[i];
			p[i] = p[j];
			p[j] = t;
		}
		for (int i = 0; i < 512; i++) perm[i] = p[i & 255];
	}

	private static float[] normalize(float x, float y, float z) {
		float l = (float) Math.sqrt(x * x + y * y + z * z);
		return new float[] {x / l, y / l, z / l};
	}

	private static float[] orthogonal(float[] n, float x, float y, float z) {
		float d = n[0] * x + n[1] * y + n[2] * z;
		return normalize(x - n[0] * d, y - n[1] * d, z - n[2] * d);
	}

	private static float[] cross(float[] a, float[] b) {
		return normalize(a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0]);
	}

	/** Kierunek w układzie gwiazd z długości i szerokości galaktycznej (jak w shaderze). */
	private static float[] galactic(float lon, float lat) {
		float[] e = cross(GAL_NORMAL, GAL_CENTER);
		float cl = (float) Math.cos(lat), sl = (float) Math.sin(lat), co = (float) Math.cos(lon), so = (float) Math.sin(lon);
		float[] d = new float[3];
		for (int i = 0; i < 3; i++) d[i] = cl * (co * GAL_CENTER[i] + so * e[i]) + sl * GAL_NORMAL[i];
		return normalize(d[0], d[1], d[2]);
	}

	/** Normalna pasa przez center, który mija kierunek h o ok. offset * 40°. */
	private static float[] bandNormal(float[] center, float[] h, float offset) {
		float[] n = cross(center, h);
		return orthogonal(center, n[0] + h[0] * offset, n[1] + h[1] * offset, n[2] + h[2] * offset);
	}

	/** Normalna dysku: "w górę" względem kierunku dziury, obrócona o roll wokół niego i pochylona o tilt do kamery. */
	private static float[] diskNormal(float[] h, float tilt, float roll) {
		float[] up = orthogonal(h, 0f, 1f, 0f);
		float[] side = cross(h, up);
		float cr = (float) Math.cos(roll), sr = (float) Math.sin(roll);
		float ct = (float) Math.cos(tilt), st = (float) Math.sin(tilt);
		float[] n = new float[3];
		for (int i = 0; i < 3; i++) n[i] = (up[i] * cr + side[i] * sr) * ct - h[i] * st;
		return normalize(n[0], n[1], n[2]);
	}

	private static float[] tilted(float[] dir, float angle) {
		float[] side = orthogonal(dir, 0.3f, 0.2f, 1f);
		float c = (float) Math.cos(angle), s = (float) Math.sin(angle);
		return normalize(dir[0] * c + side[0] * s, dir[1] * c + side[1] * s, dir[2] * c + side[2] * s);
	}

	// ------------------------------------------------------------------ szum

	private static int floor(float v) {
		int i = (int) v;
		return v < i ? i - 1 : i;
	}

	private static float fade(float t) {
		return t * t * t * (t * (t * 6f - 15f) + 10f);
	}

	private static float lerp(float t, float a, float b) {
		return a + t * (b - a);
	}

	private static float grad(int hash, float x, float y, float z) {
		int h = hash & 15;
		float u = h < 8 ? x : y;
		float v = h < 4 ? y : h == 12 || h == 14 ? x : z;
		return ((h & 1) == 0 ? u : -u) + ((h & 2) == 0 ? v : -v);
	}

	private int hash(int x, int y, int z) {
		return perm[perm[perm[x & 255] + (y & 255)] + (z & 255)];
	}

	/** Szum gradientowy Perlina, mniej więcej [-1, 1]; mask = okres siatki - 1 (255 = bez powtarzania). */
	private float noise(float x, float y, float z, int mask) {
		int xi = floor(x), yi = floor(y), zi = floor(z);
		float xf = x - xi, yf = y - yi, zf = z - zi;
		int x0 = xi & mask, y0 = yi & mask, z0 = zi & mask;
		int x1 = (xi + 1) & mask, y1 = (yi + 1) & mask, z1 = (zi + 1) & mask;
		float u = fade(xf), v = fade(yf), w = fade(zf);
		float a = lerp(u, grad(hash(x0, y0, z0), xf, yf, zf), grad(hash(x1, y0, z0), xf - 1f, yf, zf));
		float b = lerp(u, grad(hash(x0, y1, z0), xf, yf - 1f, zf), grad(hash(x1, y1, z0), xf - 1f, yf - 1f, zf));
		float c = lerp(u, grad(hash(x0, y0, z1), xf, yf, zf - 1f), grad(hash(x1, y0, z1), xf - 1f, yf, zf - 1f));
		float d = lerp(u, grad(hash(x0, y1, z1), xf, yf - 1f, zf - 1f), grad(hash(x1, y1, z1), xf - 1f, yf - 1f, zf - 1f));
		return lerp(w, lerp(v, a, b), lerp(v, c, d));
	}

	private float noise(float x, float y, float z) {
		return noise(x, y, z, 255);
	}

	/** Suma oktaw szumu, znormalizowana do mniej więcej [-1, 1]. */
	private float fbm(float x, float y, float z, int octaves) {
		float sum = 0f, amp = 1f, norm = 0f;
		for (int i = 0; i < octaves; i++) {
			sum += amp * noise(x, y, z);
			norm += amp;
			amp *= 0.5f;
			// Każda oktawa obrócona, żeby nie było widać siatki szumu (proste krawędzie).
			float nx = 0.00f * x + 1.60f * y + 1.20f * z;
			float ny = -1.60f * x + 0.72f * y - 0.96f * z;
			float nz = -1.20f * x - 0.96f * y + 1.28f * z;
			x = nx + 17.3f;
			y = ny + 5.1f;
			z = nz + 11.7f;
		}
		return sum / norm * 1.6f;
	}

	private static float clamp01(float v) {
		return v < 0f ? 0f : Math.min(v, 1f);
	}

	private static float smoothstep(float e0, float e1, float x) {
		float t = clamp01((x - e0) / (e1 - e0));
		return t * t * (3f - 2f * t);
	}

	private static byte enc(float v) {
		return (byte) Math.round((float) Math.sqrt(clamp01(v)) * 255f);
	}

	// ------------------------------------------------------------------ Droga Mleczna

	/** Mgławica: środek, baza styczna (wschód, północ), promień i kilka eliptycznych płatów. */
	private record Nebula(float[] c, float[] e1, float[] e2, float r, float[][] lobes) {
	}

	private static Nebula nebula(float lon, float lat, float r, long seed) {
		float cl = (float) Math.cos(lat);
		float[] c = {cl * (float) Math.cos(lon), cl * (float) Math.sin(lon), (float) Math.sin(lat)};
		float[] e1 = orthogonal(c, -(float) Math.sin(lon), (float) Math.cos(lon), 0f);
		float[] e2 = {c[1] * e1[2] - c[2] * e1[1], c[2] * e1[0] - c[0] * e1[2], c[0] * e1[1] - c[1] * e1[0]};
		Random random = new Random(seed);
		float[][] lobes = new float[5 + random.nextInt(3)][];
		for (int i = 0; i < lobes.length; i++) {
			float a = random.nextFloat() * TAU;
			float dist = i == 0 ? 0f : 0.2f + 0.5f * random.nextFloat();
			float su = 0.22f + 0.3f * random.nextFloat();
			float sv = su * (0.3f + 0.55f * random.nextFloat());
			float rot = random.nextFloat() * PI;
			float w = i == 0 ? 1f : 0.45f + 0.55f * random.nextFloat();
			lobes[i] = new float[] {(float) Math.cos(a) * dist, (float) Math.sin(a) * dist, su, sv,
					(float) Math.cos(rot), (float) Math.sin(rot), w};
		}
		return new Nebula(c, e1, e2, r, lobes);
	}

	/** RGBA, wiersz 0 = szerokość -MW_LAT, kolumna 0 = długość -PI (środek galaktyki pośrodku). */
	public static ByteBuffer milkyWay() {
		return new CosmicBake(0x5AA4E1L).bakeMilkyWay();
	}

	private ByteBuffer bakeMilkyWay() {
		ByteBuffer out = ByteBuffer.allocateDirect(MW_W * MW_H * 4).order(ByteOrder.nativeOrder());
		float[] cosLon = new float[MW_W], sinLon = new float[MW_W], lons = new float[MW_W];
		for (int x = 0; x < MW_W; x++) {
			lons[x] = (x + 0.5f) / MW_W * TAU - PI;
			cosLon[x] = (float) Math.cos(lons[x]);
			sinLon[x] = (float) Math.sin(lons[x]);
		}
		Nebula[] neb = new Nebula[NEBULAE.length];
		for (int k = 0; k < neb.length; k++) neb[k] = nebula(NEBULAE[k][0], NEBULAE[k][1], NEBULAE[k][2], 0x6E6BL + k * 7919L);
		float[] px = new float[4];
		for (int y = 0; y < MW_H; y++) {
			float lat = ((y + 0.5f) / MW_H * 2f - 1f) * MW_LAT;
			float cl = (float) Math.cos(lat), sl = (float) Math.sin(lat);
			float edge = smoothstep(MW_LAT, MW_LAT * 0.8f, Math.abs(lat));
			for (int x = 0; x < MW_W; x++) {
				texel(lons[x], lat, cl * cosLon[x], cl * sinLon[x], sl, neb, px);
				out.put(enc(px[0] * edge)).put(enc(px[1] * edge)).put(enc(px[2] * edge)).put(enc(px[3] * edge));
			}
		}
		out.flip();
		return out;
	}

	private void texel(float lon, float lat, float dx, float dy, float dz, Nebula[] neb, float[] out) {
		float lat2 = lat * lat;
		float core = (float) Math.exp(-lon * lon / (2f * 0.62f * 0.62f));
		float thick = 0.085f + 0.095f * core;
		float band = (float) Math.exp(-lat2 / (2f * thick * thick));
		float bulge = (float) Math.exp(-(lon * lon + lat2 * 2.2f) / (2f * 0.2f * 0.2f));
		float halo = (float) Math.exp(-lat2 / (2f * 0.33f * 0.33f));

		float glow = halo * 0.06f, dust = 0f;
		if (band > 0.004f || bulge > 0.004f) {
			// Obłoki gwiazd wydłużone wzdłuż pasa i drobne ziarno nierozdzielonych gwiazd.
			float clouds = clamp01(0.5f + 0.75f * fbm(dx * 4.5f + 11f, dy * 4.5f, dz * 11f, 5));
			float grain = noise(dx * 170f, dy * 170f, dz * 170f) * 0.6f + noise(dx * 340f + 5f, dy * 340f, dz * 340f) * 0.4f;
			glow += band * (0.12f + 0.88f * clouds * clouds) * (0.4f + 0.6f * core) + bulge * 1.5f;
			glow *= 1f + 0.4f * grain * band;

			float nearW = thick * 0.85f;
			float near = (float) Math.exp(-lat2 / (2f * nearW * nearW));
			if (near > 0.02f) {
				// Pył: sieć cienkich, długich smug (grzbiety szumu rozciągniętego wzdłuż pasa).
				float wx = fbm(dx * 2.5f + 5f, dy * 2.5f, dz * 5f, 2);
				float wy = fbm(dx * 2.5f, dy * 2.5f + 9f, dz * 5f, 2);
				float a = fbm(dx * 5f + wx, dy * 5f + wy, dz * 16f, 4);
				float ridge = 1f - Math.abs(a);
				ridge *= ridge;
				ridge *= ridge;
				float patches = smoothstep(-0.3f, 0.45f, fbm(dx * 2.2f + 3f, dy * 2.2f, dz * 7f, 3));
				dust = clamp01(ridge * 1.25f * patches) * near * (0.55f + 0.45f * core);
				// Wielka Szczelina: ciemny pas wzdłuż środka jaśniejszej połowy, postrzępiony przez smugi.
				float off = 0.01f + 0.03f * fbm(dx * 2f + 3f, dy * 2f, dz * 2f, 2);
				float width = 0.02f + 0.028f * core;
				float rift = (float) Math.exp(-(lat - off) * (lat - off) / (2f * width * width)) * smoothstep(2.4f, 0.3f, Math.abs(lon));
				rift *= 0.4f + 0.6f * smoothstep(-0.5f, 0.25f, a);
				dust = clamp01(Math.max(dust, rift * 0.95f));
			}
		}

		float n1 = 0f, n2 = 0f;
		for (int k = 0; k < neb.length; k++) {
			Nebula n = neb[k];
			float r = n.r();
			float ex = dx - n.c()[0], ey = dy - n.c()[1], ez = dz - n.c()[2];
			if (ex * ex + ey * ey + ez * ez > r * r * 3.4f) continue;
			float f = 1.7f / r;
			float o = 40f + k * 31f;
			float qx = dx * f + o, qy = dy * f - o * 0.5f, qz = dz * f + o * 0.3f;
			float wu = fbm(qx * 0.6f, qy * 0.6f, qz * 0.6f + 3f, 3);
			float wv = fbm(qx * 0.6f + 8f, qy * 0.6f, qz * 0.6f, 3);
			// Kształt: kilka nakładających się, obróconych elips, z brzegiem zaburzonym szumem.
			float u = (ex * n.e1()[0] + ey * n.e1()[1] + ez * n.e1()[2]) / r + 0.3f * wu;
			float v = (ex * n.e2()[0] + ey * n.e2()[1] + ez * n.e2()[2]) / r + 0.3f * wv;
			float shape = 0f, outer = 0f;
			for (float[] l : n.lobes()) {
				float du = u - l[0], dv = v - l[1];
				float ru = (du * l[4] + dv * l[5]) / l[2], rv = (-du * l[5] + dv * l[4]) / l[3];
				float e = ru * ru + rv * rv;
				shape += l[6] * (float) Math.exp(-0.5f * e);
				outer += l[6] * (float) Math.exp(-0.5f * e / 2.6f);
			}
			// Wnętrze: miękkie obłoki gazu, jasne włókna i ciemne pasma pyłu.
			float body = fbm(qx + wu * 0.9f, qy + wv * 0.9f, qz, 6);
			float wisp = 1f - Math.abs(fbm(qx * 1.4f + 5f, qy * 1.4f, qz * 1.4f + wu, 4));
			wisp *= wisp * wisp;
			wisp *= wisp;
			float fill = smoothstep(0.1f, 1.05f, shape * (0.35f + 0.65f * body));
			float m1 = fill * fill * 1.1f + wisp * smoothstep(0.05f, 0.4f, shape) * 0.35f;
			float m2 = smoothstep(0.03f, 0.8f, outer * (0.5f + 0.5f * fbm(qx * 0.8f + 20f, qy * 0.8f, qz * 0.8f, 4))) * 0.7f;
			float lanes = smoothstep(0.2f, 0.65f, fbm(qx * 1.3f + 40f + wv, qy * 1.3f, qz * 1.3f, 4)) * smoothstep(0.05f, 0.45f, outer) * 0.8f;
			n1 = Math.max(n1, clamp01(m1));
			n2 = Math.max(n2, clamp01(m2));
			dust = Math.max(dust, lanes);
		}
		// Poświata zapisana z zapasem (shader mnoży x2), żeby jasne jądro się nie przycinało.
		out[0] = glow * 0.5f;
		out[1] = dust;
		out[2] = n1;
		out[3] = n2;
	}

	// ------------------------------------------------------------------ szum 2D

	/** Powtarzalny szum RGBA: R i G gładkie oktawy, B drobny, A grzbietowy. */
	public static ByteBuffer noiseTexture() {
		return new CosmicBake(0x1234ABCDL).bakeNoise();
	}

	private float periodic(float x, float y, int period, int octaves, float z) {
		float sum = 0f, amp = 1f, norm = 0f;
		for (int i = 0; i < octaves; i++) {
			int p = period << i;
			float s = p / (float) NOISE;
			sum += amp * noise(x * s, y * s, z + i * 13f, p - 1);
			norm += amp;
			amp *= 0.5f;
		}
		return sum / norm * 1.5f;
	}

	private ByteBuffer bakeNoise() {
		ByteBuffer out = ByteBuffer.allocateDirect(NOISE * NOISE * 4).order(ByteOrder.nativeOrder());
		for (int y = 0; y < NOISE; y++) {
			for (int x = 0; x < NOISE; x++) {
				float a = periodic(x, y, 4, 4, 0.5f);
				float b = periodic(x, y, 8, 4, 20.5f);
				float c = periodic(x, y, 32, 3, 40.5f);
				float d = 1f - Math.abs(periodic(x, y, 8, 4, 60.5f));
				out.put((byte) Math.round(clamp01(0.5f + 0.5f * a) * 255f)).put((byte) Math.round(clamp01(0.5f + 0.5f * b) * 255f))
						.put((byte) Math.round(clamp01(0.5f + 0.5f * c) * 255f)).put((byte) Math.round(clamp01(d) * 255f));
			}
		}
		out.flip();
		return out;
	}
}
