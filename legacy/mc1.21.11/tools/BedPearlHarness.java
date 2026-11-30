package pl.vsake.pvptricks;

import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkSectionPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.util.shape.VoxelShapes;

import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.Set;

/**
 * Test celowania perły na łóżko poza grą: sztuczny świat z bloków, ten sam kod szukania kąta i lotu
 * co w modzie (prywatne metody BedPearl przez refleksję). Dla każdego układu wypisuje wybrany tor,
 * szansę liczoną przez mod i wynik 10 000 niezależnie wylosowanych rzutów. Nie sprawdza fizyki
 * prawdziwego serwera - od tego jest test w grze (bedPearlTest).
 *
 * <p>Uruchomienie z katalogu projektu (po ./gradlew compileJava i jednym runClientGameTest, który
 * zapisuje classpath):
 * <pre>
 * CP="build/classes/java/main:$(sed -n 2p build/loom-cache/argFiles/runClientGameTest)"
 * javac -nowarn -d /tmp/bedtest -cp "$CP" tools/BedPearlHarness.java
 * java -Xmx300m -cp "/tmp/bedtest:$CP" pl.vsake.pvptricks.BedPearlHarness      # -Dsweep=true: szuka też najlepszego kąta siłowo
 * </pre>
 */
public class BedPearlHarness {
	static final Map<Long, VoxelShape> WORLD = new HashMap<>();
	static final Set<Long> SECTIONS = new HashSet<>();
	static final VoxelShape CUBE = VoxelShapes.fullCube();
	static final VoxelShape BED = VoxelShapes.union(VoxelShapes.cuboid(0, 3 / 16.0, 0, 1, 9 / 16.0, 1),
			VoxelShapes.cuboid(0, 0, 0, 3 / 16.0, 3 / 16.0, 3 / 16.0), VoxelShapes.cuboid(13 / 16.0, 0, 0, 1, 3 / 16.0, 3 / 16.0));

	static void put(int x, int y, int z, VoxelShape shape) {
		WORLD.put(BlockPos.asLong(x, y, z), shape);
		SECTIONS.add(ChunkSectionPos.asLong(x >> 4, y >> 4, z >> 4));
	}

	static void fill(int x0, int y0, int z0, int x1, int y1, int z1, VoxelShape shape) {
		for (int x = x0; x <= x1; x++) for (int y = y0; y <= y1; y++) for (int z = z0; z <= z1; z++) put(x, y, z, shape);
	}

	static final BedPearl.Blocks BLOCKS = new BedPearl.Blocks() {
		public VoxelShape shape(int x, int y, int z, boolean outline) {
			VoxelShape shape = WORLD.get(BlockPos.asLong(x, y, z));
			return shape == null ? VoxelShapes.empty() : shape;
		}

		public boolean emptySection(int sx, int sy, int sz) {
			return !SECTIONS.contains(ChunkSectionPos.asLong(sx, sy, sz));
		}

		public double voidY() {
			return -72.0;
		}
	};

	static int N = 10000;
	static boolean SWEEP = Boolean.getBoolean("sweep");
	static Constructor<?> terrainNew, targetNew, spotNew;
	static Method solve, fly, stand, start, direction;
	static Class<?> aimC, flightC, standC;

	static Object get(Object record, String name) throws Exception {
		Method m = record.getClass().getDeclaredMethod(name);
		m.setAccessible(true);
		return m.invoke(record);
	}

