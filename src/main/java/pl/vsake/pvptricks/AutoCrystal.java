package pl.vsake.pvptricks;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.boss.enderdragon.EndCrystal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Auto crystal z trzech niezależnych części: obsydian obok celu, kryształ na obsydianie, detonacja.
 * Domyślnie działa sama detonacja: gracz stawia kryształ, a mod go wysadza.
 */
public final class AutoCrystal {
	private static final double TARGET_RANGE = 10;
	private static final int CANDIDATES = 10;

	/** Miejsca, w których kryształ postawił gracz (albo mod) -> tick postawienia. */
	private static final Map<BlockPos, Long> MINE = new HashMap<>();
	/** Kryształy, w które poszedł już hit -> kiedy można spróbować znowu. */
	private static final Map<Integer, Long> HIT = new HashMap<>();
	private static long ticks;
	private static long nextPlace;

	private AutoCrystal() {
	}

	/** Z useItemOn: ktoś (gracz ręką albo mod) klika kryształem w blok. */
	public static void onUseItemOn(LocalPlayer p, InteractionHand hand, BlockHitResult hit) {
		if (p.getItemInHand(hand).is(Items.END_CRYSTAL)) MINE.put(hit.getBlockPos().above(), ticks);
	}

	public static void tick(Minecraft client) {
		ticks++;
		if (ticks % 100 == 0) {
			MINE.values().removeIf(t -> ticks - t > 1200);
			HIT.values().removeIf(t -> t < ticks);
		}
		Config cfg = PvpTricksMod.config;
		LocalPlayer p = client.player;
		if (!cfg.autoCrystal || p == null || client.level == null || client.gameMode == null || client.gui.screen() != null
				|| p.isUsingItem() || p.isSpectator() || !p.isAlive()) return;
		if (cfg.crystalBreak) detonate(client, client.level, p, cfg);
		if ((cfg.crystalPlace || cfg.crystalObsidian) && ticks >= nextPlace) place(client, client.level, p, cfg);
	}

	private static void detonate(Minecraft client, ClientLevel world, LocalPlayer p, Config cfg) {
		EndCrystal best = null;
		double bestD = Double.MAX_VALUE;
		for (Entity e : world.getEntities(p, p.getBoundingBox().inflate(6), e -> e instanceof EndCrystal)) {
			EndCrystal crystal = (EndCrystal) e;
			if (!crystal.isAlive() || crystal.tickCount < cfg.crystalBreakDelay || HIT.getOrDefault(crystal.getId(), 0L) > ticks) continue;
			if (cfg.crystalOnlyMine && !MINE.containsKey(crystal.blockPosition())) continue;
			if (!p.isWithinAttackRange(p.getMainHandItem(), crystal.getBoundingBox(), 0) || !p.hasLineOfSight(crystal)) continue;
			if (Blast.kills(p, crystal.position(), Blast.CRYSTAL, null, null)) {
				Feedback.waiting(net.minecraft.network.chat.Component.translatable("pvptricks.msg.blast.lethal"), 0xFFFF5555);
				continue;
			}
			double d = crystal.distanceToSqr(p);
			if (d < bestD) {
				bestD = d;
				best = crystal;
			}
		}
		if (best == null) return;
		HIT.put(best.getId(), ticks + Util.rttTicks(client) + 4);
		KillFx.onBlast(client, best.position());
		client.gameMode.attack(p, best);
		Util.punch(p);
	}

	private static void place(Minecraft client, ClientLevel world, LocalPlayer p, Config cfg) {
		Player target = Util.nearestEnemy(client, TARGET_RANGE);
		if (target == null) return;
		BlockPos base = bestBase(world, p, target, cfg);
		if (base != null) {
			if (!cfg.crystalPlace) return;
			int slot = Tricks.findHotbar(p.getInventory(), s -> s.is(Items.END_CRYSTAL));
			BlockHitResult hit = Placing.visibleFace(world, p, base);
			if (slot < 0 || hit == null) return;
			nextPlace = ticks + Math.max(1, cfg.crystalPlaceDelay);
			Placing.click(client, slot, hit, cfg.crystalShow, false);
			return;
		}
		if (!cfg.crystalObsidian) return;
		int slot = Tricks.findHotbar(p.getInventory(), s -> s.is(Items.OBSIDIAN));
		if (slot < 0) return;
		// Bez miejsca liczenie wszystkich pozycji co tick to strata FPS.
		nextPlace = ticks + Math.max(3, cfg.crystalPlaceDelay);
		BlockPos spot = Placing.besideTarget(world, p, target, true, cfg.crystalMinDamage);
		if (spot == null) return;
		if (Placing.click(client, slot, Placing.support(world, p, spot), cfg.crystalShow, false)) nextPlace = ticks + Math.max(1, cfg.crystalPlaceDelay);
	}

	/** Obsydian (bedrock) w zasięgu, na którym kryształ najmocniej zrani cel i nie zabije ciebie. */
	private static BlockPos bestBase(ClientLevel world, LocalPlayer p, Player target, Config cfg) {
		BlockPos feet = p.blockPosition();
		List<BlockPos> bases = new ArrayList<>();
		for (BlockPos cursor : BlockPos.betweenClosed(feet.offset(-5, -4, -5), feet.offset(5, 4, 5))) {
			BlockState state = world.getBlockState(cursor);
			if (state.is(Blocks.OBSIDIAN) || state.is(Blocks.BEDROCK)) bases.add(cursor.immutable());
		}
		bases.sort(Comparator.comparingDouble(b -> Blast.crystalOn(b).distanceToSqr(target.position())));
		BlockPos best = null;
		double bestScore = 0;
		int checked = 0;
		for (BlockPos base : bases) {
			Vec3 center = Blast.crystalOn(base);
			if (center.distanceToSqr(target.position()) > 144 || checked >= CANDIDATES) break;
			AABB crystal = new AABB(center.x - 1, center.y, center.z - 1, center.x + 1, center.y + 2, center.z + 1);
			if (!Placing.roomForCrystal(world, base) || Placing.visibleFace(world, p, base) == null
					|| cfg.crystalBreak && !p.isWithinAttackRange(p.getMainHandItem(), crystal, 0)) continue;
			checked++;
			float damage = Blast.damage(target, center, Blast.CRYSTAL, null, null);
			if (damage < cfg.crystalMinDamage || Blast.kills(p, center, Blast.CRYSTAL, null, null)) continue;
			double score = damage - 0.35 * Blast.damage(p, center, Blast.CRYSTAL, null, null);
			if (best == null || score > bestScore) {
				bestScore = score;
				best = base;
			}
		}
		return best;
	}

	public static void reset() {
		MINE.clear();
		HIT.clear();
		nextPlace = 0;
	}
}
