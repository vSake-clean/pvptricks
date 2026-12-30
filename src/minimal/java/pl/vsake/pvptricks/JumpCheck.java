package pl.vsake.pvptricks;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * "Czy doskoczę": blok, na który patrzysz, dostaje kolorową ramkę, a w świecie widać tor skoku.
 * Mod symuluje ({@link JumpSim}) trzy sposoby: skok od razu, rozbieg z miejsca, w którym stoisz,
 * ze skokiem w ostatnim ticku przed krawędzią, i to samo z pełnym rozpędem sprintu (jakbyś
 * cofnął się po rozbieg). Zielony = doskoczysz teraz, żółty = po rozbiegu, pomarańczowy = tylko
 * z pełnym rozpędem, czerwony = nie da się zwykłym skokiem.
 *
 * Wersja minimalistyczna: gdy stoisz i patrzysz na ten sam blok, wynik zostaje (odświeżany co {@link #REFRESH_TICKS}
 * ticków, bo świat mógł się zmienić), a tor i napis są gotowe do rysowania zamiast budowane co klatkę.
 */
public final class JumpCheck {
	private static final double RANGE = 24.0;
	private static final double MAX_DISTANCE = 12.0;
	private static final int MAX_TICKS = 80;
	private static final int REFRESH_TICKS = 5;
	private static final float LINE_WIDTH = 3.0f;
	private static final float RAD = (float) (Math.PI / 180.0);

	public enum Verdict {
		NOW(0x55FF55), RUN(0xFFFF55), MOMENTUM(0xFFAA00), NO(0xFF5555);

		public final int rgb;

		Verdict(int rgb) {
			this.rgb = rgb;
		}
	}

	/** Wszystko poza blokami, od czego zależy wynik. */
	private record Input(ClientLevel world, BlockPos looked, Vec3 pos, Vec3 velocity, boolean onGround, boolean sprint) {
	}

	private static Input lastInput;
	private static int age;
	private static Component text;

	private record Result(boolean reached, List<Vec3> path, double miss) {
	}

	private static BlockPos target;
	private static double top;
	private static Verdict verdict;
	private static List<Vec3> path = List.of();
	/** Prędkość pełnego sprintu po ziemi (na tick), liczona raz z symulacji. */
	private static double sprintSpeed = -1.0;

	private JumpCheck() {
	}

	public static void reset() {
		target = null;
		verdict = null;
		path = List.of();
		lastInput = null;
		text = null;
	}

	public static Verdict verdict() {
		return target == null ? null : verdict;
	}

	/** Koniec ticka klienta: pozycja gracza jest już ta, którą zna serwer. */
	public static void tick(Minecraft client) {
		LocalPlayer player = client.player;
		ClientLevel world = client.level;
		if (!PvpTricksMod.config.jumpCheck || player == null || world == null || player.isPassenger()
				|| player.getAbilities().flying || player.isFallFlying() || player.isInWater() || Easy360.active()) {
			reset();
			return;
		}
		HitResult hit = player.pick(RANGE, 1f, false);
		if (!(hit instanceof BlockHitResult blockHit) || hit.getType() != HitResult.Type.BLOCK
				|| blockHit.getDirection() == Direction.DOWN) {
			reset();
			return;
		}

		boolean sprint = player.getFoodData().getFoodLevel() > 6 || player.getAbilities().mayfly;
		Input input = new Input(world, blockHit.getBlockPos(), player.position(), player.getDeltaMovement(), player.onGround(), sprint);
		if (target != null && input.equals(lastInput) && ++age < REFRESH_TICKS) return;
		lastInput = input;
		age = 0;

		Map<Long, Boolean> cache = new HashMap<>();
		BlockPos.MutableBlockPos mutable = new BlockPos.MutableBlockPos();
		JumpSim.Blocks blocks = (x, y, z) -> cache.computeIfAbsent(BlockPos.asLong(x, y, z), key -> {
			mutable.set(x, y, z);
			return !world.getBlockState(mutable).getCollisionShape(world, mutable).isEmpty();
		});

		// Patrzysz w bok bloku: liczy się wierzch słupa, na który da się wskoczyć.
		BlockPos pos = blockHit.getBlockPos();
		for (int i = 0; i < 3 && blocks.solid(pos.getX(), pos.getY() + 1, pos.getZ()); i++) pos = pos.above();
		if (blocks.solid(pos.getX(), pos.getY() + 1, pos.getZ()) || blocks.solid(pos.getX(), pos.getY() + 2, pos.getZ())) {
			reset();
			return;
		}
		double cx = pos.getX() + 0.5, cz = pos.getZ() + 0.5;
		double distance = Math.hypot(cx - player.getX(), cz - player.getZ());
		BlockPos under = BlockPos.containing(player.getX(), player.getY() - 0.2, player.getZ());
		if (distance > MAX_DISTANCE || distance < 0.9 || pos.equals(under)) {
			reset();
			return;
		}
		double landTop = pos.getY() + 1.0;

		JumpSim start = new JumpSim();
		start.x = player.getX();
		start.y = player.getY();
		start.z = player.getZ();
		Vec3 velocity = player.getDeltaMovement();
		start.vx = velocity.x;
		start.vy = player.onGround() ? -0.0784 : velocity.y;
		start.vz = velocity.z;
		start.onGround = player.onGround();

		Result now = simulate(blocks, start, pos, landTop, sprint, true);
		Result best = now;
		Verdict found = now.reached() ? Verdict.NOW : null;
		if (found == null && start.onGround) {
			Result run = simulate(blocks, start, pos, landTop, sprint, false);
			if (run.reached()) {
				found = Verdict.RUN;
				best = run;
			} else {
				// Ten sam rozbieg, ale gracz już biegnie pełnym sprintem w stronę bloku.
				JumpSim fast = start.copy();
				double speed = sprintSpeed(sprint);
				double dx = cx - start.x, dz = cz - start.z, len = Math.hypot(dx, dz);
				fast.vx = dx / len * speed;
				fast.vz = dz / len * speed;
				Result momentum = simulate(blocks, fast, pos, landTop, sprint, false);
				if (momentum.reached()) {
					found = Verdict.MOMENTUM;
					best = momentum;
				} else {
					best = momentum.miss() < run.miss() ? momentum : run;
				}
			}
		}
		target = pos.immutable();
		top = landTop;
		verdict = found == null ? Verdict.NO : found;
		List<Vec3> lifted = new ArrayList<>(best.path().size());
		for (Vec3 point : best.path()) lifted.add(point.add(0, 0.05, 0));
		path = lifted;
		text = verdict == Verdict.NO
				? Component.translatable("pvptricks.jumpcheck.no", String.format(Locale.ROOT, "%.1f", best.miss()))
				: Component.translatable("pvptricks.jumpcheck." + verdict.name().toLowerCase(Locale.ROOT));
	}

	/**
	 * Biegnie sprintem prosto na środek bloku. {@code jumpNow}: skok od razu; inaczej skok w ostatnim
	 * ticku przed krawędzią (albo dojście po ziemi, jeśli się da).
	 */
	private static Result simulate(JumpSim.Blocks blocks, JumpSim start, BlockPos target, double landTop,
			boolean sprint, boolean jumpNow) {
		JumpSim p = start.copy();
		List<Vec3> points = new ArrayList<>();
		points.add(new Vec3(p.x, p.y, p.z));
		boolean airborne = !p.onGround;
		boolean jumped = false;
		double cx = target.getX() + 0.5, cz = target.getZ() + 0.5;
		double bestMiss = Double.MAX_VALUE;
		boolean blocked = false;
		for (int t = 0; t < MAX_TICKS; t++) {
			float yaw = (float) (Mth.atan2(cz - p.z, cx - p.x) * Mth.RAD_TO_DEG) - 90f;
			boolean jump = false;
			if (p.onGround && !jumped) {
				// Skok w ostatnim ticku przed krawędzią albo na stopień, w który gracz właśnie wbiegł.
				jump = jumpNow || blocked || !p.groundBelow(blocks);
			}
			boolean wasGround = p.onGround;
			p.bumped = false;
			p.step(blocks, yaw, true, 0, jump, sprint);
			blocked = p.bumped && p.onGround;
			if (wasGround && !p.onGround && jump) jumped = true;
			if (!p.onGround) airborne = true;
			points.add(new Vec3(p.x, p.y, p.z));

			if (Math.abs(p.y - landTop) < 0.3) bestMiss = Math.min(bestMiss, gap(p, target));
			if (p.onGround && Math.abs(p.y - landTop) < 0.01 && gap(p, target) == 0.0) {
				return new Result(true, points, 0.0);
			}
			if (p.onGround && airborne) break; // wylądował gdzie indziej
			if (p.y < landTop - 4.0) break;
			if (p.onGround && jumpNow && jumped) break;
		}
		if (bestMiss == Double.MAX_VALUE) bestMiss = gap(p, target);
		return new Result(false, points, bestMiss);
	}

	/** Odległość w poziomie od hitboxu gracza do bloku (0, gdy na nim stoi). */
	private static double gap(JumpSim p, BlockPos target) {
		double dx = Math.max(Math.max(target.getX() - (p.x + 0.3), (p.x - 0.3) - (target.getX() + 1)), 0.0);
		double dz = Math.max(Math.max(target.getZ() - (p.z + 0.3), (p.z - 0.3) - (target.getZ() + 1)), 0.0);
		return Math.hypot(dx, dz);
	}

	private static double sprintSpeed(boolean sprint) {
		if (sprintSpeed < 0.0) {
			JumpSim p = new JumpSim();
			p.vy = -0.0784;
			p.onGround = true;
			JumpSim.Blocks floor = (x, y, z) -> y < 0;
			for (int i = 0; i < 40; i++) p.step(floor, 0f, true, 0, false, true);
			sprintSpeed = Math.hypot(p.vx, p.vz);
		}
		return sprint ? sprintSpeed : sprintSpeed * 0.77;
	}

	/** Z Camera.update: tor i ramka bloku liniami gry. */
	public static void frame(Entity focused) {
		BlockPos pos = target;
		Verdict v = verdict;
		Minecraft client = Minecraft.getInstance();
		if (pos == null || v == null || focused != client.player) return;
		try {
			int line = 0xFF000000 | v.rgb;
			if (PvpTricksMod.config.jumpCheckPath) {
				List<Vec3> points = path;
				for (int i = 1; i < points.size(); i++) {
					Gizmos.line(points.get(i - 1), points.get(i), line, LINE_WIDTH);
				}
			}
			AABB face = new AABB(pos.getX(), top + 0.01, pos.getZ(), pos.getX() + 1, top + 0.03, pos.getZ() + 1);
			Gizmos.cuboid(face, GizmoStyle.strokeAndFill(line, LINE_WIDTH, 0x48000000 | v.rgb)).setAlwaysOnTop();
		} catch (IllegalStateException e) {
			// Poza klatką renderowania gra nie przyjmuje linii.
		}
	}

	/** Pod celownikiem: krótko, jak doskoczyć. */
	public static void render(GuiGraphicsExtractor context, Minecraft client) {
		Verdict v = verdict();
		if (v == null || text == null) return;
		context.centeredText(client.font, text,
				context.guiWidth() / 2, context.guiHeight() / 2 + 34, 0xFF000000 | v.rgb);
	}
}
