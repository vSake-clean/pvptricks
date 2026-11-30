package pl.vsake.pvptricks;

import it.unimi.dsi.fastutil.longs.Long2ByteOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.minecraft.block.BedBlock;
import net.minecraft.block.BlockState;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.network.ServerInfo;
import net.minecraft.client.render.DrawStyle;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.item.Items;
import net.minecraft.network.packet.c2s.play.PlayerMoveC2SPacket;
import net.minecraft.network.packet.s2c.play.EntitySpawnS2CPacket;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.util.math.ChunkSectionPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.world.BlockView;
import net.minecraft.world.chunk.ChunkSection;
import net.minecraft.world.chunk.WorldChunk;
import net.minecraft.world.debug.gizmo.GizmoDrawing;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/**
 * Perła na łóżko (bedwars).
 *
 * <p>Perła nie przenosi gracza tam, gdzie uderzy, tylko tam, gdzie była na początku ticka, w którym
 * uderzyła (EnderPearlEntity.onCollision bierze pozycję sprzed ruchu) - przy płaskim rzucie to nawet
 * ponad kratkę przed miejscem uderzenia. Dlatego mod nie celuje uderzeniem w łóżko. Dla każdego kąta
 * liczy lot tick po ticku tak jak serwer, bierze punkt teleportu, sprawdza, na czym gracz stanie, gdy
 * z niego spadnie (hitbox 0,6 x 0,6), i wybiera kąty, przy których staje na celu. Każdy taki kąt
 * jest sprawdzany rzutami z losowym odchyleniem, jakie dodaje serwer (najlepsi po {@link #SAMPLES});
 * wygrywa ten, który najczęściej kończy się na celu.
 *
 * <p>Tuż przed rzutem do serwera idzie pakiet samego obrotu: serwer 1.8 bierze z niego kierunek, a
 * nowy zeruje nim "ruch gracza", który inaczej doliczyłby do prędkości perły. Fizykę serwera mod
 * rozpoznaje z każdej własnej perły: z pakietu jej pojawienia się zna dokładny start i prędkość,
 * liczy z nich punkt teleportu w obu kolejnościach (nowa i stara) i porównuje z prawdziwym.
 */
public final class BedPearl {
	private static final float RAD = (float) (Math.PI / 180.0);
	private static final int CHUNK_RADIUS = 6;
	/** Łóżko musi być w tym kącie od celownika. */
	private static final double MAX_ANGLE = 30.0;
	private static final double MAX_DISTANCE = 90.0;
	/** Tyle osłony nad łóżkiem / przed nim mod bierze pod uwagę, szukając wierzchu. */
	private static final int MAX_COVER = 8;
	private static final int MAX_TICKS = 300;
	private static final double DRAG = 0.99f;

	/** Tyle rzutów z losowym odchyleniem dostaje każdy kandydat we wstępnym przesiewie... */
	private static final int SCREEN_SAMPLES = 64;
	/** ...a tyle najlepsi kandydaci, z osobnego zestawu odchyleń (stąd szansa pokazywana graczowi). */
	private static final int SAMPLES = 256;
	/** Odchylenie rzutu od 1.19.3: rozkład trójkątny do 0,0172275 na każdej osi (ProjectileEntity.calculateVelocity). */
	private static final double SPREAD_MODERN = 0.0172275;
	/** Odchylenie w starszych wersjach: rozkład normalny 0,0075 na każdej osi. */
	private static final double SPREAD_LEGACY = 0.0075;
	private static final double[] TRIANGULAR_SCREEN = new double[SCREEN_SAMPLES * 3];
	private static final double[] GAUSSIAN_SCREEN = new double[SCREEN_SAMPLES * 3];
	private static final double[] TRIANGULAR = new double[SAMPLES * 3];
	private static final double[] GAUSSIAN = new double[SAMPLES * 3];

	static {
		fill(TRIANGULAR_SCREEN, GAUSSIAN_SCREEN, 0.5);
		fill(TRIANGULAR, GAUSSIAN, 0.137);
	}

	/**
	 * Stały zestaw odchyleń zamiast losowania: punkty rozłożone równomiernie w sześcianie (ciąg R3)
	 * i przeliczone na rozkład rozrzutu serwera. Kilkaset takich punktów oddaje rozkład dużo wierniej
	 * niż tyle samo losowych, a porównanie kątów nie zależy od szczęścia.
	 */
	private static void fill(double[] triangular, double[] gaussian, double offset) {
		double g = 1.2207440846057596;
		double[] step = {1.0 / g, 1.0 / (g * g), 1.0 / (g * g * g)};
		for (int i = 0; i < triangular.length; i++) {
			double u = offset + (i / 3 + 1) * step[i % 3];
			u = Math.clamp(u - Math.floor(u), 1.0e-9, 1.0 - 1.0e-9);
			triangular[i] = (u < 0.5 ? Math.sqrt(2.0 * u) - 1.0 : 1.0 - Math.sqrt(2.0 * (1.0 - u))) * SPREAD_MODERN;
			gaussian[i] = normalQuantile(u) * SPREAD_LEGACY;
		}
	}

	/** Odwrotna dystrybuanta rozkładu normalnego (przybliżenie wymierne Acklama, błąd poniżej 1e-8). */
	private static double normalQuantile(double p) {
		double[] a = {-3.969683028665376e+01, 2.209460984245205e+02, -2.759285104469687e+02, 1.383577518672690e+02,
				-3.066479806614716e+01, 2.506628277459239e+00};
		double[] b = {-5.447609879822406e+01, 1.615858368580409e+02, -1.556989798598866e+02, 6.680131188771972e+01,
				-1.328068155288572e+01};
		double[] c = {-7.784894002430293e-03, -3.223964580411365e-01, -2.400758277161838e+00, -2.549732539343734e+00,
				4.374664141464968e+00, 2.938163982698783e+00};
		double[] d = {7.784695709041462e-03, 3.224671290700398e-01, 2.445134137142996e+00, 3.754408661907416e+00};
		if (p < 0.02425 || p > 1.0 - 0.02425) {
			double q = Math.sqrt(-2.0 * Math.log(Math.min(p, 1.0 - p)));
			double x = (((((c[0] * q + c[1]) * q + c[2]) * q + c[3]) * q + c[4]) * q + c[5])
					/ ((((d[0] * q + d[1]) * q + d[2]) * q + d[3]) * q + 1.0);
			return p < 0.5 ? x : -x;
		}
		double q = p - 0.5, r = q * q;
		return (((((a[0] * r + a[1]) * r + a[2]) * r + a[3]) * r + a[4]) * r + a[5]) * q
				/ (((((b[0] * r + b[1]) * r + b[2]) * r + b[3]) * r + b[4]) * r + 1.0);
	}

	/** Połowa szerokości hitboxu gracza. */
	private static final double HALF_WIDTH = 0.3;
	/** Tyle kratek pod punktem teleportu mod szuka podłoża. */
	private static final int MAX_DROP = 6;
	private static final double EDGE = 1.0e-7;

