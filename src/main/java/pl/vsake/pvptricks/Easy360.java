package pl.vsake.pvptricks;

import java.util.Random;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import net.minecraft.ChatFormatting;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;

/**
 * Easy 360: parkourowy skok wokół ściany (1-3 bloki długości) z krótkiego rozbiegu. Po wciśnięciu
 * klawisza mod znajduje ścianę na drodze i blok do lądowania za nią, w tle wylicza tor
 * ({@link NeoPlanner}) z miejsca, w którym stoi gracz, i odgrywa go: obraca kamerę i trzyma
 * klawisze ruchu tick po ticku.
 */
public final class Easy360 {
	private static final int RANGE = 8;
	private static final int DOWN = 3;
	private static final int UP = 5;
	/** Najdłuższa ściana, wokół której mod szuka toru. */
	private static final int MAX_WALL = 3;
	/** Budżet szukania zależnie od długości ściany: dłuższa ściana ma dużo mniej udanych torów. */
	private static final long[] SEARCH_NANOS = {250_000_000L, 700_000_000L, 1_500_000_000L};
	private static final ExecutorService PLANNER = Executors.newSingleThreadExecutor(r -> {
		Thread thread = new Thread(r, "pvptricks-neo");
		thread.setDaemon(true);
		thread.setPriority(Thread.MIN_PRIORITY);
		return thread;
	});
	/** Większa różnica między grą a symulacją przerywa skok. */
	private static final double MAX_DRIFT = 0.1;

	private static NeoPlanner.Plan plan;
	private static CompletableFuture<NeoPlanner.Plan> pending;
	private static double startX, startY, startZ;
	private static int wallLength;
	private static int tick;

	private Easy360() {
	}

	public static boolean active() {
		return plan != null || pending != null;
	}

	public static void start(Minecraft client) {
		LocalPlayer player = client.player;
		ClientLevel world = client.level;
		if (player == null || world == null) return;
		if (plan != null || pending != null) {
			stop(client);
			return;
		}
		if (!player.onGround() || player.isPassenger() || player.isInWater() || player.getAbilities().flying) {
			message(player, "pvptricks.msg.e360.ground");
			return;
		}

		float forward = Math.round(player.getYRot() / 90f) * 90f;
		int dirX = -Math.round(Mth.sin(forward * Mth.DEG_TO_RAD));
		int dirZ = Math.round(Mth.cos(forward * Mth.DEG_TO_RAD));
		BlockPos feet = BlockPos.containing(player.getX(), player.getY() + 0.01, player.getZ());

		// Kopia okolicy: planer pyta o bloki miliony razy, i to w osobnym wątku.
		int ox = feet.getX() - RANGE, oy = feet.getY() - DOWN, oz = feet.getZ() - RANGE;
		int size = RANGE * 2 + 1, height = DOWN + UP + 1;
		boolean[] solid = new boolean[size * height * size];
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		for (int x = 0; x < size; x++) {
			for (int y = 0; y < height; y++) {
				for (int z = 0; z < size; z++) {
					pos.set(ox + x, oy + y, oz + z);
					solid[(x * height + y) * size + z] = !world.getBlockState(pos).getCollisionShape(world, pos).isEmpty();
				}
			}
		}
		JumpSim.Blocks blocks = (x, y, z) -> {
			int lx = x - ox, ly = y - oy, lz = z - oz;
			return lx >= 0 && lx < size && ly >= 0 && ly < height && lz >= 0 && lz < size
					&& solid[(lx * height + ly) * size + lz];
		};

		// Ściana: pierwszy blok na wysokości nóg albo głowy w odległości 1-3, potem do 3 bloków długości.
		int fx = feet.getX(), fy = feet.getY(), fz = feet.getZ();
		int wall = 0;
		for (int k = 1; k <= 3 && wall == 0; k++) {
			if (blocks.solid(fx + dirX * k, fy, fz + dirZ * k) || blocks.solid(fx + dirX * k, fy + 1, fz + dirZ * k)) wall = k;
		}
		if (wall == 0) {
			message(player, "pvptricks.msg.e360.nowall");
			return;
		}
		int length = 1;
		while (length < MAX_WALL) {
			int k = wall + length;
			if (!blocks.solid(fx + dirX * k, fy, fz + dirZ * k) && !blocks.solid(fx + dirX * k, fy + 1, fz + dirZ * k)) break;
			length++;
		}
		// Lądowanie: blok tuż za ścianą, na tej samej wysokości albo do 2 niżej, z miejscem na gracza.
		int lx = fx + dirX * (wall + length), lz = fz + dirZ * (wall + length);
		int landY = Integer.MIN_VALUE;
		for (int dy = 0; dy >= -2 && landY == Integer.MIN_VALUE; dy--) {
			int y = fy + dy;
			if (blocks.solid(lx, y - 1, lz) && !blocks.solid(lx, y, lz) && !blocks.solid(lx, y + 1, lz)) landY = y;
		}
		if (landY == Integer.MIN_VALUE) {
			message(player, "pvptricks.msg.e360.noland");
			return;
		}

		JumpSim begin = new JumpSim();
		begin.x = player.getX();
		begin.y = player.getY();
		begin.z = player.getZ();
		begin.vx = player.getDeltaMovement().x;
		begin.vy = -0.0784; // stojący gracz ma zawsze tę prędkość w dół
		begin.vz = player.getDeltaMovement().z;
		begin.onGround = true;

		int side = switch (PvpTricksMod.config.e360Side) {
			case LEFT -> 1;
			case RIGHT -> -1;
			case AUTO -> 0;
		};
		double wallX = fx + dirX * (wall + length - 1) + 0.5, wallZ = fz + dirZ * (wall + length - 1) + 0.5;
		double land = landY;
		long budget = SEARCH_NANOS[length - 1];
		startX = player.getX();
		startY = player.getY();
		startZ = player.getZ();
		wallLength = length;
		// Szukanie trwa do półtorej sekundy przy długiej ścianie - w tle, żeby gra się nie zacinała.
		pending = CompletableFuture.supplyAsync(
				() -> NeoPlanner.plan(blocks, begin, forward, wallX, wallZ, land, side, budget, new Random()), PLANNER);
		player.sendOverlayMessage(Component.translatable("pvptricks.msg.e360.searching", length).withStyle(ChatFormatting.GRAY));
	}

