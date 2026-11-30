package pl.vsake.pvptricks;

import net.minecraft.block.entity.AbstractFurnaceBlockEntity;
import net.minecraft.block.entity.BarrelBlockEntity;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.block.entity.ChestBlockEntity;
import net.minecraft.block.entity.DispenserBlockEntity;
import net.minecraft.block.entity.EnderChestBlockEntity;
import net.minecraft.block.entity.HopperBlockEntity;
import net.minecraft.block.entity.ShulkerBoxBlockEntity;
import net.minecraft.block.BlockState;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.DrawStyle;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.Entity;
import net.minecraft.util.DyeColor;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.ChunkSectionPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.world.chunk.ChunkStatus;
import net.minecraft.world.chunk.WorldChunk;
import net.minecraft.world.debug.gizmo.GizmoDrawing;

import java.util.ArrayList;
import java.util.List;

/** Storage ESP: skrzynie, ender chesty, shulkery, beczki i reszta pojemników widoczne przez ściany. */
public final class StorageEsp {
	private static final int MAX = 600;

	private record Target(Box box, int rgb) {
	}

	private static List<Target> targets = List.of();
	private static int scanCooldown;

	private StorageEsp() {
	}

	/** Co 10 ticków lista pojemników z załadowanych chunków w zasięgu. */
	public static void tick(MinecraftClient client) {
		Config cfg = PvpTricksMod.config;
		if (!cfg.storageEsp || client.world == null || client.player == null) {
			targets = List.of();
			return;
		}
		if (--scanCooldown > 0) return;
		scanCooldown = 10;
		ClientWorld world = client.world;
		BlockPos me = client.player.getBlockPos();
		double range2 = (double) cfg.storageEspRange * cfg.storageEspRange;
		int chunks = (cfg.storageEspRange >> 4) + 1;
		int cx = ChunkSectionPos.getSectionCoord(me.getX());
		int cz = ChunkSectionPos.getSectionCoord(me.getZ());
		List<Target> found = new ArrayList<>();
		for (int x = cx - chunks; x <= cx + chunks && found.size() < MAX; x++) {
			for (int z = cz - chunks; z <= cz + chunks && found.size() < MAX; z++) {
				WorldChunk chunk = world.getChunkManager().getChunk(x, z, ChunkStatus.FULL, false);
				if (chunk == null) continue;
				for (BlockEntity be : chunk.getBlockEntities().values()) {
					int rgb = color(be);
					if (rgb < 0) continue;
					BlockPos pos = be.getPos();
					if (pos.getSquaredDistance(me) > range2) continue;
					BlockState state = world.getBlockState(pos);
					VoxelShape shape = state.getOutlineShape(world, pos);
					Box box = shape.isEmpty() ? new Box(pos) : shape.getBoundingBox().offset(pos);
					found.add(new Target(box, rgb));
					if (found.size() >= MAX) break;
				}
			}
		}
		targets = found;
	}

	/** Kolor dla włączonego rodzaju pojemnika albo -1. */
	private static int color(BlockEntity be) {
		Config cfg = PvpTricksMod.config;
		if (be instanceof EnderChestBlockEntity) return cfg.storageEspEnder ? 0xB24BFF : -1;
		if (be instanceof ChestBlockEntity) return cfg.storageEspChests ? 0xFFAA00 : -1;
		if (be instanceof ShulkerBoxBlockEntity shulker) {
			if (!cfg.storageEspShulkers) return -1;
			DyeColor dye = shulker.getColor();
			return dye == null ? 0xC08FC0 : dye.getEntityColor() & 0xFFFFFF;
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
			Vec3d origin = focused.getCameraPosVec(tickProgress).add(focused.getRotationVec(tickProgress));
			for (Target t : targets) {
				if (cfg.storageEspFill) {
					GizmoDrawing.box(t.box(), DrawStyle.filledAndStroked(0xFF000000 | t.rgb(), 1.5f, 0x30000000 | t.rgb())).ignoreOcclusion();
				} else {
					GizmoDrawing.box(t.box(), DrawStyle.stroked(0xFF000000 | t.rgb(), 1.5f)).ignoreOcclusion();
				}
				if (cfg.storageEspTracers) GizmoDrawing.line(origin, t.box().getCenter(), 0x90000000 | t.rgb(), 1f).ignoreOcclusion();
			}
		} catch (IllegalStateException e) {
			// Poza klatką renderowania gra nie przyjmuje linii.
		}
	}

	public static void reset() {
		targets = List.of();
		scanCooldown = 0;
	}

	public static int count() {
		return targets.size();
	}
}