	// Szukanie kątów: najpierw lot bez bloków co pół stopnia wskazuje pasma, w których perła spada
	// w okolicy celu, potem każde pasmo jest gęsto sprawdzane lotem z blokami.
	private static final float PITCH_MIN = -89.5f;
	private static final float GRID = 0.5f;
	private static final int GRID_SIZE = 359;
	/** Pasmo: perła (bez bloków) spada od tylu kratek przed celem... */
	private static final double BAND_SHORT = 2.5;
	/** ...do tylu za nim (punkt teleportu jest zawsze przed miejscem uderzenia). */
	private static final double BAND_LONG = 5.0;
	private static final float PITCH_STEP = 0.04f;
	private static final int MAX_CANDIDATES = 5;
	/** Każdy tick lotu kosztuje tyle "szansy": przy równych szansach wygrywa szybszy tor. */
	private static final double TICK_COST = 3.0e-4;

	/** Podgląd liczy się od nowa po ruchu gracza (nie częściej niż co tyle ticków)... */
	private static final int PREVIEW_REFRESH = 5;
	/** ...a gdy gracz stoi, co tyle ticków (bloki przy łóżku mogły się zmienić). */
	private static final int PREVIEW_IDLE = 12;
	private static final int BED_RESCAN = 20;
	private static final int WATCH_TICKS = 420;

	/** Jak serwer liczy lot perły. */
	enum Model {
		/** Od 1.21.2: najpierw grawitacja i opór, potem ruch. */
		MODERN(false, false, 0.03),
		/** 1.9-1.21.1: najpierw ruch, potem opór i grawitacja. */
		CLASSIC(true, false, 0.03f),
		/** 1.8: jak wyżej, do tego start 0,16 w bok, oczy w kucaniu na 1,54 i trafianie w obrys bloku. */
		LEGACY(true, true, 0.03f);

		final boolean moveFirst;
		final boolean sideStart;
		final double gravity;

		Model(boolean moveFirst, boolean sideStart, double gravity) {
			this.moveFirst = moveFirst;
			this.sideStart = sideStart;
			this.gravity = gravity;
		}

		static Model parse(String name) {
			for (Model model : values()) {
				if (model.name().equals(name)) return model;
			}
			return null;
		}
	}

	/** Jedno pole celu: słup bloków i wysokość jego wierzchu. */
	private record Spot(int x, int z, double top) {
	}

	/** Miejsce lądowania: punkt, w który mod celuje, i pola, na których gracz ma stanąć. */
	private record Target(Vec3d goal, List<Spot> spots) {
		boolean has(int x, int z, double top) {
			for (Spot spot : spots) {
				if (spot.x() == x && spot.z() == z && Math.abs(spot.top() - top) < 0.01) return true;
			}
			return false;
		}
	}

	/** Lot perły: skąd zabierze gracza (pozycja sprzed ticka uderzenia), gdzie uderzy i w którym ticku. */
	private record Flight(Vec3d teleport, Vec3d impact, int ticks) {
	}

	/** Gdzie gracz stanie po teleporcie: wysokość podłoża, czy to cel i czy środek gracza jest nad celem. */
	private record Stand(double y, boolean onTarget, boolean centred) {
	}

	/** Kąt, przy którym gracz staje na celu; {@code width} to szerokość ciągu takich kątów (w stopniach). */
	private record Candidate(float pitch, float width, Flight flight) {
	}

	private record Aim(float yaw, float pitch, float width, double chance, double centred, int ticks, boolean flat, Vec3d teleport,
			double standY) {
		double rank() {
			return chance + 0.1 * centred - ticks * TICK_COST;
		}
	}

	/** Wynik planowania: cel, wybrany tor i drugi tor do porównania (może być null). */
	private record Plan(Target target, Aim aim, Aim other, Model model, List<Vec3d> path, int slot) {
	}

	/** Rzut moda, na którego perłę czekamy: skąd i z jaką prędkością powinna wystartować. */
	private record Expect(int at, Vec3d start, Vec3d velocity, Model model, Target target, Aim aim) {
	}

	/** Własna perła w locie. */
	private static final class Watch {
		int age;
		int pearlId;
		Vec3d spawn;
		Vec3d velocity;
		/** Pozycja oczu (minus 0,1), z której perła wyszła; null, gdy nie wiadomo. */
		Vec3d origin;
		boolean still;
		/** Punkt teleportu według nowej i starej kolejności. */
		Vec3d modern;
		Vec3d classic;
		/** Czy perła wystartowała przesunięta w bok (1.8); null, gdy nie da się ocenić. */
		Boolean sideStart;
		Expect expect;
	}

	// Dane ostatniego rzutu - do testów i logu.
	public static String lastThrow = "";
	public static double lastChance;
	public static double lastPlanMs;
	/** O ile prawdziwy start i prędkość perły różniły się od policzonych (prędkość: sam rozrzut serwera). */
	public static double lastStartError = Double.NaN;
	public static double lastVelocityError = Double.NaN;
	/** Odległość prawdziwego teleportu od policzonego z lotu perły. */
	public static double lastTeleportError = Double.NaN;
	/** Co mod przewidział po zobaczeniu perły: czy gracz stanie na celu. */
	public static Boolean lastVerdict;
	public static String lastDetected = "";

	private static int clock;
	private static final Vec3d[] HISTORY = new Vec3d[20];
	private static Watch watch;
	private static Expect expect;

	/** Klawisz trzymany: podgląd toru i szans; puszczony (albo krótko kliknięty): rzut. */
	private static boolean holding;
	private static Plan preview;
	private static String previewError;
	private static int previewAt;
	private static Vec3d previewFrom;
	private static float previewYaw;
	private static float previewPitch;

	private static List<BlockPos> beds = List.of();
	private static ClientWorld bedsWorld;
	private static long bedsChunk;
	private static int bedsAt;

	private BedPearl() {
	}

	/** Czy podgląd (klawisz trzymany) ma gotowy tor. */
	public static boolean previewReady() {
		return holding && preview != null;
	}

	public static void key(MinecraftClient client, boolean down, boolean tapped) {
		if (down) {
			ClientPlayerEntity player = client.player;
			int age = clock - previewAt;
			boolean moved = player != null && (previewFrom == null || player.getEntityPos().squaredDistanceTo(previewFrom) > 0.0025
					|| Math.abs(MathHelper.wrapDegrees(player.getYaw() - previewYaw)) > 2f || Math.abs(player.getPitch() - previewPitch) > 2f);
			if (!holding || age >= PREVIEW_IDLE || (moved && age >= PREVIEW_REFRESH)) {
				String[] error = new String[1];
				preview = plan(client, error);
				previewError = error[0];
				previewAt = clock;
				if (player != null) {
					previewFrom = player.getEntityPos();
					previewYaw = player.getYaw();
					previewPitch = player.getPitch();
				}
			}
			holding = true;
			return;
		}
		if (holding || tapped) {
			holding = false;
			preview = null;
			throwPearl(client);
		}
	}

