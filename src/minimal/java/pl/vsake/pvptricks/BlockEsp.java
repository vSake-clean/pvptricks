package pl.vsake.pvptricks;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Block ESP: wybrane bloki przez ściany (łóżka, spawnery, ancient debris, diamenty, szmaragdy).
 * Chunki w zasięgu skanuje po kilka na tick (sekcje bez szukanych bloków pomija od razu po palecie),
 * więc wynik odświeża się co parę sekund bez zacinania gry.
 *
 * Wersja minimalistyczna: ramki i style powstają raz przy skanowaniu, a nie co klatkę, bloki poza ekranem
 * nie są rysowane, a limit liczy tylko to, co widać.
 */
public final class BlockEsp {
	private static final int PER_TICK = 2;
	private static final int PER_CHUNK = 256;
	private static final int MAX_DRAWN = 1500;

	private record Target(AABB box, Vec3 center, int rgb, GizmoStyle stroke, GizmoStyle fill) {
		static Target of(BlockPos pos, int rgb) {
			AABB box = new AABB(pos);
			return new Target(box, box.getCenter(), rgb, GizmoStyle.stroke(0xFF000000 | rgb, 1.5f),
					GizmoStyle.strokeAndFill(0xFF000000 | rgb, 1.5f, 0x30000000 | rgb));
		}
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

	public static void tick(Minecraft client) {
		Config cfg = PvpTricksMod.config;
		ClientLevel world = client.level;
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
		int pcx = SectionPos.blockToSectionCoord(client.player.getBlockX());
		int pcz = SectionPos.blockToSectionCoord(client.player.getBlockZ());
		CHUNKS.keySet().removeIf(key -> Math.abs(ChunkPos.getX(key) - pcx) > r || Math.abs(ChunkPos.getZ(key) - pcz) > r);
		int side = 2 * r + 1;
		for (int n = 0; n < PER_TICK; n++) {
			cursor = (cursor + 1) % (side * side);
			int cx = pcx - r + cursor % side;
			int cz = pcz - r + cursor / side;
			LevelChunk chunk = world.getChunkSource().getChunk(cx, cz, ChunkStatus.FULL, false);
			long key = ChunkPos.pack(cx, cz);
			if (chunk == null) {
				CHUNKS.remove(key);
				continue;
			}
			List<Target> found = scan(chunk);
			// Chunki bez szukanych bloków nie trafiają do mapy, więc klatka ich w ogóle nie przegląda.
			if (found.isEmpty()) CHUNKS.remove(key);
			else CHUNKS.put(key, found);
		}
	}

	private static List<Target> scan(LevelChunk chunk) {
		List<Target> found = new ArrayList<>();
		LevelChunkSection[] sections = chunk.getSections();
		int baseX = chunk.getPos().getMinBlockX();
		int baseZ = chunk.getPos().getMinBlockZ();
		for (int i = 0; i < sections.length && found.size() < PER_CHUNK; i++) {
			LevelChunkSection section = sections[i];
			if (section == null || section.hasOnlyAir() || !section.maybeHas(s -> color(s) >= 0)) continue;
			int baseY = SectionPos.sectionToBlockCoord(chunk.getSectionYFromSectionIndex(i));
			for (int y = 0; y < 16; y++) {
				for (int z = 0; z < 16; z++) {
					for (int x = 0; x < 16; x++) {
						int rgb = color(section.getBlockState(x, y, z));
						if (rgb >= 0 && found.size() < PER_CHUNK) found.add(Target.of(new BlockPos(baseX + x, baseY + y, baseZ + z), rgb));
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
			Vec3 origin = focused.getEyePosition(tickProgress).add(focused.getViewVector(tickProgress));
			int drawn = 0;
			for (List<Target> list : CHUNKS.values()) {
				for (Target t : list) {
					boolean visible = ViewCull.visible(t.box());
					if (!visible && !cfg.blockEspTracers) continue;
					if (++drawn > MAX_DRAWN) return;
					if (visible) Gizmos.cuboid(t.box(), cfg.blockEspFill ? t.fill() : t.stroke()).setAlwaysOnTop();
					if (cfg.blockEspTracers) Gizmos.line(origin, t.center(), 0x90000000 | t.rgb(), 1f).setAlwaysOnTop();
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
