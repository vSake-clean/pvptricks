package pl.vsake.pvptricks;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.decoration.ArmorStandEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

import java.util.Random;

/**
 * Wsparcie celowania. Co klatkę (z Mouse.tick, zaraz po ruchu myszy) dokłada do obrotu kamery
 * całe kroki myszy: obrót o tyle, o ile gra obraca kamerę za jeden krok myszy przy twojej czułości,
 * wołany tą samą funkcją co prawdziwy ruch myszy. Kamera nigdy nie stoi więc pod kątem, którego
 * mysz nie umiałaby ustawić, a serwer dostaje obroty z tej samej siatki co przy graniu ręką.
 *
 * <ul>
 * <li><b>Pomoc</b>: celownik jest przyciągany do hitboxu celu; gdy już jest na hitboxie, nic się nie dzieje.
 * Siła ustala, jak szybko przyciąga. Opcjonalnie tylko przy trzymanym ataku.</li>
 * <li><b>Celuje za mnie</b>: celownik trzyma się klatki piersiowej celu; siła ustala płynność.</li>
 * </ul>
 *
 * Ruch nie jest mechaniczny: po złapaniu nowego celu mija chwila reakcji, tempo narasta i faluje,
 * punkt celowania wędruje po hitboxie, a przy "tylko gdy ruszam myszą" mod dokłada najwyżej
 * wielokrotność twojego własnego ruchu - nieruchoma mysz to nieruchoma kamera.
 */
public final class AimAssist {
	/** Jak długo po kliknięciu ataku pomoc jeszcze działa (tryb "tylko przy ataku"). */
	private static final long ATTACK_GRACE_NANOS = 400_000_000L;
	/** Tyle sekund liczy się jeszcze twój ostatni ruch myszy. */
	private static final double MOUSE_MEMORY = 0.09;
	/** Po chwili reakcji tempo dochodzi do pełnego w tyle sekund. */
	private static final double RAMP = 0.12;
	/** Częstości (rad/s) wolnego falowania: punkt celowania x/y/z, głębokość w hitboxie, tempo. */
	private static final double[] SLOW = {2.1, 2.9, 1.7, 2.4, 3.3};
	private static final double[] FAST = {5.3, 6.1, 4.7, 7.0, 8.2};
	private static final Random RANDOM = new Random();

	private static long lastFrame;
	private static long lastAttack;
	private static int targetId = -1;
	private static long acquired;
	private static double reaction;
	/** Ułamki kroku myszy, które jeszcze nie złożyły się na cały krok. */
	private static double restX, restY;
	/** Wygładzona prędkość twojej myszy, w krokach na sekundę. */
	private static double mouseSpeed;
	private static final double[] phase = new double[SLOW.length];

	/** Ile całych kroków myszy mod dołożył w ostatniej klatce (do testów). */
	public static int lastStepX, lastStepY;

	private AimAssist() {
	}

	public static void onAttackPressed() {
		lastAttack = System.nanoTime();
	}

	public static void reset() {
		targetId = -1;
		restX = restY = 0.0;
	}

	/**
	 * O ile stopni gra obraca kamerę za jeden krok myszy: ten sam wzór co w Mouse.updateMouse
	 * (czułość, a przez lunetę osiem razy wolniej) razy 0,15 z changeLookDirection.
	 */
	public static double stepDegrees(MinecraftClient client, ClientPlayerEntity player) {
		return mouseFactor(client, player) * 0.15;
	}

	private static double mouseFactor(MinecraftClient client, ClientPlayerEntity player) {
		double d = client.options.getMouseSensitivity().getValue() * 0.6F + 0.2F;
		double e = d * d * d;
		return client.options.getPerspective().isFirstPerson() && player.isUsingSpyglass() ? e : e * 8.0;
	}