	/** Jak {@link #solvePlan}, ale błąd w liczeniu kończy się komunikatem, a nie wywaleniem gry w środku meczu. */
	private static Plan plan(MinecraftClient client, String[] error) {
		try {
			return solvePlan(client, error);
		} catch (RuntimeException e) {
			PvpTricksMod.LOGGER.error("Perła na łóżko: błąd przy liczeniu rzutu", e);
			error[0] = "pvptricks.msg.bedpearl.error";
			return null;
		}
	}

	private static Plan solvePlan(MinecraftClient client, String[] error) {
		ClientPlayerEntity player = client.player;
		ClientWorld world = client.world;
		if (player == null || world == null) return null;
		Config cfg = PvpTricksMod.config;
		long began = System.nanoTime();
		int slot = Tricks.findHotbar(player.getInventory(), stack -> stack.isOf(Items.ENDER_PEARL));
		if (slot < 0) {
			error[0] = "pvptricks.msg.bedpearl.missing";
			return null;
		}
		BlockPos bed = findBed(world, player);
		if (bed == null) {
			error[0] = "pvptricks.msg.bedpearl.nobed";
			return null;
		}
		Target target = target(world, player, bed, cfg.bedPearlTarget);
		if (target == null) {
			error[0] = "pvptricks.msg.bedpearl.nospot";
			return null;
		}
		Model model = model(client);
		Terrain terrain = new Terrain(blocks(world), model == Model.LEGACY);
		Vec3d eye = eye(player, model);
		Aim[] aims = solve(terrain, eye, target, model, cfg.bedPearlArc);
		if (aims == null) {
			error[0] = "pvptricks.msg.bedpearl.noaim";
			return null;
		}
		Aim aim = aims[0];
		List<Vec3d> path = new ArrayList<>();
		fly(terrain, start(eye, aim.yaw(), model), velocity(aim.yaw(), aim.pitch()), model, path);
		lastPlanMs = (System.nanoTime() - began) / 1.0e6;
		return new Plan(target, aim, aims[1], model, path, slot);
	}

	public static void throwPearl(MinecraftClient client) {
		ClientPlayerEntity player = client.player;
		if (player == null || client.interactionManager == null || player.networkHandler == null
				|| player.isUsingItem() || player.isSpectator()) {
			return;
		}
		Config cfg = PvpTricksMod.config;
		String[] error = new String[1];
		Plan plan = plan(client, error);
		if (plan == null) {
			if (error[0] != null) message(player, error[0]);
			return;
		}
		int slot = plan.slot();
		if (player.getItemCooldownManager().isCoolingDown(player.getInventory().getStack(slot))) {
			message(player, "pvptricks.msg.bedpearl.cooldown");
			return;
		}
		Aim aim = plan.aim();
		Model model = plan.model();

		float realYaw = player.getYaw(), realPitch = player.getPitch();
		// Sam obrót przed rzutem: serwer 1.8 (przez ViaVersion) bierze z niego kierunek, a nowy serwer
		// po pakiecie bez zmiany pozycji uznaje, że gracz stoi, i nie dolicza perle jego ruchu.
		player.networkHandler.sendPacket(new PlayerMoveC2SPacket.LookAndOnGround(
				aim.yaw(), aim.pitch(), player.isOnGround(), player.horizontalCollision));
		boolean thrown = Tricks.use(client, slot, aim.yaw(), aim.pitch(), cfg.bedPearlShow);
		player.networkHandler.sendPacket(new PlayerMoveC2SPacket.LookAndOnGround(
				realYaw, realPitch, player.isOnGround(), player.horizontalCollision));
		if (!thrown) return;
		if (cfg.bedPearlShow) {
			Visuals.flick(MathHelper.wrapDegrees(aim.yaw() - realYaw), aim.pitch() - realPitch, 3);
		}
		Vec3d eye = eye(player, model);
		expect = new Expect(clock, start(eye, aim.yaw(), model), velocity(aim.yaw(), aim.pitch()), model, plan.target(), aim);
		lastStartError = lastVelocityError = lastTeleportError = Double.NaN;
		lastVerdict = null;
		lastThrow = String.format(Locale.ROOT, "%s pitch %.2f, %d ticków, szansa %.0f%%, fizyka %s, plan %.1f ms",
				aim.flat() ? "płaski" : "wysoki", aim.pitch(), aim.ticks(), aim.chance() * 100, model, lastPlanMs);
		lastChance = aim.chance();
		PvpTricksMod.LOGGER.info("Perła na łóżko: {}", lastThrow);
		player.sendMessage(Text.translatable(aim.flat() ? "pvptricks.msg.bedpearl.flat" : "pvptricks.msg.bedpearl.high",
				seconds(aim.ticks()), Math.round(aim.chance() * 100)).formatted(Formatting.GRAY), true);
	}

	// ------------------------------------------------------------------ fizyka serwera

	private static Model model(MinecraftClient client) {
		Config cfg = PvpTricksMod.config;
		return switch (cfg.bedPearlPhysics) {
			case MODERN -> Model.MODERN;
			case CLASSIC -> Model.CLASSIC;
			case LEGACY -> Model.LEGACY;
			case AUTO -> {
				Model known = Model.parse(cfg.bedPearlServers.get(serverKey(client)));
				yield known != null ? known : oldWorld(client.world) ? Model.LEGACY : Model.MODERN;
			}
		};
	}

	/** Zwykły świat o wysokości 0-255 to serwer sprzed 1.18 widziany przez ViaVersion, prawie zawsze 1.8. */
	private static boolean oldWorld(ClientWorld world) {
		return world != null && world.getBottomY() == 0 && world.getHeight() == 256 && world.getDimension().hasSkyLight();
	}

	private static String serverKey(MinecraftClient client) {
		ServerInfo info = client.getCurrentServerEntry();
		return info == null ? "singleplayer" : info.address.toLowerCase(Locale.ROOT);
	}

	/** Koniec ticka klienta: zapamiętuje, skąd wyszłaby perła rzucona teraz, i pilnuje czasu śledzenia. */
	public static void tick(MinecraftClient client) {
		ClientPlayerEntity player = client.player;
		if (player == null) return;
		HISTORY[clock % HISTORY.length] = new Vec3d(player.getX(), player.getEyeY() - 0.1f, player.getZ());
		clock++;
		Watch w = watch;
		if (w != null && ++w.age > WATCH_TICKS) watch = null;
		Expect e = expect;
		if (e != null && clock - e.at() > 60) expect = null;
	}

