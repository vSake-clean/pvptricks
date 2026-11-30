package pl.vsake.pvptricks;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.option.GameOptions;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;

import java.util.Random;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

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

	public static void start(MinecraftClient client) {
		ClientPlayerEntity player = client.player;
		ClientWorld world = client.world;
		if (player == null || world == null) return;
		if (plan != null || pending != null) {
			stop(client);
			return;
		}
		if (!player.isOnGround() || player.hasVehicle() || player.isTouchingWater() || player.getAbilities().flying) {
			message(player, "pvptricks.msg.e360.ground");
			return;
		}

		float forward = Math.round(player.getYaw() / 90f) * 90f;
		int dirX = -Math.round(MathHelper.sin(forward * MathHelper.RADIANS_PER_DEGREE));
		int dirZ = Math.round(MathHelper.cos(forward * MathHelper.RADIANS_PER_DEGREE));
		BlockPos feet = BlockPos.ofFloored(player.getX(), player.getY() + 0.01, player.getZ());

		// Kopia okolicy: planer pyta o bloki miliony razy, i to w osobnym wątku.
		int ox = feet.getX() - RANGE, oy = feet.getY() - DOWN, oz = feet.getZ() - RANGE;
		int size = RANGE * 2 + 1, height = DOWN + UP + 1;
		boolean[] solid = new boolean[size * height * size];
		BlockPos.Mutable pos = new BlockPos.Mutable();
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
		begin.vx = player.getVelocity().x;
		begin.vy = -0.0784; // stojący gracz ma zawsze tę prędkość w dół
		begin.vz = player.getVelocity().z;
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
		player.sendMessage(Text.translatable("pvptricks.msg.e360.searching", length).formatted(Formatting.GRAY), true);
	}

	/** Gdy tło skończyło liczyć: start skoku, o ile gracz stoi tam, skąd liczyliśmy. */
	private static void collect(MinecraftClient client) {
		if (pending == null || !pending.isDone()) return;
		ClientPlayerEntity player = client.player;
		NeoPlanner.Plan found = pending.isCompletedExceptionally() ? null : pending.join();
		pending = null;
		if (player == null) return;
		double dx = player.getX() - startX, dy = player.getY() - startY, dz = player.getZ() - startZ;
		if (dx * dx + dy * dy + dz * dz > 1.0e-4 || !player.isOnGround()) {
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
	public static void startTick(MinecraftClient client) {
		collect(client);
		if (plan == null) return;
		ClientPlayerEntity player = client.player;
		if (player == null || client.currentScreen != null || tick >= plan.ticks) {
			stop(client);
			return;
		}
		float yaw = plan.yaw[tick];
		Visuals.turnStep(yaw - player.getYaw());
		player.setYaw(yaw);
		player.lastYaw = yaw;

		GameOptions options = client.options;
		options.forwardKey.setPressed(true);
		options.backKey.setPressed(false);
		options.leftKey.setPressed(plan.strafe[tick] > 0);
		options.rightKey.setPressed(plan.strafe[tick] < 0);
		options.jumpKey.setPressed(plan.jump[tick]);
		options.sprintKey.setPressed(true);
		options.sneakKey.setPressed(false);
	}

	/** Koniec ticka klienta: porównuje wynik z symulacją. */
	public static void endTick(MinecraftClient client) {
		if (plan == null) return;
		ClientPlayerEntity player = client.player;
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

	public static void stop(MinecraftClient client) {
		if (pending != null) {
			pending.cancel(false);
			pending = null;
		}
		if (plan == null) return;
		plan = null;
		Visuals.turnStep(0f);
		// Klawisze wracają do tego, co gracz naprawdę trzyma.
		GameOptions options = client.options;
		for (KeyBinding key : new KeyBinding[] {options.forwardKey, options.backKey, options.leftKey, options.rightKey,
				options.jumpKey, options.sprintKey, options.sneakKey}) {
			key.setPressed(false);
		}
		KeyBinding.updatePressedStates();
	}

	private static void message(ClientPlayerEntity player, String key) {
		player.sendMessage(Text.translatable(key).formatted(Formatting.YELLOW), true);
	}
}
