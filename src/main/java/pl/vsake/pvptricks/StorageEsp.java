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

/** Storage ESP: skrzynie, ender chesty, shulkery, beczki i reszta pojemników widoczne przez ściany. */
public final class StorageEsp {
	private static final int MAX = 600;

	private record Target(AABB box, int rgb) {
	}

	private static List<Target> targets = List.of();
	private static int scanCooldown;

	private StorageEsp() {
	}

	/** Co 10 ticków lista pojemników z załadowanych chunków w zasięgu. */
	public static void tick(Minecraft client) {
		Config cfg = PvpTricksMod.config;
		if (!cfg.storageEsp || client.level == null || client.player == null) {
			targets = List.of();
			return;
		}
		if (--scanCooldown > 0) return;
		scanCooldown = 10;
		ClientLevel world = client.level;
		BlockPos me = client.player.blockPosition();
		double range2 = (double) cfg.storageEspRange * cfg.storageEspRange;
		int chunks = (cfg.storageEspRange >> 4) + 1;
		int cx = SectionPos.blockToSectionCoord(me.getX());
		int cz = SectionPos.blockToSectionCoord(me.getZ());
		List<Target> found = new ArrayList<>();
		for (int x = cx - chunks; x <= cx + chunks && found.size() < MAX; x++) {
			for (int z = cz - chunks; z <= cz + chunks && found.size() < MAX; z++) {
				LevelChunk chunk = world.getChunkSource().getChunk(x, z, ChunkStatus.FULL, false);
				if (chunk == null) continue;
				for (BlockEntity be : chunk.getBlockEntities().values()) {
					int rgb = color(be);
					if (rgb < 0) continue;
					BlockPos pos = be.getBlockPos();
					if (pos.distSqr(me) > range2) continue;
					BlockState state = world.getBlockState(pos);
					VoxelShape shape = state.getShape(world, pos);
					AABB box = shape.isEmpty() ? new AABB(pos) : shape.bounds().move(pos);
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
				if (cfg.storageEspFill) {
					Gizmos.cuboid(t.box(), GizmoStyle.strokeAndFill(0xFF000000 | t.rgb(), 1.5f, 0x30000000 | t.rgb())).setAlwaysOnTop();
				} else {
					Gizmos.cuboid(t.box(), GizmoStyle.stroke(0xFF000000 | t.rgb(), 1.5f)).setAlwaysOnTop();
				}
				if (cfg.storageEspTracers) Gizmos.line(origin, t.box().getCenter(), 0x90000000 | t.rgb(), 1f).setAlwaysOnTop();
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