	/** Pakiet pojawienia się bytu: własna perła niesie dokładny start i prędkość, już z rozrzutem serwera. */
	public static void onSpawn(EntitySpawnS2CPacket packet) {
		if (packet.getEntityType() != EntityType.ENDER_PEARL) return;
		MinecraftClient client = MinecraftClient.getInstance();
		ClientPlayerEntity player = client.player;
		if (player == null || client.world == null) return;
		int owner = packet.getEntityData();
		if (owner != 0 && owner != player.getId()) return;

		Vec3d spawn = new Vec3d(packet.getX(), packet.getY(), packet.getZ());
		Vec3d origin = null;
		double nearest = 0.35 * 0.35;
		for (Vec3d past : HISTORY) {
			if (past == null || Math.abs(spawn.y - past.y) > 0.45) continue;
			double distance = MathHelper.square(spawn.x - past.x) + MathHelper.square(spawn.z - past.z);
			if (distance < nearest) {
				nearest = distance;
				origin = past;
			}
		}
		// Stare serwery nie podają właściciela: wtedy własną perłę poznajemy po tym, że wyszła z naszych oczu.
		if (origin == null && owner == 0) return;

		Watch w = new Watch();
		w.pearlId = packet.getEntityId();
		w.spawn = spawn;
		w.origin = origin;
		w.still = still();
		Expect e = expect;
		if (e != null && spawn.squaredDistanceTo(e.start()) < 0.25) {
			w.expect = e;
			expect = null;
		}
		watch = w;
		// Serwer 1.8 wysyła prędkość osobnym pakietem tuż po tym.
		if (packet.getVelocity().lengthSquared() > 1.0e-4) {
			w.velocity = packet.getVelocity();
			armed(client, w);
		}
	}

	public static void onVelocity(int entityId, Vec3d velocity) {
		Watch w = watch;
		MinecraftClient client = MinecraftClient.getInstance();
		if (w == null || w.pearlId != entityId || w.velocity != null || client.world == null || client.player == null
				|| velocity.lengthSquared() <= 1.0e-4) {
			return;
		}
		w.velocity = velocity;
		armed(client, w);
	}

	/** Start i prędkość perły są znane: liczy, dokąd zabierze gracza w obu fizykach. */
	private static void armed(MinecraftClient client, Watch w) {
		Terrain terrain = new Terrain(blocks(client.world), false);
		Flight modern = fly(terrain, w.spawn, w.velocity, Model.MODERN, null);
		Flight classic = fly(terrain, w.spawn, w.velocity, Model.CLASSIC, null);
		w.modern = modern == null ? null : modern.teleport();
		w.classic = classic == null ? null : classic.teleport();

		double flat = Math.hypot(w.velocity.x, w.velocity.z);
		if (w.origin != null && w.still && flat > 0.2) {
			// 1.8 wypuszcza perłę 0,16 kratki w prawo od oczu (prostopadle do kierunku rzutu).
			double side = (w.spawn.x - w.origin.x) * (-w.velocity.z / flat) + (w.spawn.z - w.origin.z) * (w.velocity.x / flat);
			w.sideStart = side > 0.08;
		}

		Expect e = w.expect;
		if (e == null) return;
		lastStartError = w.spawn.distanceTo(e.start());
		lastVelocityError = w.velocity.distanceTo(e.velocity());
		// Rozrzut tego rzutu jest już znany, więc wiadomo, czy perła zabierze gracza na cel.
		Terrain own = e.model() == Model.LEGACY ? new Terrain(blocks(client.world), true) : terrain;
		Flight flight = fly(own, w.spawn, w.velocity, e.model(), null);
		boolean hit = flight != null && stand(own, e.target(), flight.teleport()).onTarget();
		lastVerdict = hit;
		PvpTricksMod.LOGGER.info("Perła na łóżko: start różni się o {}, prędkość o {}, {}",
				String.format(Locale.ROOT, "%.4f", lastStartError), String.format(Locale.ROOT, "%.4f", lastVelocityError),
				hit ? "leci na cel" : "rozrzut zniósł ją obok celu");
		if (hit) {
			client.player.sendMessage(Text.translatable("pvptricks.msg.bedpearl.onway",
					seconds(flight.ticks())).formatted(Formatting.GREEN), true);
		} else {
			client.player.sendMessage(Text.translatable("pvptricks.msg.bedpearl.drift").formatted(Formatting.YELLOW), true);
		}
	}

	/** Serwer przestawił gracza: jeśli to teleport własnej perły, widać, która fizyka go przewidziała. */
	public static void onTeleport() {
		Watch w = watch;
		MinecraftClient client = MinecraftClient.getInstance();
		ClientPlayerEntity player = client.player;
		if (w == null || w.velocity == null || player == null) return;
		Vec3d pos = player.getEntityPos();
		double modern = w.modern == null ? Double.MAX_VALUE : pos.distanceTo(w.modern);
		double classic = w.classic == null ? Double.MAX_VALUE : pos.distanceTo(w.classic);
		double best = Math.min(modern, classic);
		// Inny teleport albo oba modele dają prawie to samo miejsce: nic z tego nie wynika.
		if (best > 0.25 || Math.max(modern, classic) < best + 0.4) return;
		watch = null;
		lastTeleportError = best;

		Config cfg = PvpTricksMod.config;
		String key = serverKey(client);
		Model found;
		if (modern < classic) {
			found = Model.MODERN;
		} else if (w.sideStart != null) {
			found = w.sideStart ? Model.LEGACY : Model.CLASSIC;
		} else {
			Model before = Model.parse(cfg.bedPearlServers.get(key));
			found = before != null && before.moveFirst ? before : oldWorld(client.world) ? Model.LEGACY : Model.CLASSIC;
		}
		lastDetected = found.name();
		Model assumed = model(client);
		if (!found.name().equals(cfg.bedPearlServers.put(key, found.name()))) cfg.save();
		if (assumed != found && cfg.bedPearlPhysics == Config.PearlPhysics.AUTO) {
			player.sendMessage(Text.translatable("pvptricks.msg.bedpearl.detected." + found.name().toLowerCase(Locale.ROOT))
					.formatted(Formatting.GRAY), false);
		}
	}

	/** Czy gracz od kilku ticków stoi w miejscu (wtedy start perły da się porównać z pozycją oczu). */
	private static boolean still() {
		Vec3d latest = HISTORY[Math.floorMod(clock - 1, HISTORY.length)];
		if (latest == null) return false;
		for (int k = 2; k <= 8; k++) {
			Vec3d past = HISTORY[Math.floorMod(clock - k, HISTORY.length)];
			if (past == null || past.squaredDistanceTo(latest) > 4.0e-4) return false;
		}
		return true;
	}

	public static void reset() {
		watch = null;
		expect = null;
		holding = false;
		preview = null;
		previewFrom = null;
		beds = List.of();
		bedsWorld = null;
		Arrays.fill(HISTORY, null);
	}

	// ------------------------------------------------------------------ podgląd

	/** Z Camera.update: podgląd toru, celu i miejsca, w którym gracz stanie, póki klawisz jest trzymany. */
	public static void frame(Entity focused) {
		Plan plan = preview;
		if (!holding || plan == null || focused != MinecraftClient.getInstance().player) return;
		try {
			Aim aim = plan.aim();
			int rgb = color(aim.chance());
			int line = 0xFF000000 | rgb;
			List<Vec3d> path = plan.path();
			for (int i = 2; i < path.size(); i++) GizmoDrawing.line(path.get(i - 1), path.get(i), line, 2.5f);
			for (Spot spot : plan.target().spots()) {
				Box face = new Box(spot.x(), spot.top() + 0.01, spot.z(), spot.x() + 1, spot.top() + 0.03, spot.z() + 1);
				GizmoDrawing.box(face, DrawStyle.stroked(line, 2.5f)).ignoreOcclusion();
			}
			// Perła zabiera gracza z punktu sprzed uderzenia; stamtąd spada on na podłoże.
			Vec3d from = aim.teleport();
			double y = aim.standY();
			GizmoDrawing.line(from, new Vec3d(from.x, y, from.z), line, 2.5f);
			Box feet = new Box(from.x - HALF_WIDTH, y + 0.02, from.z - HALF_WIDTH, from.x + HALF_WIDTH, y + 0.05, from.z + HALF_WIDTH);
			GizmoDrawing.box(feet, DrawStyle.filledAndStroked(line, 2.5f, 0x80000000 | rgb)).ignoreOcclusion();
		} catch (IllegalStateException e) {
			// Poza klatką renderowania gra nie przyjmuje linii.
		}
	}