	/** Gdy tło skończyło liczyć: start skoku, o ile gracz stoi tam, skąd liczyliśmy. */
	private static void collect(Minecraft client) {
		if (pending == null || !pending.isDone()) return;
		LocalPlayer player = client.player;
		NeoPlanner.Plan found = pending.isCompletedExceptionally() ? null : pending.join();
		pending = null;
		if (player == null) return;
		double dx = player.getX() - startX, dy = player.getY() - startY, dz = player.getZ() - startZ;
		if (dx * dx + dy * dy + dz * dz > 1.0e-4 || !player.onGround()) {
			message(player, "pvptricks.msg.e360.moved");
			return;
		}
		if (found == null) {
			message(player, wallLength >= 3 ? "pvptricks.msg.e360.noplan3" : "pvptricks.msg.e360.noplan");
			return;
		}
		plan = found;
		tick = 0;
		player.setSprinting(true);
	}

	/** Początek ticka klienta: ustawia obrót i klawisze, z których gra zaraz policzy ruch. */
	public static void startTick(Minecraft client) {
		collect(client);
		if (plan == null) return;
		LocalPlayer player = client.player;
		if (player == null || client.gui.screen() != null || tick >= plan.ticks) {
			stop(client);
			return;
		}
		float yaw = plan.yaw[tick];
		Visuals.turnStep(yaw - player.getYRot());
		player.setYRot(yaw);
		player.yRotO = yaw;

		Options options = client.options;
		options.keyUp.setDown(true);
		options.keyDown.setDown(false);
		options.keyLeft.setDown(plan.strafe[tick] > 0);
		options.keyRight.setDown(plan.strafe[tick] < 0);
		options.keyJump.setDown(plan.jump[tick]);
		options.keySprint.setDown(true);
		options.keyShift.setDown(false);
	}

	/** Koniec ticka klienta: porównuje wynik z symulacją. */
	public static void endTick(Minecraft client) {
		if (plan == null) return;
		LocalPlayer player = client.player;
		if (player == null) {
			stop(client);
			return;
		}
		double dx = player.getX() - plan.x[tick], dy = player.getY() - plan.y[tick], dz = player.getZ() - plan.z[tick];
		if (dx * dx + dy * dy + dz * dz > MAX_DRIFT * MAX_DRIFT) {
			PvpTricksMod.LOGGER.info("Easy 360: tick {} - gra ({}, {}, {}), symulacja ({}, {}, {})", tick,
					player.getX(), player.getY(), player.getZ(), plan.x[tick], plan.y[tick], plan.z[tick]);
			message(player, "pvptricks.msg.e360.drift");
			stop(client);
			return;
		}
		if (++tick >= plan.ticks) stop(client);
	}

	public static void stop(Minecraft client) {
		if (pending != null) {
			pending.cancel(false);
			pending = null;
		}
		if (plan == null) return;
		plan = null;
		Visuals.turnStep(0f);
		// Klawisze wracają do tego, co gracz naprawdę trzyma.
		Options options = client.options;
		for (KeyMapping key : new KeyMapping[] {options.keyUp, options.keyDown, options.keyLeft, options.keyRight,
				options.keyJump, options.keySprint, options.keyShift}) {
			key.setDown(false);
		}
		KeyMapping.setAll();
	}

	private static void message(LocalPlayer player, String key) {
		player.sendOverlayMessage(Component.translatable(key).withStyle(ChatFormatting.YELLOW));
	}
}
