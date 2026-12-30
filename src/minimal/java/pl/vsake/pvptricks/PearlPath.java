package pl.vsake.pvptricks;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.Direction;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.throwableitemprojectile.ThrownEnderpearl;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Rysuje w świecie tor lotu perły i miejsce upadku: z perłą w ręce dla aktualnego celowania,
 * a dla własnych pereł już w locie - z ich pozycji i prędkości. Ten sam ruch co ThrownEntity.tick:
 * grawitacja 0.03, opór 0.99, potem przesunięcie. Rysowane co klatkę liniami gry (GizmoDrawing).
 *
 * Wersja minimalistyczna: tor liczy się od nowa tylko po zmianie celowania albo pozycji (najwyżej 125 razy
 * na sekundę) i co tick ze względu na zmiany w świecie, a sam rozrzut dwa razy rzadziej.
 */
public final class PearlPath {
	private static final float RAD = (float) (Math.PI / 180.0);
	private static final int MAX_TICKS = 300;
	private static final float LINE_WIDTH = 2.5f;
	private static final int AIM = 0x33FFCC;
	private static final int FLYING = 0xFFAA33;

	/** Największe losowe odchylenie kierunku rzutu na każdej osi (ProjectileEntity.calculateVelocity). */
	private static final double SPREAD = 0.0172275;
	/** Odchylenie, w którym mieści się ok. 90% rzutów. */
	private static final double SPREAD_SHOWN = SPREAD * 0.75;
	private static final long SPREAD_REFRESH_NANOS = 100_000_000L;
	/** Najkrótszy odstęp między przeliczeniami toru, gdy ruszasz myszą. */
	private static final long AIM_MIN_NANOS = 8_000_000L;
	/** Po tylu nanosekundach tor liczy się od nowa także bez ruchu (ktoś mógł postawić blok). */
	private static final long AIM_MAX_NANOS = 50_000_000L;

	private record Path(List<Vec3> points, BlockHitResult landing) {
	}

	/** Tor rzuconej perły, policzony raz z danych z jej pojawienia się. */
	private record Flight(Path path, int firstAge) {
	}

	/** Ostatnio policzony tor celowania i dane, z których powstał. */
	private record Aim(ClientLevel world, float yaw, float pitch, Vec3 start, Vec3 shooter, Path path, long time) {
	}

	private static Aim lastAim;

	private static final Map<Integer, Flight> FLIGHTS = new HashMap<>();
	/** Miejsce upadku dla perły trzymanej w ręce; null, gdy nie ma czego pokazać. */
	private static Vec3 aimed;
	private static float spreadRadius = 0.5f;
	private static long spreadTime;

	private PearlPath() {
	}

	/** Z Camera.update: w tym momencie gra przyjmuje linie do narysowania w bieżącej klatce. */
	public static void frame(Entity focused, float tickProgress) {
		aimed = null;
		Minecraft client = Minecraft.getInstance();
		LocalPlayer player = client.player;
		ClientLevel world = client.level;
		if (player == null || world == null || focused != player || !PvpTricksMod.config.pearlPath) {
			FLIGHTS.clear();
			lastAim = null;
			return;
		}

		try {
			if (player.getMainHandItem().is(Items.ENDER_PEARL) || player.getOffhandItem().is(Items.ENDER_PEARL)) {
				drawAim(world, player);
			} else {
				lastAim = null;
			}

			Set<Integer> alive = null;
			for (Entity entity : world.entitiesForRendering()) {
				if (!(entity instanceof ThrownEnderpearl pearl) || !pearl.isAlive() || pearl.getOwner() != player) continue;
				if (alive == null) alive = new HashSet<>();
				alive.add(pearl.getId());
				// Pozycja i prędkość z pojawienia się perły to dokładnie to, z czego liczy serwer (już z rozrzutem).
				// Liczone raz: późniejsza pozycja u klienta jest wygładzana i nie pasuje do prędkości.
				Flight flight = FLIGHTS.computeIfAbsent(pearl.getId(),
						id -> new Flight(simulate(world, player, pearl.position(), pearl.getDeltaMovement()), pearl.tickCount));
				List<Vec3> points = flight.path().points();
				int next = Math.min(pearl.tickCount - flight.firstAge() + 1, points.size() - 1);
				Vec3 from = pearl.getPosition(tickProgress);
				for (int i = next; i < points.size(); i++) {
					Gizmos.line(from, points.get(i), 0xFF000000 | FLYING, LINE_WIDTH);
					from = points.get(i);
				}
				marker(flight.path().landing(), FLYING, 0.5f);
			}
			if (alive == null) FLIGHTS.clear();
			else FLIGHTS.keySet().retainAll(alive);
		} catch (IllegalStateException e) {
			// Poza klatką renderowania gra nie przyjmuje linii - nic nie rysujemy.
		}
	}

