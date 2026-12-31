package pl.vsake.pvptricks;

import java.util.ArrayList;
import java.util.List;
import java.util.function.DoubleFunction;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ChargedProjectiles;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Celownik łuku: kropka w miejscu, w które trzeba teraz wycelować, żeby strzała trafiła biegnącego gracza.
 * Uwzględnia opad strzały, naciąg, twój ruch, ruch celu i ping. Mod tylko rysuje, celujesz i strzelasz sam.
 *
 * Ruch strzały jak w AbstractArrow.tick: przesunięcie o prędkość, potem opór 0,99 i grawitacja 0,05.
 */
public final class BowAim {
	private static final double DRAG = 0.99;
	private static final double GRAVITY = 0.05;
	private static final double MAX_FLIGHT = 90;
	private static final double RANGE = 120;
	/** Pozycje innych graczy gra wygładza, więc widać je o tyle ticków za późno. */
	private static final double INTERPOLATION = 2;
	private static final int HISTORY = 5;
	private static final int DOT = 0xFFFFAA33, READY = 0xFF55FF55, BLOCKED = 0xFFAAAAAA;
	private static final int PATH = 0xB0FFFFFF;

	/** @param dir kierunek strzału, @param time czas lotu w tickach */
	public record Shot(Vec3 dir, double time) {
	}

	private static Player target;
	private static final Vec3[] TRAIL = new Vec3[HISTORY];
	private static int trail;
	private static boolean blocked;
	private static boolean ready;
	private static List<Vec3> path = List.of();

	private BowAim() {
	}

	// ------------------------------------------------------------------ wzory, bez klas świata

	/** Suma 1 + 0,99 + 0,99^2 + ... z {@code t} składników: droga przy prędkości początkowej 1. */
	static double reach(double t) {
		return (1 - Math.pow(DRAG, t)) / (1 - DRAG);
	}

	/** O ile strzała spadnie przez {@code t} ticków. */
	static double drop(double t) {
		return GRAVITY / (1 - DRAG) * (t - reach(t));
	}

	/**
	 * Kierunek, w którym strzała o danej prędkości trafi cel, gdziekolwiek on wtedy będzie.
	 * @param carry ruch strzelca, który gra dolicza strzale
	 * @param targetAt gdzie będzie cel po tylu tickach lotu
	 * @return najszybszy (płaski) strzał albo null, gdy strzała nie doleci
	 */
	static Shot solve(Vec3 start, Vec3 carry, double speed, DoubleFunction<Vec3> targetAt) {
		double low = 0, step = 0.5;
		for (double t = step; t <= MAX_FLIGHT; t += step) {
			if (miss(start, carry, speed, targetAt, t) < 0) {
				low = t;
				continue;
			}
			double high = t;
			for (int i = 0; i < 24; i++) {
				double mid = (low + high) / 2;
				if (miss(start, carry, speed, targetAt, mid) < 0) low = mid;
				else high = mid;
			}
			Vec3 need = need(start, carry, targetAt, high);
			return need.lengthSqr() < 1.0e-9 ? null : new Shot(need.normalize(), high);
		}
		return null;
	}

	/** Droga, którą sam naciąg musi pokryć przez {@code t} ticków (bez opadu i ruchu strzelca). */
	private static Vec3 need(Vec3 start, Vec3 carry, DoubleFunction<Vec3> targetAt, double t) {
		return targetAt.apply(t).subtract(start).add(0, drop(t), 0).subtract(carry.scale(reach(t)));
	}

	/** Ujemne: strzała jeszcze nie dolatuje. */
	private static double miss(Vec3 start, Vec3 carry, double speed, DoubleFunction<Vec3> targetAt, double t) {
		return speed * reach(t) - need(start, carry, targetAt, t).length();
	}

	// ------------------------------------------------------------------ gra