	/** Pod celownikiem, póki klawisz jest trzymany: wybrany tor, czas lotu i szansa, a obok drugi tor. */
	public static void render(DrawContext context, MinecraftClient client) {
		if (!holding) return;
		int x = context.getScaledWindowWidth() / 2, y = context.getScaledWindowHeight() / 2 + 44;
		Plan plan = preview;
		if (plan == null) {
			if (previewError != null) {
				context.drawCenteredTextWithShadow(client.textRenderer, Text.translatable(previewError), x, y, 0xFFFFFF55);
			}
			return;
		}
		context.drawCenteredTextWithShadow(client.textRenderer, describe(plan.aim(), true), x, y, 0xFF000000 | color(plan.aim().chance()));
		if (plan.other() != null) {
			context.drawCenteredTextWithShadow(client.textRenderer, describe(plan.other(), false), x, y + 10, 0xFFAAAAAA);
		}
	}

	private static Text describe(Aim aim, boolean chosen) {
		return Text.translatable(chosen ? "pvptricks.bedpearl.preview.chosen" : "pvptricks.bedpearl.preview.other",
				Text.translatable(aim.flat() ? "pvptricks.bedpearl.arc.flat" : "pvptricks.bedpearl.arc.high"),
				seconds(aim.ticks()), Math.round(aim.chance() * 100));
	}

	private static String seconds(int ticks) {
		return String.format(Locale.ROOT, "%.1f", ticks / 20.0);
	}

	private static int color(double chance) {
		return chance >= 0.85 ? 0x55FF55 : chance >= 0.6 ? 0xFFFF55 : 0xFF5555;
	}

	// ------------------------------------------------------------------ łóżko i cel

	/** Bloki łóżek w okolicy. Szukane w samych blokach, bo przez ViaVersion łóżka nie zawsze mają block entity. */
	private static List<BlockPos> beds(ClientWorld world, ClientPlayerEntity player) {
		int pcx = player.getBlockX() >> 4, pcz = player.getBlockZ() >> 4;
		long chunkKey = ChunkPos.toLong(pcx, pcz);
		if (world == bedsWorld && chunkKey == bedsChunk && clock - bedsAt < BED_RESCAN) return beds;
		List<BlockPos> found = new ArrayList<>();
		for (int cx = pcx - CHUNK_RADIUS; cx <= pcx + CHUNK_RADIUS; cx++) {
			for (int cz = pcz - CHUNK_RADIUS; cz <= pcz + CHUNK_RADIUS; cz++) {
				WorldChunk chunk = world.getChunkManager().getWorldChunk(cx, cz);
				if (chunk == null) continue;
				ChunkSection[] sections = chunk.getSectionArray();
				for (int i = 0; i < sections.length; i++) {
					ChunkSection section = sections[i];
					if (section == null || section.isEmpty() || !section.hasAny(state -> state.getBlock() instanceof BedBlock)) continue;
					int baseY = world.sectionIndexToCoord(i) << 4;
					for (int y = 0; y < 16; y++) {
						for (int z = 0; z < 16; z++) {
							for (int x = 0; x < 16; x++) {
								if (section.getBlockState(x, y, z).getBlock() instanceof BedBlock) {
									found.add(new BlockPos((cx << 4) + x, baseY + y, (cz << 4) + z));
								}
							}
						}
					}
				}
			}
		}
		beds = found;
		bedsWorld = world;
		bedsChunk = chunkKey;
		bedsAt = clock;
		return found;
	}

	/** Łóżko najbliżej kierunku patrzenia (zwraca połówkę bliżej ciebie). */
	private static BlockPos findBed(ClientWorld world, ClientPlayerEntity player) {
		Vec3d eye = player.getEyePos();
		Vec3d look = player.getRotationVec(1f);
		BlockPos best = null;
		double bestScore = Double.MAX_VALUE;
		for (BlockPos pos : beds(world, player)) {
			BlockState state = world.getBlockState(pos);
			if (!(state.getBlock() instanceof BedBlock)) continue;
			BlockPos other = pos.offset(BedBlock.getOppositePartDirection(state));
			BlockPos half = other.getSquaredDistance(eye) < pos.getSquaredDistance(eye) ? other : pos;
			Vec3d to = Vec3d.ofCenter(half).subtract(eye);
			double distance = to.length();
			if (distance < 2.0 || distance > MAX_DISTANCE) continue;
			double angle = Math.toDegrees(Math.acos(MathHelper.clamp(to.normalize().dotProduct(look), -1.0, 1.0)));
			if (angle > MAX_ANGLE) continue;
			// Kąt liczy się najbardziej; przy podobnym kącie wygrywa bliższe łóżko.
			double score = angle + distance * 0.05;
			if (score < bestScore) {
				bestScore = score;
				best = half.toImmutable();
			}
		}
		return best;
	}

	private static Target target(ClientWorld world, ClientPlayerEntity player, BlockPos bed, Config.BedTarget mode) {
		BlockState state = world.getBlockState(bed);
		BlockPos other = state.getBlock() instanceof BedBlock ? bed.offset(BedBlock.getOppositePartDirection(state)) : bed;
		List<Spot> spots = new ArrayList<>();
		Vec3d goal = null;
		if (mode != Config.BedTarget.FRONT) {
			Vec3d a = topOf(world, bed, bed.getY() - 1), b = topOf(world, other, other.getY() - 1);
			if (a != null && b != null && Math.abs(a.y - b.y) <= 0.01) {
				spots.add(spot(a));
				spots.add(spot(b));
				// Samo łóżko (1x2): celujemy w środek. Łóżko albo blok przed nim: w bliższą połówkę, bo to środek
				// trzech pól w rzędzie (blok przed łóżkiem, bliższa połówka, dalsza połówka).
				goal = mode == Config.BedTarget.BED ? a.add(b).multiply(0.5) : a;
			} else if (a != null || b != null) {
				goal = a == null || (b != null && b.y > a.y) ? b : a;
				spots.add(spot(goal));
			}
		}
		if (mode != Config.BedTarget.BED) {
			// Blok przed łóżkiem: sąsiad połówki bliżej ciebie, od twojej strony, nie druga połówka.
			Vec3d eye = player.getEyePos();
			Vec3d front = null;
			double nearest = Double.MAX_VALUE;
			for (Direction side : Direction.Type.HORIZONTAL) {
				BlockPos column = bed.offset(side);
				if (column.equals(other)) continue;
				Vec3d top = topOf(world, column, bed.getY() - 3);
				if (top == null) continue;
				double distance = top.squaredDistanceTo(eye);
				if (distance < nearest) {
					nearest = distance;
					front = top;
				}
			}
			if (front != null) {
				spots.add(spot(front));
				if (goal == null) goal = front;
			}
		}
		return goal == null ? null : new Target(goal, spots);
	}

