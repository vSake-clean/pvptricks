package pl.vsake.pvptricks;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.entity.DispenserBlockEntity;
import net.minecraft.world.level.block.entity.EnderChestBlockEntity;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import net.minecraft.world.level.block.entity.ShulkerBoxBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Storage ESP: skrzynie, ender chesty, shulkery, beczki i reszta pojemników widoczne przez ściany.
 *
 * Wersja minimalistyczna: skan rozłożony na 10 ticków (bez skoku czasu klatki przy dużym zasięgu), style
 * liczone raz, a pojemniki poza ekranem nie są rysowane.
 */
public final class StorageEsp {
	private static final int MAX = 600;
	/** Na tyle ticków rozłożony jest jeden pełny skan. */
	private static final int SCAN_TICKS = 10;

	private record Target(AABB box, Vec3 center, int rgb, GizmoStyle stroke, GizmoStyle fill) {
		static Target of(AABB box, int rgb) {
			return new Target(box, box.getCenter(), rgb, GizmoStyle.stroke(0xFF000000 | rgb, 1.5f),
					GizmoStyle.strokeAndFill(0xFF000000 | rgb, 1.5f, 0x30000000 | rgb));
		}
	}

	private static List<Target> targets = List.of();
	/** Skan w toku: znalezione do tej pory, środek i zasięg z jego początku oraz następny chunk. */
	private static List<Target> found;
	private static BlockPos scanCenter = BlockPos.ZERO;
	private static int scanRange;
	private static int scanNext;

	private StorageEsp() {
	}

	/** Co tick kawałek zasięgu; po ostatnim nowa lista zastępuje starą. */
	public static void tick(Minecraft client) {
		Config cfg = PvpTricksMod.config;
		if (!cfg.storageEsp || client.level == null || client.player == null) {
			reset();
			return;
		}
		ClientLevel world = client.level;
		if (found == null) {
			found = new ArrayList<>();
			scanCenter = client.player.blockPosition();
			scanRange = cfg.storageEspRange;
			scanNext = 0;
		}
		BlockPos me = scanCenter;
		double range2 = (double) scanRange * scanRange;
		int chunks = (scanRange >> 4) + 1;
		int side = 2 * chunks + 1;
		int total = side * side;
		int cx = SectionPos.blockToSectionCoord(me.getX()) - chunks;
		int cz = SectionPos.blockToSectionCoord(me.getZ()) - chunks;
		int end = Math.min(total, scanNext + (total + SCAN_TICKS - 1) / SCAN_TICKS);
		for (; scanNext < end && found.size() < MAX; scanNext++) {
			LevelChunk chunk = world.getChunkSource().getChunk(cx + scanNext / side, cz + scanNext % side, ChunkStatus.FULL, false);
			if (chunk == null) continue;
			for (BlockEntity be : chunk.getBlockEntities().values()) {
				int rgb = color(be);
				if (rgb < 0) continue;
				BlockPos pos = be.getBlockPos();
				if (pos.distSqr(me) > range2) continue;
				BlockState state = world.getBlockState(pos);
				VoxelShape shape = state.getShape(world, pos);
				AABB box = shape.isEmpty() ? new AABB(pos) : shape.bounds().move(pos);
				found.add(Target.of(box, rgb));
				if (found.size() >= MAX) break;
			}
		}
		if (scanNext >= total || found.size() >= MAX) {
			targets = found;
			found = null;
		}
	}

	/** Kolor dla włączonego rodzaju pojemnika albo -1. */
	private static int color(BlockEntity be) {
		Config cfg = PvpTricksMod.config;
		if (be instanceof EnderChestBlockEntity) return cfg.storageEspEnder ? 0xB24BFF : -1;
		if (be instanceof ChestBlockEntity) return cfg.storageEspChests ? 0xFFAA00 : -1;
		if (be instanceof ShulkerBoxBlockEntity shulker) {
			if (!cfg.storageEspShulkers) return -1;
			DyeColor dye = shulker.getColor();
			return dye == null ? 0xC08FC0 : dye.getTextureDiffuseColor() & 0xFFFFFF;
		}
		if (be instanceof BarrelBlockEntity) return cfg.storageEspBarrels ? 0xB0763A : -1;
		if (be instanceof HopperBlockEntity || be instanceof DispenserBlockEntity || be instanceof AbstractFurnaceBlockEntity) {
			return cfg.storageEspOther ? 0x9A9AA8 : -1;
		}
		return -1;
	}

	/** Z Camera.update: ramki (i ewentualnie linie) ponad wszystkim. */
	public static void frame(Entity focused, float tickProgress) {
		Config cfg = PvpTricksMod.config;
		if (!cfg.storageEsp || focused == null || targets.isEmpty()) return;
		try {
			Vec3 origin = focused.getEyePosition(tickProgress).add(focused.getViewVector(tickProgress));
			for (Target t : targets) {
				if (ViewCull.visible(t.box())) Gizmos.cuboid(t.box(), cfg.storageEspFill ? t.fill() : t.stroke()).setAlwaysOnTop();
				if (cfg.storageEspTracers) Gizmos.line(origin, t.center(), 0x90000000 | t.rgb(), 1f).setAlwaysOnTop();
			}
		} catch (IllegalStateException e) {
			// Poza klatką renderowania gra nie przyjmuje linii.
		}
	}

	public static void reset() {
		targets = List.of();
		found = null;
	}

	public static int count() {
		return targets.size();
	}
}
