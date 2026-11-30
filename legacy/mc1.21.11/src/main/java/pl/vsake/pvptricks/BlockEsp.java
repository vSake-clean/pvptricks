package pl.vsake.pvptricks;

import net.minecraft.block.BedBlock;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.DrawStyle;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.util.math.ChunkSectionPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.chunk.ChunkSection;
import net.minecraft.world.chunk.ChunkStatus;
import net.minecraft.world.chunk.WorldChunk;
import net.minecraft.world.debug.gizmo.GizmoDrawing;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Block ESP: wybrane bloki przez ściany (łóżka, spawnery, ancient debris, diamenty, szmaragdy).
 * Chunki w zasięgu skanuje po kilka na tick (sekcje bez szukanych bloków pomija od razu po palecie),
 * więc wynik odświeża się co parę sekund bez zacinania gry.
 */
public final class BlockEsp {
	private static final int PER_TICK = 2;
	private static final int PER_CHUNK = 256;
	private static final int MAX_DRAWN = 1500;

	private record Target(BlockPos pos, int rgb) {
	}

	private static final Map<Long, List<Target>> CHUNKS = new HashMap<>();
	private static int cursor;
	private static int filterHash;

	private BlockEsp() {
	}

	private static int color(BlockState state) {
		Config cfg = PvpTricksMod.config;
		Block b = state.getBlock();
		if (b instanceof BedBlock) return cfg.blockEspBeds ? 0xFF3B3B : -1;
		if (b == Blocks.SPAWNER || b == Blocks.TRIAL_SPAWNER) return cfg.blockEspSpawners ? 0xFF8A00 : -1;
		if (b == Blocks.ANCIENT_DEBRIS) return cfg.blockEspDebris ? 0xA0522D : -1;
		if (b == Blocks.DIAMOND_ORE || b == Blocks.DEEPSLATE_DIAMOND_ORE) return cfg.blockEspDiamonds ? 0x4BE3FF : -1;
		if (b == Blocks.EMERALD_ORE || b == Blocks.DEEPSLATE_EMERALD_ORE) return cfg.blockEspEmeralds ? 0x2BD957 : -1;
		return -1;
	}

	public static void tick(MinecraftClient client) {
		Config cfg = PvpTricksMod.config;
		ClientWorld world = client.world;
		if (!cfg.blockEsp || world == null || client.player == null) {
			reset();
			return;
		}
		int hash = java.util.Objects.hash(cfg.blockEspBeds, cfg.blockEspSpawners, cfg.blockEspDebris, cfg.blockEspDiamonds, cfg.blockEspEmeralds);
		if (hash != filterHash) {
			CHUNKS.clear();
			filterHash = hash;
		}
		int r = cfg.blockEspRange;
		int pcx = ChunkSectionPos.getSectionCoord(client.player.getBlockX());
		int pcz = ChunkSectionPos.getSectionCoord(client.player.getBlockZ());
		CHUNKS.keySet().removeIf(key -> Math.abs(ChunkPos.getPackedX(key) - pcx) > r || Math.abs(ChunkPos.getPackedZ(key) - pcz) > r);
		int side = 2 * r + 1;
		for (int n = 0; n < PER_TICK; n++) {
			cursor = (cursor + 1) % (side * side);
			int cx = pcx - r + cursor % side;
			int cz = pcz - r + cursor / side;
			WorldChunk chunk = world.getChunkManager().getChunk(cx, cz, ChunkStatus.FULL, false);
			long key = ChunkPos.toLong(cx, cz);
			if (chunk == null) {
				CHUNKS.remove(key);
				continue;
			}
			CHUNKS.put(key, scan(chunk));
		}
	}

	private static List<Target> scan(WorldChunk chunk) {
		List<Target> found = new ArrayList<>();
		ChunkSection[] sections = chunk.getSectionArray();
		int baseX = chunk.getPos().getStartX();
		int baseZ = chunk.getPos().getStartZ();
		for (int i = 0; i < sections.length && found.size() < PER_CHUNK; i++) {
			ChunkSection section = sections[i];
			if (section == null || section.isEmpty() || !section.hasAny(s -> color(s) >= 0)) continue;
			int baseY = ChunkSectionPos.getBlockCoord(chunk.sectionIndexToCoord(i));
			for (int y = 0; y < 16; y++) {
				for (int z = 0; z < 16; z++) {
					for (int x = 0; x < 16; x++) {
						int rgb = color(section.getBlockState(x, y, z));
						if (rgb >= 0 && found.size() < PER_CHUNK) found.add(new Target(new BlockPos(baseX + x, baseY + y, baseZ + z), rgb));
					}
				}
			}
		}
		return found;
	}

	public static void frame(Entity focused, float tickProgress) {
		Config cfg = PvpTricksMod.config;
		if (!cfg.blockEsp || focused == null || CHUNKS.isEmpty()) return;
		try {
			Vec3d origin = focused.getCameraPosVec(tickProgress).add(focused.getRotationVec(tickProgress));
			int drawn = 0;
			for (List<Target> list : CHUNKS.values()) {
				for (Target t : list) {
					if (++drawn > MAX_DRAWN) return;
					Box box = new Box(t.pos());
					DrawStyle style = cfg.blockEspFill
							? DrawStyle.filledAndStroked(0xFF000000 | t.rgb(), 1.5f, 0x30000000 | t.rgb())
							: DrawStyle.stroked(0xFF000000 | t.rgb(), 1.5f);
					GizmoDrawing.box(box, style).ignoreOcclusion();
					if (cfg.blockEspTracers) GizmoDrawing.line(origin, box.getCenter(), 0x90000000 | t.rgb(), 1f).ignoreOcclusion();
				}
			}
		} catch (IllegalStateException e) {
			// Poza klatką renderowania gra nie przyjmuje linii.
		}
	}

	public static void reset() {
		CHUNKS.clear();
		cursor = 0;
	}

	public static int count() {
		int n = 0;
		for (List<Target> list : CHUNKS.values()) n += list.size();
		return n;
	}
}