	private static Spot spot(Vec3d top) {
		return new Spot(MathHelper.floor(top.x), MathHelper.floor(top.z), top.y);
	}

	/**
	 * Wierzch słupa bloków nad {@code pos}: idzie w górę po kolejnych blokach (osłona łóżka) aż do
	 * pierwszego pustego. Gdy w {@code pos} nic nie ma, szuka podłoża w dół do {@code lowest}.
	 */
	private static Vec3d topOf(ClientWorld world, BlockPos pos, int lowest) {
		BlockPos.Mutable at = pos.mutableCopy();
		while (shape(world, at).isEmpty()) {
			if (at.getY() <= lowest) return null;
			at.move(Direction.DOWN);
		}
		for (int i = 0; i < MAX_COVER && !shape(world, at.up()).isEmpty(); i++) at.move(Direction.UP);
		if (!shape(world, at.up()).isEmpty()) return null;
		double top = at.getY() + shape(world, at).getMax(Direction.Axis.Y);
		return new Vec3d(at.getX() + 0.5, top, at.getZ() + 0.5);
	}

	private static VoxelShape shape(ClientWorld world, BlockPos pos) {
		return world.getBlockState(pos).getCollisionShape(world, pos);
	}

	// ------------------------------------------------------------------ szukanie kąta

	/** {wybrany tor, najlepszy z drugiego rodzaju (albo null)}; null, gdy żaden kąt nie stawia gracza na celu. */
	private static Aim[] solve(Terrain terrain, Vec3d eye, Target target, Model model, Config.PearlArc arc) {
		Vec3d goal = target.goal();
		float yaw = yawTo(eye.x, eye.z, goal);
		// 1.8: perła startuje obok osi celowania, więc yaw trzeba lekko skręcić, żeby tor szedł przez cel.
		for (int i = 0; i < 4 && model.sideStart; i++) {
			Vec3d from = start(eye, yaw, model);
			yaw = yawTo(from.x, from.z, goal);
		}
		yaw = MathHelper.wrapDegrees(yaw);
		Vec3d start = start(eye, yaw, model);

		double[] over = new double[GRID_SIZE];
		int apex = -1;
		for (int i = 0; i < GRID_SIZE; i++) {
			over[i] = overshoot(start, velocity(yaw, PITCH_MIN + i * GRID), goal, model);
			if (!Double.isNaN(over[i]) && (apex < 0 || over[i] > over[apex])) apex = i;
		}
		if (apex < 0) return null;
		// Kąt najdalszego rzutu dzieli tory na płaskie (mniej w górę) i wysokie.
		float apexPitch = PITCH_MIN + apex * GRID;

		boolean[] near = new boolean[GRID_SIZE];
		for (int i = 0; i < GRID_SIZE; i++) {
			if (Double.isNaN(over[i])) continue;
			if (over[i] >= -BAND_SHORT && over[i] <= BAND_LONG) near[i] = true;
			// Pasmo węższe niż krok siatki: leży między dwoma sąsiednimi kątami.
			if (i > 0 && !Double.isNaN(over[i - 1])
					&& Math.min(over[i], over[i - 1]) < -BAND_SHORT && Math.max(over[i], over[i - 1]) > BAND_LONG) {
				near[i] = near[i - 1] = true;
			}
		}

		List<Candidate> candidates = new ArrayList<>();
		for (int i = 0; i < GRID_SIZE; i++) {
			if (!near[i]) continue;
			int j = i;
			while (j + 1 < GRID_SIZE && near[j + 1]) j++;
			scan(terrain, start, yaw, PITCH_MIN + Math.max(i - 1, 0) * GRID, PITCH_MIN + Math.min(j + 1, GRID_SIZE - 1) * GRID,
					target, model, candidates);
			i = j;
		}

		List<Aim> flats = new ArrayList<>(), highs = new ArrayList<>();
		double[] screen = model == Model.MODERN ? TRIANGULAR_SCREEN : GAUSSIAN_SCREEN;
		for (Candidate candidate : candidates) {
			Aim aim = aim(terrain, start, yaw, candidate.pitch(), candidate.width(), candidate.flight(), target, model, apexPitch, screen);
			(aim.flat() ? flats : highs).add(aim);
		}
		Aim flat = best(terrain, start, flats, target, model, apexPitch);
		Aim high = best(terrain, start, highs, target, model, apexPitch);
		if (flat == null && high == null) return null;
		Aim chosen = switch (arc) {
			case FLAT -> flat != null ? flat : high;
			case HIGH -> high != null ? high : flat;
			case AUTO -> flat == null ? high : high == null ? flat : flat.rank() >= high.rank() ? flat : high;
		};
		return new Aim[] {chosen, chosen == flat ? high : flat};
	}

	private static Aim aim(Terrain terrain, Vec3d start, float yaw, float pitch, float width, Flight flight, Target target,
			Model model, float apexPitch, double[] noise) {
		double[] odds = odds(terrain, start, yaw, pitch, target, model, noise);
		return new Aim(yaw, pitch, width, odds[0], odds[1], flight.ticks(), pitch > apexPitch, flight.teleport(),
				stand(terrain, target, flight.teleport()).y());
	}

	/**
	 * Z przesianych kandydatów jednego rodzaju toru: dwóch najlepszych dostaje pełne, osobne losowanie
	 * (przesiew sam z siebie zawyża szansę zwycięzcy), a zwycięzca jeszcze próbę tuż obok swojego kąta.
	 */
	private static Aim best(Terrain terrain, Vec3d start, List<Aim> screened, Target target, Model model, float apexPitch) {
		if (screened.isEmpty()) return null;
		screened.sort((a, b) -> Double.compare(b.rank(), a.rank()));
		double[] noise = model == Model.MODERN ? TRIANGULAR : GAUSSIAN;
		Aim best = null;
		for (Aim rough : screened.subList(0, Math.min(2, screened.size()))) {
			Aim exact = refine(terrain, start, rough, rough.pitch(), target, model, apexPitch, noise);
			if (exact != null && (best == null || exact.rank() > best.rank())) best = exact;
		}
		if (best == null) return null;
		Aim centre = best;
		for (float shift : new float[] {-centre.width() / 6f, centre.width() / 6f}) {
			if (Math.abs(shift) < 0.005f) continue;
			Aim near = refine(terrain, start, centre, centre.pitch() + shift, target, model, apexPitch, noise);
			if (near != null && near.rank() > best.rank()) best = near;
		}
		return best;
	}