	/** Prędkość strzały z tego, co trzymasz; 0, gdy nie ma czym strzelić. */
	static float speed(LocalPlayer p) {
		for (InteractionHand hand : InteractionHand.values()) {
			ItemStack s = p.getItemInHand(hand);
			boolean using = p.isUsingItem() && p.getUsedItemHand() == hand;
			if (s.getItem() instanceof BowItem) {
				// Bez naciągu pokazuje pełny strzał, przy naciąganiu to, co wyleciałoby teraz.
				if (!using) return 3f;
				return 3f * Math.max(0.1f, BowItem.getPowerForTime(p.getTicksUsingItem()));
			}
			if (s.getItem() instanceof CrossbowItem) {
				ChargedProjectiles loaded = s.get(DataComponents.CHARGED_PROJECTILES);
				if (loaded != null && loaded.contains(Items.FIREWORK_ROCKET)) return 0f;
				if (CrossbowItem.isCharged(s) || using) return 3.15f;
			}
			if (s.is(Items.TRIDENT) && using) return 2.5f;
		}
		return 0f;
	}

	private static Vec3 start(LocalPlayer p) {
		return new Vec3(p.getX(), p.getEyeY() - 0.1, p.getZ());
	}

	/** Serwer dolicza strzale ruch strzelca (w pionie tylko w powietrzu). */
	private static Vec3 carry(LocalPlayer p) {
		return new Vec3(p.getX() - p.xo, p.onGround() ? 0 : p.getY() - p.yo, p.getZ() - p.zo);
	}

	public static void tick(Minecraft client) {
		LocalPlayer p = client.player;
		ClientLevel world = client.level;
		float speed;
		if (!PvpTricksMod.config.bowAim || p == null || world == null || (speed = speed(p)) <= 0f) {
			reset();
			return;
		}
		Player old = target;
		target = pick(world, p);
		if (target != old) trail = 0;
		if (target != null) TRAIL[trail++ % HISTORY] = target.position();

		Vec3 look = p.getViewVector(1f);
		path = PvpTricksMod.config.bowAimPath && !(p.isUsingItem() && speed < 0.4f)
				? fly(world, p, look.scale(speed).add(carry(p))) : List.of();
		blocked = ready = false;
		if (target == null) return;
		Shot shot = shot(client, p, speed, target.position());
		if (shot == null) return;
		blocked = blocked(world, p, shot, speed);
		// Trafi, jeśli przy obecnym patrzeniu strzała minie środek celu bliżej niż połowa jego szerokości.
		double off = look.subtract(shot.dir()).length() * target.distanceTo(p);
		ready = !blocked && off < target.getBbWidth() * 0.5 + 0.1;
	}

	/** Przeciwnik najbliżej celownika, do 35 stopni. */
	private static Player pick(ClientLevel world, LocalPlayer p) {
		Vec3 eye = p.getEyePosition(), look = p.getViewVector(1f);
		Player best = null;
		double bestCos = Math.cos(Math.toRadians(35));
		for (Player other : world.players()) {
			double d = other.distanceToSqr(p);
			if (d > RANGE * RANGE || d < 4 || !Util.isEnemy(p, other)) continue;
			double cos = other.getBoundingBox().getCenter().subtract(eye).normalize().dot(look);
			// Trzyma się obecnego celu, póki ktoś inny nie jest wyraźnie bliżej celownika.
			if (other == target) cos += 0.01;
			if (cos > bestCos) {
				bestCos = cos;
				best = other;
			}
		}
		return best;
	}

	/** Średni ruch celu z ostatnich ticków: pojedyncze pakiety skaczą. */
	private static Vec3 velocity() {
		int n = Math.min(trail, HISTORY);
		if (n < 2) return Vec3.ZERO;
		Vec3 last = TRAIL[(trail - 1) % HISTORY], first = TRAIL[(trail - n) % HISTORY];
		return last.subtract(first).scale(1.0 / (n - 1));
	}

	private static Shot shot(Minecraft client, LocalPlayer p, float speed, Vec3 from) {
		Vec3 v = velocity();
		double late = Util.rttTicks(client) + INTERPOLATION;
		boolean ground = target.onGround() || Math.abs(v.y) < 0.01;
		double half = target.getBbHeight() * 0.55;
		double floor = ground ? from.y : floorUnder(client.level, target, from);
		return solve(start(p), carry(p), speed, t -> {
			double ahead = late + t;
			double y = ground ? from.y : Math.max(floor, from.y + fallBy(v.y, ahead));
			return new Vec3(from.x + v.x * ahead, y + half, from.z + v.z * ahead);
		});
	}