	public static void main(String[] args) throws Exception {
		Class<?> terrainC = Class.forName("pl.vsake.pvptricks.BedPearl$Terrain");
		Class<?> targetC = Class.forName("pl.vsake.pvptricks.BedPearl$Target");
		terrainNew = terrainC.getDeclaredConstructor(BedPearl.Blocks.class, boolean.class);
		terrainNew.setAccessible(true);
		targetNew = targetC.getDeclaredConstructor(Vec3d.class, List.class);
		spotNew = Class.forName("pl.vsake.pvptricks.BedPearl$Spot").getDeclaredConstructor(int.class, int.class, double.class);
		spotNew.setAccessible(true);
		targetNew.setAccessible(true);
		solve = BedPearl.class.getDeclaredMethod("solve", terrainC, Vec3d.class, targetC, BedPearl.Model.class, Config.PearlArc.class);
		fly = BedPearl.class.getDeclaredMethod("fly", terrainC, Vec3d.class, Vec3d.class, BedPearl.Model.class, List.class);
		stand = BedPearl.class.getDeclaredMethod("stand", terrainC, targetC, Vec3d.class);
		start = BedPearl.class.getDeclaredMethod("start", Vec3d.class, float.class, BedPearl.Model.class);
		direction = BedPearl.class.getDeclaredMethod("direction", float.class, float.class);
		for (Method m : new Method[] {solve, fly, stand, start, direction}) m.setAccessible(true);

		BedPearl.Model M = BedPearl.Model.MODERN, C = BedPearl.Model.CLASSIC, L = BedPearl.Model.LEGACY;
		Vec3d ground = new Vec3d(0.5, 201.62, -5.5);
		double B = 200.5625, F = 200.0;

		for (BedPearl.Model model : new BedPearl.Model[] {M, C, L}) {
			arena(40);
			bed(0, 12, false);
			run("A łóżko wzdłuż 18 kratek: NA ŁÓŻKO", ground, new Vec3d(0.5, B, 13.0), spots(0, 12, B, 0, 13, B), model);
		}
		arena(40);
		bed(0, 12, false);
		run("A łóżko wzdłuż 18 kratek: ŁÓŻKO ALBO PRZED", ground, new Vec3d(0.5, B, 12.5), spots(0, 12, B, 0, 13, B, 0, 11, F), M);
		run("A łóżko wzdłuż 18 kratek: PRZED", ground, new Vec3d(0.5, F, 11.5), spots(0, 11, F), M);

		arena(40);
		bed(0, 12, true);
		run("B łóżko bokiem 18 kratek: NA ŁÓŻKO", ground, new Vec3d(1.0, B, 12.5), spots(0, 12, B, 1, 12, B), M);
		run("B łóżko bokiem 18 kratek: ŁÓŻKO ALBO PRZED", ground, new Vec3d(0.5, B, 12.5), spots(0, 12, B, 1, 12, B, 0, 11, F), M);

		arena(40);
		bed(0, 12, false);
		fill(-1, 201, 11, 1, 201, 14, CUBE);
		run("C osłona nad łóżkiem: NA ŁÓŻKO", ground, new Vec3d(0.5, 202.0, 13.0), spots(0, 12, 202.0, 0, 13, 202.0), M);
		run("C osłona nad łóżkiem: ŁÓŻKO ALBO PRZED", ground, new Vec3d(0.5, 202.0, 12.5), spots(0, 12, 202.0, 0, 13, 202.0, 0, 11, 202.0), M);

		arena(40);
		bed(0, 12, false);
		run("E z wieży 8 kratek wyżej: NA ŁÓŻKO", new Vec3d(0.5, 209.62, -5.5), new Vec3d(0.5, B, 13.0), spots(0, 12, B, 0, 13, B), M);

		for (BedPearl.Model model : new BedPearl.Model[] {M, C}) {
			arena(40);
			bed(0, 24, false);
			run("F łóżko wzdłuż 30 kratek: NA ŁÓŻKO", ground, new Vec3d(0.5, B, 25.0), spots(0, 24, B, 0, 25, B), model);
			run("F łóżko wzdłuż 30 kratek: ŁÓŻKO ALBO PRZED", ground, new Vec3d(0.5, B, 24.5), spots(0, 24, B, 0, 25, B, 0, 23, F), model);
		}
		arena(40);
		bed(0, 24, true);
		run("F2 łóżko bokiem 30 kratek: NA ŁÓŻKO", ground, new Vec3d(1.0, B, 24.5), spots(0, 24, B, 1, 24, B), M);
		run("F2 łóżko bokiem 30 kratek: ŁÓŻKO ALBO PRZED", ground, new Vec3d(0.5, B, 24.5), spots(0, 24, B, 1, 24, B, 0, 23, F), M);

		arena(60);
		bed(0, 39, false);
		run("G 45 kratek: NA ŁÓŻKO", ground, new Vec3d(0.5, B, 40.0), spots(0, 39, B, 0, 40, B), M);
		run("G 45 kratek: ŁÓŻKO ALBO PRZED", ground, new Vec3d(0.5, B, 39.5), spots(0, 39, B, 0, 40, B, 0, 38, F), M);

		// H: wyspy nad pustką, gracz 3 kratki wyżej, 30 kratek
		clear();
		fill(-2, 202, -8, 2, 202, -3, CUBE);
		fill(-2, 199, 20, 3, 199, 28, CUBE);
		bed(0, 24, false);
		Vec3d island = new Vec3d(0.5, 204.62, -5.5);
		run("H wyspy 30 kratek: NA ŁÓŻKO", island, new Vec3d(0.5, B, 25.0), spots(0, 24, B, 0, 25, B), M);
		run("H wyspy 30 kratek: ŁÓŻKO ALBO PRZED", island, new Vec3d(0.5, B, 24.5), spots(0, 24, B, 0, 25, B, 0, 23, F), M);
		clear();
		fill(-2, 202, -8, 2, 202, -3, CUBE);
		fill(-2, 199, 20, 3, 199, 28, CUBE);
		bed(0, 24, true);
		run("H2 wyspy, łóżko bokiem: NA ŁÓŻKO", island, new Vec3d(1.0, B, 24.5), spots(0, 24, B, 1, 24, B), M);
		run("H2 wyspy, łóżko bokiem: ŁÓŻKO ALBO PRZED", island, new Vec3d(0.5, B, 24.5), spots(0, 24, B, 1, 24, B, 0, 23, F), M);

		arena(40);
		bed(0, 12, false);
		fill(-3, 203, 9, 3, 203, 17, CUBE);
		run("I łóżko pod dachem: NA ŁÓŻKO", ground, new Vec3d(0.5, B, 13.0), spots(0, 12, B, 0, 13, B), M);

		arena(40);
		fill(-1, 200, 11, 1, 201, 14, CUBE);
		bed(0, 12, false);
		run("J łóżko w pełnej obronie: NA ŁÓŻKO", ground, new Vec3d(0.5, 202.0, 13.0), spots(0, 12, 202.0, 0, 13, 202.0), M);
		run("J łóżko w pełnej obronie: ŁÓŻKO ALBO PRZED", ground, new Vec3d(0.5, 202.0, 12.5), spots(0, 12, 202.0, 0, 13, 202.0, 0, 11, 202.0), M);

		arena(40);
		bed(0, -2, false);
		run("K blisko, 4 kratki: NA ŁÓŻKO", ground, new Vec3d(0.5, B, -1.0), spots(0, -2, B, 0, -1, B), M);

		arena(40);
		bed(0, 6, false);
		run("L 12 kratek: NA ŁÓŻKO", ground, new Vec3d(0.5, B, 7.0), spots(0, 6, B, 0, 7, B), M);

		arena(40);
		bed(0, 12, false);
		Vec3d skew = new Vec3d(-7.3, 201.62, -2.2);
		run("M ukosem: NA ŁÓŻKO", skew, new Vec3d(0.5, B, 13.0), spots(0, 12, B, 0, 13, B), M);
		run("M ukosem: ŁÓŻKO ALBO PRZED", skew, new Vec3d(0.5, B, 12.5), spots(0, 12, B, 0, 13, B, 0, 11, F), M);

		arena(40);
		fill(-2, 204, 10, 3, 204, 16, CUBE);
		put(0, 205, 12, BED);
		put(0, 205, 13, BED);
		run("N łóżko 5 kratek wyżej: NA ŁÓŻKO", ground, new Vec3d(0.5, 205.5625, 13.0), spots(0, 12, 205.5625, 0, 13, 205.5625), M);
		run("N łóżko 5 kratek wyżej: ŁÓŻKO ALBO PRZED", ground, new Vec3d(0.5, 205.5625, 12.5), spots(0, 12, 205.5625, 0, 13, 205.5625, 0, 11, 205.0), M);

		arena(40);
		run("O za daleko (cel 200 kratek)", ground, new Vec3d(0.5, B, 200.0), spots(0, 199, B, 0, 200, B), M);
	}