	/** Pełne losowanie dla kąta {@code pitch}; null, gdy rzut bez odchylenia nie stawia gracza na celu. */
	private static Aim refine(Terrain terrain, Vec3d start, Aim from, float pitch, Target target, Model model, float apexPitch,
			double[] noise) {
		Flight flight = fly(terrain, start, velocity(from.yaw(), pitch), model, null);
		if (flight == null || !stand(terrain, target, flight.teleport()).onTarget()) return null;
		return aim(terrain, start, from.yaw(), pitch, from.width(), flight, target, model, apexPitch, noise);
	}

	/**
	 * Gęsto sprawdza pasmo kątów lotem z blokami. Kąty, przy których gracz staje na celu, tworzą
	 * ciągi; z każdego ciągu kandydatem jest środek (najdalej od obu granic), a z długich także
	 * punkty bliżej brzegów.
	 */
	private static void scan(Terrain terrain, Vec3d start, float yaw, float lo, float hi, Target target, Model model,
			List<Candidate> out) {
		int count = Math.clamp(Math.round((hi - lo) / PITCH_STEP), 24, 220);
		float step = (hi - lo) / count;
		Flight[] flights = new Flight[count + 1];
		boolean[] ok = new boolean[count + 2];
		for (int k = 0; k <= count; k++) {
			Flight flight = fly(terrain, start, velocity(yaw, lo + k * step), model, null);
			flights[k] = flight;
			ok[k] = flight != null && stand(terrain, target, flight.teleport()).onTarget();
		}
		List<Candidate> found = new ArrayList<>();
		for (int k = 0; k <= count; k++) {
			if (!ok[k]) continue;
			int end = k;
			while (ok[end + 1]) end++;
			int length = end - k + 1;
			float width = length * step;
			int middle = (k + end) / 2;
			found.add(new Candidate(lo + middle * step, width, flights[middle]));
			if (length >= 7) {
				int a = k + length / 5, b = end - length / 5;
				found.add(new Candidate(lo + a * step, width, flights[a]));
				found.add(new Candidate(lo + b * step, width, flights[b]));
			}
			k = end;
		}
		found.sort((a, b) -> Float.compare(b.width(), a.width()));
		out.addAll(found.subList(0, Math.min(found.size(), MAX_CANDIDATES)));
	}

	/** {jaka część rzutów z losowym odchyleniem serwera stawia gracza na celu, jaka środkiem nad celem}. */
	private static double[] odds(Terrain terrain, Vec3d start, float yaw, float pitch, Target target, Model model, double[] noise) {
		Vec3d direction = direction(yaw, pitch);
		int samples = noise.length / 3;
		int hits = 0, centred = 0;
		for (int i = 0; i < samples; i++) {
			Vec3d v = new Vec3d((direction.x + noise[i * 3]) * 1.5, (direction.y + noise[i * 3 + 1]) * 1.5,
					(direction.z + noise[i * 3 + 2]) * 1.5);
			Flight flight = fly(terrain, start, v, model, null);
			if (flight == null) continue;
			Stand stand = stand(terrain, target, flight.teleport());
			if (stand.onTarget()) hits++;
			if (stand.centred()) centred++;
		}
		return new double[] {hits / (double) samples, centred / (double) samples};
	}

	private static float yawTo(double x, double z, Vec3d goal) {
		return (float) (MathHelper.atan2(goal.z - z, goal.x - x) * MathHelper.DEGREES_PER_RADIAN) - 90f;
	}

	/**
	 * Lot bez bloków: o ile perła mija cel w poziomie w chwili, gdy opada przez jego wysokość
	 * (dodatnie = za daleko). NaN, gdy w ogóle nie spada na tę wysokość z góry.
	 */
	private static double overshoot(Vec3d start, Vec3d v, Vec3d goal, Model model) {
		double dx = goal.x - start.x, dz = goal.z - start.z;
		double distance = Math.hypot(dx, dz);
		double speed = (v.x * dx + v.z * dz) / distance, vy = v.y;
		double along = 0.0, y = start.y;
		for (int i = 0; i < MAX_TICKS; i++) {
			if (!model.moveFirst) {
				speed *= DRAG;
				vy = (vy - model.gravity) * DRAG;
			}
			double next = y + vy;
			if (vy < 0 && next <= goal.y) {
				return y < goal.y ? Double.NaN : along + speed * (y - goal.y) / (y - next) - distance;
			}
			along += speed;
			y = next;
			if (model.moveFirst) {
				speed *= DRAG;
				vy = vy * DRAG - model.gravity;
			}
		}
		return Double.NaN;
	}

	// ------------------------------------------------------------------ lot i lądowanie

	/**
	 * Lot z blokami tak jak u serwera. Od 1.21.2: najpierw grawitacja i opór, potem ruch; wcześniej
	 * najpierw ruch. W każdej wersji gracz trafia tam, gdzie perła była przed tickiem uderzenia.
	 */
	private static Flight fly(Terrain terrain, Vec3d pos, Vec3d v, Model model, List<Vec3d> path) {
		double vx = v.x, vy = v.y, vz = v.z;
		if (path != null) path.add(pos);
		for (int tick = 1; tick <= MAX_TICKS; tick++) {
			if (!model.moveFirst) {
				vx *= DRAG;
				vy = (vy - model.gravity) * DRAG;
				vz *= DRAG;
			}
			Vec3d next = new Vec3d(pos.x + vx, pos.y + vy, pos.z + vz);
			BlockHitResult hit = terrain.raycast(pos, next);
			if (hit != null) {
				if (path != null) path.add(hit.getPos());
				return new Flight(pos, hit.getPos(), tick);
			}
			if (next.y < terrain.voidY) return null;
			pos = next;
			if (path != null) path.add(pos);
			if (model.moveFirst) {
				vx *= DRAG;
				vy = vy * DRAG - model.gravity;
				vz *= DRAG;
			}
		}
		return null;
	}

	/**
	 * Na czym stanie gracz przeniesiony w punkt {@code at}: spada prosto w dół, a zatrzymuje go
	 * najwyższy blok pod jego hitboxem, którego wierzch nie jest wyżej niż stopy.
	 */
	private static Stand stand(Terrain terrain, Target target, Vec3d at) {
		double minX = at.x - HALF_WIDTH, maxX = at.x + HALF_WIDTH, minZ = at.z - HALF_WIDTH, maxZ = at.z + HALF_WIDTH;
		int x0 = MathHelper.floor(minX + EDGE), x1 = MathHelper.floor(maxX - EDGE);
		int z0 = MathHelper.floor(minZ + EDGE), z1 = MathHelper.floor(maxZ - EDGE);
		int feet = MathHelper.floor(at.y + EDGE);
		double best = Double.NaN;
		boolean on = false;
		for (int y = feet; y >= feet - MAX_DROP; y--) {
			for (int x = x0; x <= x1; x++) {
				for (int z = z0; z <= z1; z++) {
					VoxelShape shape = terrain.solid(x, y, z);
					if (shape.isEmpty()) continue;
					for (Box box : shape.getBoundingBoxes()) {
						if (x + box.maxX <= minX + EDGE || x + box.minX >= maxX - EDGE
								|| z + box.maxZ <= minZ + EDGE || z + box.minZ >= maxZ - EDGE) {
							continue;
						}
						double top = y + box.maxY;
						// Blok sięgający ponad stopy nie podpiera: gracz jest w nim i spada dalej.
						if (top > at.y + EDGE) continue;
						if (Double.isNaN(best) || top > best + EDGE) {
							best = top;
							on = target.has(x, z, top);
						} else if (top > best - EDGE && target.has(x, z, top)) {
							on = true;
						}
					}
				}
			}
			// Kształty mają najwyżej 1,5 kratki, więc niższe bloki nie sięgną już wyżej.
			if (!Double.isNaN(best) && y + 0.5 <= best) break;
		}
		return new Stand(best, on, on && target.has(MathHelper.floor(at.x), MathHelper.floor(at.z), best));
	}