	/** Zmiana wysokości gracza w powietrzu po {@code t} tickach (grawitacja 0,08, opór 0,98). */
	static double fallBy(double vy, double t) {
		double s = (1 - Math.pow(0.98, t)) / 0.02;
		return vy * s - 0.08 * 0.98 / 0.02 * (t - s);
	}

	private static double floorUnder(ClientLevel world, Player who, Vec3 from) {
		BlockHitResult hit = world.clip(new ClipContext(from.add(0, 0.1, 0), from.add(0, -24, 0), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, who));
		return hit.getType() == HitResult.Type.MISS ? from.y - 24 : hit.getLocation().y;
	}

	private static boolean blocked(ClientLevel world, LocalPlayer p, Shot shot, float speed) {
		Vec3 pos = start(p), v = shot.dir().scale(speed).add(carry(p));
		// Ostatni kawałek pomijamy: cel sam stoi przy ziemi albo ścianie.
		for (int i = 0; i < (int) shot.time() - 1; i++) {
			Vec3 to = pos.add(v);
			if (world.clip(new ClipContext(pos, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p)).getType() != HitResult.Type.MISS) return true;
			pos = to;
			v = v.scale(DRAG).add(0, -GRAVITY, 0);
		}
		return false;
	}

	/** Tor strzały wystrzelonej teraz, do pierwszego bloku. */
	private static List<Vec3> fly(ClientLevel world, LocalPlayer p, Vec3 v) {
		List<Vec3> out = new ArrayList<>();
		Vec3 pos = start(p);
		out.add(pos);
		for (int i = 0; i < 100 && pos.y > world.getMinY() - 8; i++) {
			Vec3 to = pos.add(v);
			BlockHitResult hit = world.clip(new ClipContext(pos, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p));
			out.add(hit.getType() == HitResult.Type.MISS ? to : hit.getLocation());
			if (hit.getType() != HitResult.Type.MISS) break;
			pos = to;
			v = v.scale(DRAG).add(0, -GRAVITY, 0);
		}
		return out;
	}

	/** Co klatkę: kropka liczona z wygładzonej pozycji celu, żeby płynęła razem z nim. */
	public static void frame(Entity focused, float tickProgress) {
		Minecraft client = Minecraft.getInstance();
		LocalPlayer p = client.player;
		if (!PvpTricksMod.config.bowAim || p == null || focused != p || client.level == null) return;
		try {
			for (int i = 2; i < path.size(); i++) Gizmos.line(path.get(i - 1), path.get(i), PATH, 2f);
			if (path.size() > 2) {
				Vec3 end = path.get(path.size() - 1);
				Gizmos.cuboid(AABB.ofSize(end, 0.2, 0.2, 0.2), GizmoStyle.stroke(PATH, 2f));
			}
			float speed = speed(p);
			if (target == null || speed <= 0f || !target.isAlive()) return;
			Shot shot = shot(client, p, speed, target.getPosition(tickProgress));
			if (shot == null) return;
			Vec3 eye = p.getEyePosition(tickProgress);
			double away = Math.min(target.distanceTo(p), 40);
			diamond(eye.add(shot.dir().scale(away)), shot.dir(), away * 0.012, blocked ? BLOCKED : ready ? READY : DOT);
		} catch (IllegalStateException e) {
			// Poza klatką renderowania gra nie przyjmuje rysunków.
		}
	}

	/** Romb przodem do ciebie; rośnie z odległością, więc na ekranie ma zawsze tyle samo. */
	private static void diamond(Vec3 at, Vec3 look, double size, int color) {
		Vec3 right = Math.abs(look.y) > 0.99 ? new Vec3(1, 0, 0) : new Vec3(-look.z, 0, look.x).normalize();
		Vec3 up = right.cross(look).normalize().scale(size);
		right = right.scale(size);
		Gizmos.rect(at.add(up), at.add(right), at.subtract(up), at.subtract(right),
				GizmoStyle.strokeAndFill(0xFF101010, 3f, color)).setAlwaysOnTop();
	}

	public static void reset() {
		target = null;
		trail = 0;
		blocked = ready = false;
		path = List.of();
	}
}