	static void clear() {
		WORLD.clear();
		SECTIONS.clear();
	}

	static void arena(int maxZ) {
		clear();
		fill(-8, 199, -10, 8, 199, maxZ, CUBE);
	}

	static void bed(int x, int z, boolean across) {
		put(x, 200, z, BED);
		if (across) put(x + 1, 200, z, BED);
		else put(x, 200, z + 1, BED);
	}

	static List<Object> spots(double... v) throws Exception {
		List<Object> list = new ArrayList<>();
		for (int i = 0; i < v.length; i += 3) list.add(spotNew.newInstance((int) v[i], (int) v[i + 1], v[i + 2]));
		return list;
	}

	static void run(String name, Vec3d eye, Vec3d goal, List<Object> spots, BedPearl.Model model) throws Exception {
		Object target = targetNew.newInstance(goal, spots);
		System.out.printf(Locale.ROOT, "%n== %s [%s]%n", name, model);
		for (Config.PearlArc arc : new Config.PearlArc[] {Config.PearlArc.AUTO}) {
			Object[] aims = null;
			long best = Long.MAX_VALUE;
			for (int rep = 0; rep < 3; rep++) {
				Object terrain = terrainNew.newInstance(BLOCKS, model == BedPearl.Model.LEGACY);
				long t0 = System.nanoTime();
				aims = (Object[]) solve.invoke(null, terrain, eye, target, model, arc);
				best = Math.min(best, System.nanoTime() - t0);
			}
			if (aims == null) {
				System.out.printf(Locale.ROOT, "   brak kąta (%.1f ms)%n", best / 1e6);
				continue;
			}
			for (int i = 0; i < aims.length; i++) {
				Object aim = aims[i];
				if (aim == null) continue;
				float yaw = (Float) get(aim, "yaw"), pitch = (Float) get(aim, "pitch");
				double chance = (Double) get(aim, "chance"), centred = (Double) get(aim, "centred");
				int ticks = (Integer) get(aim, "ticks");
				boolean flat = (Boolean) get(aim, "flat");
				Vec3d teleport = (Vec3d) get(aim, "teleport");
				double standY = (Double) get(aim, "standY");
				double[] truth = truth(target, eye, yaw, pitch, model);
				double bestRate = 0; float bestPitch = pitch;
				if (SWEEP) {
					for (float p = pitch - 1.5f; p <= pitch + 1.5f; p += 0.03f) {
						N = 1500;
						double r = truth(target, eye, yaw, p, model)[0];
						N = 10000;
						if (r > bestRate) { bestRate = r; bestPitch = p; }
					}
					double confirm = truth(target, eye, yaw, bestPitch, model)[0];
					System.out.printf(Locale.ROOT, "        najlepszy kąt w +-1.5 st.: pitch %.2f -> %.1f%% (wybrany %.2f -> %.1f%%)%n", bestPitch, confirm * 100, pitch, truth[0] * 100);
				}
				System.out.printf(Locale.ROOT, "   %s %-6s pitch %7.2f  %3d t (%.1f s)  mod: %3.0f%% (środek %3.0f%%)  10000 rzutów: %5.1f%% na celu, %4.1f%% przed, %4.1f%% za/obok  teleport (%.2f, %.2f, %.2f) -> y %.4f%s%n",
						i == 0 ? "WYBRANY" : "drugi  ", flat ? "płaski" : "wysoki", pitch, ticks, ticks / 20.0, chance * 100, centred * 100,
						truth[0] * 100, truth[1] * 100, truth[2] * 100, teleport.x, teleport.y, teleport.z, standY,
						i == 0 ? String.format(Locale.ROOT, "  [plan %.1f ms]", best / 1e6) : "");
			}
		}
	}