	/** Skąd lot perły bierze bloki; w grze jest to świat klienta ({@link #blocks}). */
	interface Blocks {
		/** Kształt bloku: kolizji albo (1.8) obrysu. */
		VoxelShape shape(int x, int y, int z, boolean outline);

		/** Czy sekcja 16x16x16 nie ma żadnych bloków. */
		boolean emptySection(int sx, int sy, int sz);

		/** Poniżej tej wysokości perła przepada. */
		double voidY();
	}

	private static Blocks blocks(ClientWorld world) {
		int sectionCount = world.countVerticalSections();
		double voidY = world.getBottomY() - 8.0;
		BlockPos.Mutable cursor = new BlockPos.Mutable();
		return new Blocks() {
			@Override
			public VoxelShape shape(int x, int y, int z, boolean outline) {
				cursor.set(x, y, z);
				BlockState state = world.getBlockState(cursor);
				return outline ? state.getOutlineShape(world, cursor) : state.getCollisionShape(world, cursor);
			}

			@Override
			public boolean emptySection(int sx, int sy, int sz) {
				int index = world.sectionCoordToIndex(sy);
				if (index < 0 || index >= sectionCount) return true;
				WorldChunk chunk = world.getChunkManager().getWorldChunk(sx, sz);
				if (chunk == null) return true;
				ChunkSection section = chunk.getSectionArray()[index];
				return section == null || section.isEmpty();
			}

			@Override
			public double voidY() {
				return voidY;
			}
		};
	}

	/** Bloki widziane przez lot perły, zapamiętane na czas jednego planowania. */
	private static final class Terrain {
		private final Blocks blocks;
		/** 1.8: perła trafia w obrys bloku (także trawę czy pochodnie), nie w kształt kolizji. */
		private final boolean outline;
		private final Long2ObjectOpenHashMap<VoxelShape> hit = new Long2ObjectOpenHashMap<>();
		private final Long2ObjectOpenHashMap<VoxelShape> solid;
		/** Sekcje 16x16x16: 1 = pusta, 2 = są bloki. */
		private final Long2ByteOpenHashMap sections = new Long2ByteOpenHashMap();
		final double voidY;

		Terrain(Blocks blocks, boolean outline) {
			this.blocks = blocks;
			this.outline = outline;
			this.solid = outline ? new Long2ObjectOpenHashMap<>() : hit;
			this.voidY = blocks.voidY();
		}

		private VoxelShape hit(int x, int y, int z) {
			long key = BlockPos.asLong(x, y, z);
			VoxelShape shape = hit.get(key);
			if (shape == null) {
				shape = blocks.shape(x, y, z, outline);
				hit.put(key, shape);
			}
			return shape;
		}

		/** Kształt, na którym staje gracz. */
		VoxelShape solid(int x, int y, int z) {
			if (!outline) return hit(x, y, z);
			long key = BlockPos.asLong(x, y, z);
			VoxelShape shape = solid.get(key);
			if (shape == null) {
				shape = blocks.shape(x, y, z, false);
				solid.put(key, shape);
			}
			return shape;
		}

		private boolean empty(int sx, int sy, int sz) {
			long key = ChunkSectionPos.asLong(sx, sy, sz);
			byte known = sections.get(key);
			if (known == 0) {
				known = (byte) (blocks.emptySection(sx, sy, sz) ? 1 : 2);
				sections.put(key, known);
			}
			return known == 1;
		}

		/** Pierwszy blok na odcinku, tak jak szuka go serwer; null, gdy odcinek jest wolny. */
		BlockHitResult raycast(Vec3d from, Vec3d to) {
			// Większość lotu idzie przez puste sekcje: tam nie ma czego sprawdzać.
			int x0 = section(Math.min(from.x, to.x)), x1 = section(Math.max(from.x, to.x));
			int y0 = section(Math.min(from.y, to.y)), y1 = section(Math.max(from.y, to.y));
			int z0 = section(Math.min(from.z, to.z)), z1 = section(Math.max(from.z, to.z));
			boolean clear = true;
			scan:
			for (int sx = x0; sx <= x1; sx++) {
				for (int sy = y0; sy <= y1; sy++) {
					for (int sz = z0; sz <= z1; sz++) {
						if (!empty(sx, sy, sz)) {
							clear = false;
							break scan;
						}
					}
				}
			}
			if (clear) return null;
			return BlockView.<BlockHitResult, Terrain>raycast(from, to, this, (terrain, pos) -> {
				VoxelShape shape = terrain.hit(pos.getX(), pos.getY(), pos.getZ());
				return shape.isEmpty() ? null : shape.raycast(from, to, pos.toImmutable());
			}, terrain -> null);
		}

		private static int section(double coordinate) {
			return MathHelper.floor(coordinate) >> 4;
		}
	}

	// ------------------------------------------------------------------ rzut

	/** Oczy gracza tak, jak widzi je serwer (1.8: w kucaniu 1,54 zamiast 1,27). */
	private static Vec3d eye(ClientPlayerEntity player, Model model) {
		double eyeY = model == Model.LEGACY && player.isSneaking() ? player.getY() + 1.54 : player.getEyeY();
		return new Vec3d(player.getX(), eyeY, player.getZ());
	}

	/** Skąd startuje perła: 0,1 pod oczami (1.8 dodatkowo przesuwa ją 0,16 w bok, w stronę prawej ręki). */
	private static Vec3d start(Vec3d eye, float yaw, Model model) {
		double y = eye.y - 0.1f;
		if (!model.sideStart) return new Vec3d(eye.x, y, eye.z);
		return new Vec3d(eye.x - MathHelper.cos(yaw * RAD) * 0.16f, y, eye.z - MathHelper.sin(yaw * RAD) * 0.16f);
	}

	/** Prędkość perły tuż po rzucie, bez losowego odchylenia: 1,5 w kierunku patrzenia. */
	private static Vec3d velocity(float yaw, float pitch) {
		return direction(yaw, pitch).multiply(1.5);
	}

	private static Vec3d direction(float yaw, float pitch) {
		return new Vec3d(
				-MathHelper.sin(yaw * RAD) * MathHelper.cos(pitch * RAD),
				-MathHelper.sin(pitch * RAD),
				MathHelper.cos(yaw * RAD) * MathHelper.cos(pitch * RAD)).normalize();
	}

	private static void message(ClientPlayerEntity player, String key) {
		player.sendMessage(Text.translatable(key).formatted(Formatting.YELLOW), true);
	}
}