	private static void drawAim(ClientLevel world, LocalPlayer player) {
		float yaw = player.getYRot(), pitch = player.getXRot();
		Vec3 direction = new Vec3(
				-Mth.sin(yaw * RAD) * Mth.cos(pitch * RAD),
				-Mth.sin(pitch * RAD),
				Mth.cos(yaw * RAD) * Mth.cos(pitch * RAD)).normalize();
		// Serwer dolicza ruch rzucającego (w pionie tylko w powietrzu).
		Vec3 shooter = new Vec3(
				player.getX() - player.xo,
				player.onGround() ? 0.0 : player.getY() - player.yo,
				player.getZ() - player.zo);
		// Perła startuje z pozycji, którą serwer ma w chwili rzutu - nie z wygładzonej pozycji kamery.
		Vec3 start = new Vec3(player.getX(), player.getEyeY() - 0.1f, player.getZ());

		long now = System.nanoTime();
		Aim aim = lastAim;
		boolean same = aim != null && aim.world() == world && aim.yaw() == yaw && aim.pitch() == pitch
				&& aim.start().equals(start) && aim.shooter().equals(shooter);
		if (aim == null || aim.world() != world || now - aim.time() >= (same ? AIM_MAX_NANOS : AIM_MIN_NANOS)) {
			aim = new Aim(world, yaw, pitch, start, shooter, simulate(world, player, start, direction.scale(1.5).add(shooter)), now);
			lastAim = aim;
		}
		Path path = aim.path();
		List<Vec3> points = path.points();
		// Pierwszy odcinek zaczyna się w oczach gracza, więc tor rysujemy od drugiego punktu.
		for (int i = 2; i < points.size(); i++) {
			Gizmos.line(points.get(i - 1), points.get(i), 0xFF000000 | AIM, LINE_WIDTH);
		}
		if (path.landing() == null) return;
		aimed = path.landing().getLocation();

		// Gra losuje rozrzut każdego rzutu, więc dokładnego punktu przed rzutem nie ma.
		// Okrąg pokazuje, jak daleko od środka przesuwają go odchylenia na każdej z osi.
		if (now - spreadTime > SPREAD_REFRESH_NANOS) {
			spreadTime = now;
			double radius = 0.3;
			for (Direction axis : Direction.values()) {
				Vec3 bent = direction.add(Vec3.atLowerCornerOf(axis.getUnitVec3i()).scale(SPREAD_SHOWN)).scale(1.5).add(shooter);
				BlockHitResult hit = simulate(world, player, start, bent).landing();
				if (hit != null) radius = Math.max(radius, hit.getLocation().distanceTo(aimed));
			}
			spreadRadius = (float) Math.min(radius, 4.0);
		}
		marker(path.landing(), AIM, spreadRadius);
	}

	/** Gdzie spadnie perła rzucona teraz pod danym kątem (tak jak liczy podgląd), albo null. */
	static BlockHitResult landing(ClientLevel world, LocalPlayer player, float yaw, float pitch) {
		Vec3 direction = new Vec3(
				-Mth.sin(yaw * RAD) * Mth.cos(pitch * RAD),
				-Mth.sin(pitch * RAD),
				Mth.cos(yaw * RAD) * Mth.cos(pitch * RAD)).normalize();
		Vec3 shooter = new Vec3(
				player.getX() - player.xo,
				player.onGround() ? 0.0 : player.getY() - player.yo,
				player.getZ() - player.zo);
		Vec3 start = new Vec3(player.getX(), player.getEyeY() - 0.1f, player.getZ());
		return simulate(world, player, start, direction.scale(1.5).add(shooter)).landing();
	}

	private static Path simulate(ClientLevel world, LocalPlayer player, Vec3 pos, Vec3 velocity) {
		List<Vec3> points = new ArrayList<>();
		points.add(pos);
		for (int i = 0; i < MAX_TICKS; i++) {
			velocity = velocity.add(0.0, -0.03, 0.0).scale(0.99);
			Vec3 next = pos.add(velocity);
			BlockHitResult hit = world.clip(new ClipContext(
					pos, next, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
			if (hit.getType() != HitResult.Type.MISS) {
				points.add(hit.getLocation());
				return new Path(points, hit);
			}
			if (next.y < world.getMinY() - 8) break;
			points.add(next);
			pos = next;
		}
		return new Path(points, null);
	}

	/** Znacznik miejsca upadku; widać go także przez bloki, żeby nie znikał za górką. */
	private static void marker(BlockHitResult landing, int rgb, float radius) {
		if (landing == null) return;
		int line = 0xFF000000 | rgb;
		Vec3 spot = landing.getLocation();
		Direction side = landing.getDirection();
		GizmoStyle style = GizmoStyle.strokeAndFill(line, LINE_WIDTH, 0x50000000 | rgb);
		if (side.getAxis() == Direction.Axis.Y) {
			Vec3 center = spot.add(0.0, side == Direction.UP ? 0.02 : -0.02, 0.0);
			Gizmos.circle(center, radius, style).setAlwaysOnTop();
			Gizmos.circle(center, 0.12f, GizmoStyle.fill(line)).setAlwaysOnTop();
		} else {
			// Na ścianie: płaski kwadrat przylegający do trafionej strony bloku.
			double nx = side.getStepX(), nz = side.getStepZ();
			Vec3 center = spot.add(nx * 0.02, 0.0, nz * 0.02);
			double hx = nx != 0.0 ? 0.01 : radius, hz = nz != 0.0 ? 0.01 : radius;
			Gizmos.cuboid(new AABB(center.x - hx, center.y - radius, center.z - hz, center.x + hx, center.y + radius, center.z + hz), style)
					.setAlwaysOnTop();
		}
	}

	/** Pod celownikiem: odległość do miejsca upadku perły trzymanej w ręce. */
	public static void render(GuiGraphicsExtractor context, Minecraft client) {
		Vec3 spot = aimed;
		if (spot == null || client.player == null) return;
		String distance = String.format(Locale.ROOT, "%.1f", Math.sqrt(client.player.distanceToSqr(spot)));
		context.centeredText(client.font, Component.translatable("pvptricks.pearlpath.distance", distance),
				context.guiWidth() / 2, context.guiHeight() / 2 + 24, 0xFF33FFCC);
	}
}