	/** Niezależne losowanie rozrzutu (prawdziwy generator, nie 96 stałych próbek moda). */
	static double[] truth(Object target, Vec3d eye, float yaw, float pitch, BedPearl.Model model) throws Exception {
		Object terrain = terrainNew.newInstance(BLOCKS, model == BedPearl.Model.LEGACY);
		Vec3d from = (Vec3d) start.invoke(null, eye, yaw, model);
		Vec3d dir = (Vec3d) direction.invoke(null, yaw, pitch);
		Vec3d goal = (Vec3d) get(target, "goal");
		Random random = new Random(12345);
		int n = N, hit = 0, shortOf = 0, beyond = 0;
		double reach = Math.hypot(goal.x - from.x, goal.z - from.z);
		for (int i = 0; i < n; i++) {
			double nx, ny, nz;
			if (model == BedPearl.Model.MODERN) {
				nx = 0.0172275 * (random.nextDouble() - random.nextDouble());
				ny = 0.0172275 * (random.nextDouble() - random.nextDouble());
				nz = 0.0172275 * (random.nextDouble() - random.nextDouble());
			} else {
				nx = random.nextGaussian() * 0.0075;
				ny = random.nextGaussian() * 0.0075;
				nz = random.nextGaussian() * 0.0075;
			}
			Vec3d v = new Vec3d((dir.x + nx) * 1.5, (dir.y + ny) * 1.5, (dir.z + nz) * 1.5);
			Object flight = fly.invoke(null, terrain, from, v, model, null);
			if (flight == null) {
				beyond++;
				continue;
			}
			Vec3d teleport = (Vec3d) get(flight, "teleport");
			Object s = stand.invoke(null, terrain, target, teleport);
			if ((Boolean) get(s, "onTarget")) hit++;
			else if (Math.hypot(teleport.x - from.x, teleport.z - from.z) < reach) shortOf++;
			else beyond++;
		}
		return new double[] {hit / (double) n, shortOf / (double) n, beyond / (double) n};
	}
}
