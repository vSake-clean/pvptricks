package pl.vsake.pvptricks;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.render.DrawStyle;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.Entity;
import net.minecraft.entity.projectile.thrown.EnderPearlEntity;
import net.minecraft.item.Items;
import net.minecraft.text.Text;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;
import net.minecraft.world.debug.gizmo.GizmoDrawing;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Rysuje w świecie tor lotu perły i miejsce upadku: z perłą w ręce dla aktualnego celowania,
 * a dla własnych pereł już w locie - z ich pozycji i prędkości. Ten sam ruch co ThrownEntity.tick:
 * grawitacja 0.03, opór 0.99, potem przesunięcie. Rysowane co klatkę liniami gry (GizmoDrawing).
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
	private static final long SPREAD_REFRESH_NANOS = 50_000_000L;

	private record Path(List<Vec3d> points, BlockHitResult landing) {
	}

	/** Tor rzuconej perły, policzony raz z danych z jej pojawienia się. */
	private record Flight(Path path, int firstAge) {
	}

	private static final Map<Integer, Flight> FLIGHTS = new HashMap<>();
	/** Miejsce upadku dla perły trzymanej w ręce; null, gdy nie ma czego pokazać. */
	private static Vec3d aimed;
	private static float spreadRadius = 0.5f;
	private static long spreadTime;

	private PearlPath() {
	}

	/** Z Camera.update: w tym momencie gra przyjmuje linie do narysowania w bieżącej klatce. */
	public static void frame(Entity focused, float tickProgress) {
		aimed = null;
		MinecraftClient client = MinecraftClient.getInstance();
		ClientPlayerEntity player = client.player;
		ClientWorld world = client.world;
		if (player == null || world == null || focused != player || !PvpTricksMod.config.pearlPath) {
			FLIGHTS.clear();
			return;
		}

		try {
			if (player.getMainHandStack().isOf(Items.ENDER_PEARL) || player.getOffHandStack().isOf(Items.ENDER_PEARL)) {
				drawAim(world, player);
			}

			Set<Integer> alive = new HashSet<>();
			for (Entity entity : world.getEntities()) {
				if (!(entity instanceof EnderPearlEntity pearl) || !pearl.isAlive() || pearl.getOwner() != player) continue;
				alive.add(pearl.getId());
				// Pozycja i prędkość z pojawienia się perły to dokładnie to, z czego liczy serwer (już z rozrzutem).
				// Liczone raz: późniejsza pozycja u klienta jest wygładzana i nie pasuje do prędkości.
				Flight flight = FLIGHTS.computeIfAbsent(pearl.getId(),
						id -> new Flight(simulate(world, player, pearl.getEntityPos(), pearl.getVelocity()), pearl.age));
				List<Vec3d> points = flight.path().points();
				int next = Math.min(pearl.age - flight.firstAge() + 1, points.size() - 1);
				Vec3d from = pearl.getLerpedPos(tickProgress);
				for (int i = next; i < points.size(); i++) {
					GizmoDrawing.line(from, points.get(i), 0xFF000000 | FLYING, LINE_WIDTH);
					from = points.get(i);
				}
				marker(flight.path().landing(), FLYING, 0.5f);
			}
			FLIGHTS.keySet().retainAll(alive);
		} catch (IllegalStateException e) {
			// Poza klatką renderowania gra nie przyjmuje linii - nic nie rysujemy.
		}
	}

	private static void drawAim(ClientWorld world, ClientPlayerEntity player) {
		float yaw = player.getYaw(), pitch = player.getPitch();
		Vec3d direction = new Vec3d(
				-MathHelper.sin(yaw * RAD) * MathHelper.cos(pitch * RAD),
				-MathHelper.sin(pitch * RAD),
				MathHelper.cos(yaw * RAD) * MathHelper.cos(pitch * RAD)).normalize();
		// Serwer dolicza ruch rzucającego (w pionie tylko w powietrzu).
		Vec3d shooter = new Vec3d(
				player.getX() - player.lastX,
				player.isOnGround() ? 0.0 : player.getY() - player.lastY,
				player.getZ() - player.lastZ);
		// Perła startuje z pozycji, którą serwer ma w chwili rzutu - nie z wygładzonej pozycji kamery.
		Vec3d start = new Vec3d(player.getX(), player.getEyeY() - 0.1f, player.getZ());

		Path path = simulate(world, player, start, direction.multiply(1.5).add(shooter));
		List<Vec3d> points = path.points();
		// Pierwszy odcinek zaczyna się w oczach gracza, więc tor rysujemy od drugiego punktu.
		for (int i = 2; i < points.size(); i++) {
			GizmoDrawing.line(points.get(i - 1), points.get(i), 0xFF000000 | AIM, LINE_WIDTH);
		}
		if (path.landing() == null) return;
		aimed = path.landing().getPos();

		// Gra losuje rozrzut każdego rzutu, więc dokładnego punktu przed rzutem nie ma.
		// Okrąg pokazuje, jak daleko od środka przesuwają go odchylenia na każdej z osi.
		long now = System.nanoTime();
		if (now - spreadTime > SPREAD_REFRESH_NANOS) {
			spreadTime = now;
			double radius = 0.3;
			for (Direction axis : Direction.values()) {
				Vec3d bent = direction.add(Vec3d.of(axis.getVector()).multiply(SPREAD_SHOWN)).multiply(1.5).add(shooter);
				BlockHitResult hit = simulate(world, player, start, bent).landing();
				if (hit != null) radius = Math.max(radius, hit.getPos().distanceTo(aimed));
			}
			spreadRadius = (float) Math.min(radius, 4.0);
		}
		marker(path.landing(), AIM, spreadRadius);
	}

	/** Gdzie spadnie perła rzucona teraz pod danym kątem (tak jak liczy podgląd), albo null. */
	static BlockHitResult landing(ClientWorld world, ClientPlayerEntity player, float yaw, float pitch) {
		Vec3d direction = new Vec3d(
				-MathHelper.sin(yaw * RAD) * MathHelper.cos(pitch * RAD),
				-MathHelper.sin(pitch * RAD),
				MathHelper.cos(yaw * RAD) * MathHelper.cos(pitch * RAD)).normalize();
		Vec3d shooter = new Vec3d(
				player.getX() - player.lastX,
				player.isOnGround() ? 0.0 : player.getY() - player.lastY,
				player.getZ() - player.lastZ);
		Vec3d start = new Vec3d(player.getX(), player.getEyeY() - 0.1f, player.getZ());
		return simulate(world, player, start, direction.multiply(1.5).add(shooter)).landing();
	}

	private static Path simulate(ClientWorld world, ClientPlayerEntity player, Vec3d pos, Vec3d velocity) {
		List<Vec3d> points = new ArrayList<>();
		points.add(pos);
		for (int i = 0; i < MAX_TICKS; i++) {
			velocity = velocity.add(0.0, -0.03, 0.0).multiply(0.99);
			Vec3d next = pos.add(velocity);
			BlockHitResult hit = world.raycast(new RaycastContext(
					pos, next, RaycastContext.ShapeType.COLLIDER, RaycastContext.FluidHandling.NONE, player));
			if (hit.getType() != HitResult.Type.MISS) {
				points.add(hit.getPos());
				return new Path(points, hit);
			}
			if (next.y < world.getBottomY() - 8) break;
			points.add(next);
			pos = next;
		}
		return new Path(points, null);
	}

	/** Znacznik miejsca upadku; widać go także przez bloki, żeby nie znikał za górką. */
	private static void marker(BlockHitResult landing, int rgb, float radius) {
		if (landing == null) return;
		int line = 0xFF000000 | rgb;
		Vec3d spot = landing.getPos();
		Direction side = landing.getSide();
		DrawStyle style = DrawStyle.filledAndStroked(line, LINE_WIDTH, 0x50000000 | rgb);
		if (side.getAxis() == Direction.Axis.Y) {
			Vec3d center = spot.add(0.0, side == Direction.UP ? 0.02 : -0.02, 0.0);
			GizmoDrawing.circle(center, radius, style).ignoreOcclusion();
			GizmoDrawing.circle(center, 0.12f, DrawStyle.filled(line)).ignoreOcclusion();
		} else {
			// Na ścianie: płaski kwadrat przylegający do trafionej strony bloku.
			double nx = side.getOffsetX(), nz = side.getOffsetZ();
			Vec3d center = spot.add(nx * 0.02, 0.0, nz * 0.02);
			double hx = nx != 0.0 ? 0.01 : radius, hz = nz != 0.0 ? 0.01 : radius;
			GizmoDrawing.box(new Box(center.x - hx, center.y - radius, center.z - hz, center.x + hx, center.y + radius, center.z + hz), style)
					.ignoreOcclusion();
		}
	}

	/** Pod celownikiem: odległość do miejsca upadku perły trzymanej w ręce. */
	public static void render(DrawContext context, MinecraftClient client) {
		Vec3d spot = aimed;
		if (spot == null || client.player == null) return;
		String distance = String.format(Locale.ROOT, "%.1f", Math.sqrt(client.player.squaredDistanceTo(spot)));
		context.drawCenteredTextWithShadow(client.textRenderer, Text.translatable("pvptricks.pearlpath.distance", distance),
				context.getScaledWindowWidth() / 2, context.getScaledWindowHeight() / 2 + 24, 0xFF33FFCC);
	}
}