	/**
	 * Koniec Mouse.tick: raz na klatkę.
	 *
	 * @param mouseDx o ile kroków przesunęła się w tej klatce twoja mysz
	 */
	public static void frame(MinecraftClient client, double mouseDx, double mouseDy) {
		lastStepX = lastStepY = 0;
		long now = System.nanoTime();
		double dt = lastFrame == 0 ? 0.0 : Math.min(0.1, (now - lastFrame) / 1e9);
		lastFrame = now;
		if (dt > 0.0) {
			mouseSpeed += (Math.hypot(mouseDx, mouseDy) / dt - mouseSpeed) * (1.0 - Math.exp(-dt / MOUSE_MEMORY));
		}
		Config cfg = PvpTricksMod.config;
		ClientPlayerEntity player = client.player;
		// Przy "kinowej" kamerze gra sama wygładza ruch myszy; tam mod nie dokłada nic.
		if (!cfg.aimAssist || player == null || client.world == null || client.currentScreen != null
				|| !client.isWindowFocused() || player.isSpectator() || Easy360.active() || dt <= 0.0
				|| client.options.smoothCameraEnabled) {
			reset();
			return;
		}
		boolean lock = cfg.aimMode == Config.AimMode.LOCK;

		Vec3d eye = player.getCameraPosVec(1f);
		Vec3d look = player.getRotationVec(1f);
		Entity target = pick(client, player, eye, look);
		if (target == null) {
			reset();
			return;
		}
		double strength = cfg.aimStrength / 100.0;
		// "Celuje za mnie" na 100%: od razu na cel, bez żadnego udawania ręki.
		boolean instant = lock && strength >= 0.999;
		if (target.getId() != targetId) {
			targetId = target.getId();
			acquired = now;
			reaction = instant ? 0.0 : (0.06 + 0.08 * RANDOM.nextDouble()) * (lock ? 1.0 - strength : 1.0);
			for (int i = 0; i < phase.length; i++) phase[i] = RANDOM.nextDouble() * Math.PI * 2.0;
			restX = restY = 0.0;
		}
		// Cel jest "zauważony" od chwili, gdy wszedł w pole widzenia, a nie od kliknięcia: gdy patrzysz
		// na przeciwnika dłużej, pomoc przy ataku rusza od razu.
		boolean attacking = client.options.attackKey.isPressed() || now - lastAttack < ATTACK_GRACE_NANOS;
		if (!lock && cfg.aimOnlyAttacking && !attacking) {
			restX = restY = 0.0;
			return;
		}
		double since = (now - acquired) / 1e9 - reaction;
		if (since < 0.0) return;

		double time = now / 1e9;
		double sway = instant ? 0.0 : 1.0;
		Box box = target.getBoundingBox();
		Vec3d aim;
		if (lock) {
			aim = new Vec3d((box.minX + box.maxX) / 2 + sway * 0.2 * box.getLengthX() * wave(time, 0),
					box.minY + box.getLengthY() * (0.72 + sway * 0.1 * wave(time, 1)),
					(box.minZ + box.maxZ) / 2 + sway * 0.2 * box.getLengthZ() * wave(time, 2));
		} else {
			// Punkt hitboxu najbliższy linii wzroku: gdy celownik już jest na celu, wychodzi ten sam kierunek.
			// Jak głęboko w hitbox wciąga, zmienia się powoli, więc celownik nie staje zawsze na tej samej krawędzi.
			double depth = (0.25 + 0.13 * wave(time, 3)) / 2;
			Box inner = box.contract(box.getLengthX() * depth, box.getLengthY() * depth, box.getLengthZ() * depth);
			double along = Math.max(0.5, look.dotProduct(box.getCenter().subtract(eye)));
			Vec3d onRay = eye.add(look.multiply(along));
			aim = new Vec3d(MathHelper.clamp(onRay.x, inner.minX, inner.maxX), MathHelper.clamp(onRay.y, inner.minY, inner.maxY),
					MathHelper.clamp(onRay.z, inner.minZ, inner.maxZ));
		}
		Vec3d to = aim.subtract(eye);
		double flat = Math.sqrt(to.x * to.x + to.z * to.z);
		float wantYaw = (float) (MathHelper.atan2(to.z, to.x) * MathHelper.DEGREES_PER_RADIAN) - 90f;
		float wantPitch = (float) -(MathHelper.atan2(to.y, flat) * MathHelper.DEGREES_PER_RADIAN);

		// Dalej wszystko w krokach myszy.
		double factor = mouseFactor(client, player);
		double step = factor * 0.15;
		double errX = MathHelper.wrapDegrees(wantYaw - player.getYaw()) / step;
		double errY = (wantPitch - player.getPitch()) / step;
		double pace = instant ? 1.0 : 1.0 + 0.25 * wave(time, 4);
		advance(errX, errY, dt, step, lock, strength, cfg.aimNeedMouse, mouseSpeed, since, pace);
		if (lastStepX == 0 && lastStepY == 0) return;
		// To samo wywołanie, którym Mouse.updateMouse obraca kamerę o tyle kroków myszy
		// (mnoży przez 0,15 i przesuwa też lastYaw, więc bez szarpnięć).
		player.changeLookDirection(lastStepX * factor, lastStepY * factor);
	}

	/**
	 * Ruch na jedną klatkę, w całych krokach myszy: wynik w {@link #lastStepX} i {@link #lastStepY}.
	 *
	 * @param errX       ile kroków myszy brakuje do celu w poziomie (errY: w pionie)
	 * @param step       stopnie na jeden krok myszy
	 * @param mouseSpeed prędkość myszy gracza, w krokach na sekundę
	 * @param since      sekundy od końca chwili reakcji
	 * @param pace       chwilowe tempo (około 1)
	 */
	static void advance(double errX, double errY, double dt, double step, boolean lock, double strength, boolean needMouse,
			double mouseSpeed, double since, double pace) {
		lastStepX = lastStepY = 0;
		if (Math.abs(errX) < 0.5 && Math.abs(errY) < 0.5) {
			restX = restY = 0.0;
			return;
		}
		boolean instant = lock && strength >= 0.999;
		if (instant && !needMouse) {
			lastStepX = (int) Math.round(errX);
			lastStepY = (int) Math.round(errY);
			restX = restY = 0.0;
			return;
		}
		double ramp = instant ? 1.0 : smooth(Math.clamp(since / RAMP, 0.0, 1.0));
		double rate = (lock ? 4.0 + 40.0 * strength : 14.0 * strength) * ramp * pace;
		double fraction = instant ? 1.0 : 1.0 - Math.exp(-dt * rate);
		// W pionie ręka poprawia wolniej niż w poziomie.
		double moveX = errX * fraction, moveY = errY * fraction * (instant ? 1.0 : 0.85);
		double limit = instant ? Double.MAX_VALUE : (lock ? 200.0 + 1800.0 * strength : 30.0 + 570.0 * strength) * dt / step;
		if (needMouse) {
			// Najwyżej wielokrotność tego, co w tej chwili robi twoja mysz.
			limit = Math.min(limit, mouseSpeed * dt * (lock ? 1.0 + 4.0 * strength : 0.4 + 1.6 * strength));
		}
		double length = Math.hypot(moveX, moveY);
		if (length > limit) {
			moveX *= limit / length;
			moveY *= limit / length;
		}
		if (restX * moveX < 0.0) restX = 0.0;
		if (restY * moveY < 0.0) restY = 0.0;
		restX += moveX;
		restY += moveY;
		// Cały krok dopiero, gdy się uzbiera, i nigdy dalej niż do celu.
		int maxX = (int) Math.round(Math.abs(errX)), maxY = (int) Math.round(Math.abs(errY));
		lastStepX = Math.clamp((int) restX, -maxX, maxX);
		lastStepY = Math.clamp((int) restY, -maxY, maxY);
		restX = Math.clamp(restX - lastStepX, -1.0, 1.0);
		restY = Math.clamp(restY - lastStepY, -1.0, 1.0);
	}

	/** Wolne, nieregularne falowanie w zakresie -1..1; każdy cel dostaje własne przesunięcie. */
	private static double wave(double time, int channel) {
		return 0.6 * Math.sin(time * SLOW[channel] + phase[channel]) + 0.4 * Math.sin(time * FAST[channel] + 1.7 * phase[channel]);
	}

	private static double smooth(double x) {
		return x * x * (3.0 - 2.0 * x);
	}

	private static Entity pick(MinecraftClient client, ClientPlayerEntity player, Vec3d eye, Vec3d look) {
		Config cfg = PvpTricksMod.config;
		double range = cfg.aimRange;
		double cosFov = Math.cos(Math.toRadians(cfg.aimFov / 2.0));
		// Ten sam cel ma pierwszeństwo, dopóki jest w nieco szerszym polu - bez skakania między celami.
		double cosKeep = Math.cos(Math.toRadians(Math.min(180.0, cfg.aimFov * 0.75)));
		Entity best = null;
		double bestAngle = Double.MAX_VALUE;
		for (Entity entity : client.world.getEntities()) {
			if (!valid(player, entity, cfg)) continue;
			Box box = entity.getBoundingBox();
			Vec3d closest = new Vec3d(MathHelper.clamp(eye.x, box.minX, box.maxX), MathHelper.clamp(eye.y, box.minY, box.maxY),
					MathHelper.clamp(eye.z, box.minZ, box.maxZ));
			if (eye.distanceTo(closest) > range) continue;
			Vec3d to = box.getCenter().subtract(eye);
			if (to.lengthSquared() < 1e-6) continue;
			double cos = to.normalize().dotProduct(look);
			if (cos < (entity.getId() == targetId ? cosKeep : cosFov)) continue;
			double angle = Math.acos(MathHelper.clamp(cos, -1.0, 1.0)) - (entity.getId() == targetId ? 0.2 : 0.0);
			if (angle < bestAngle) {
				bestAngle = angle;
				best = entity;
			}
		}
		return best;
	}

	private static boolean valid(ClientPlayerEntity player, Entity entity, Config cfg) {
		if (entity == player || !(entity instanceof LivingEntity living) || !living.isAlive() || living.isSpectator()) return false;
		if (entity instanceof ArmorStandEntity) return false;
		if (cfg.aimPlayersOnly && !(entity instanceof PlayerEntity)) return false;
		if (entity instanceof PlayerEntity other && (other.isCreative() || player.isTeammate(other))) return false;
		if (Friends.is(entity)) return false;
		if (entity.isInvisibleTo(player)) return false;
		// Nie przez ściany: wzrok musi sięgać celu.
		return player.canSee(entity);
	}
}
