package pl.vsake.pvptricks;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.Difficulty;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Obrażenia liczone tak jak na serwerze: wybuch (kryształ 6, anchor 5) z zasłonięciem przez bloki
 * i poziomem trudności, potem pancerz, odporność i ochrona. Służy do tego, żeby się nie wysadzić.
 */
public final class Blast {
	public static final float CRYSTAL = 6f;
	public static final float ANCHOR = 5f;
	/** Zapas w HP na zaokrąglenia i ruch między liczeniem a wybuchem. */
	private static final float MARGIN = 1f;

	private Blast() {
	}

	/** Promień, dla którego jeden blok jest pusty (anchor znika przed wybuchem), a drugi pełny (obsydian, którego jeszcze nie ma). */
	private static final class Ray extends ClipContext {
		private final BlockPos gone;
		private final BlockPos solid;

		Ray(Vec3 from, Vec3 to, LivingEntity entity, BlockPos gone, BlockPos solid) {
			super(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, entity);
			this.gone = gone;
			this.solid = solid;
		}

		@Override
		public VoxelShape getBlockShape(BlockState state, BlockGetter level, BlockPos pos) {
			if (pos.equals(gone)) return Shapes.empty();
			if (pos.equals(solid)) return Shapes.block();
			return super.getBlockShape(state, level, pos);
		}
	}

	/** Jaką część ciała widać ze środka wybuchu (ServerExplosion.getSeenPercent). */
	private static float exposure(Vec3 center, LivingEntity e, BlockPos gone, BlockPos solid) {
		AABB bb = e.getBoundingBox();
		double xs = 1.0 / ((bb.maxX - bb.minX) * 2.0 + 1.0);
		double ys = 1.0 / ((bb.maxY - bb.minY) * 2.0 + 1.0);
		double zs = 1.0 / ((bb.maxZ - bb.minZ) * 2.0 + 1.0);
		double xo = (1.0 - Math.floor(1.0 / xs) * xs) / 2.0;
		double zo = (1.0 - Math.floor(1.0 / zs) * zs) / 2.0;
		int seen = 0, count = 0;
		for (double x = 0; x <= 1; x += xs) {
			for (double y = 0; y <= 1; y += ys) {
				for (double z = 0; z <= 1; z += zs) {
					Vec3 from = new Vec3(Mth.lerp(x, bb.minX, bb.maxX) + xo, Mth.lerp(y, bb.minY, bb.maxY), Mth.lerp(z, bb.minZ, bb.maxZ) + zo);
					if (e.level().clip(new Ray(from, center, e, gone, solid)).getType() == HitResult.Type.MISS) seen++;
					count++;
				}
			}
		}
		return count == 0 ? 0f : (float) seen / count;
	}

	/** Obrażenia wybuchu, które naprawdę zejdą z HP (po pancerzu). */
	public static float damage(LivingEntity e, Vec3 center, float radius, BlockPos gone, BlockPos solid) {
		float size = radius * 2f;
		double dist = Math.sqrt(e.distanceToSqr(center)) / size;
		if (dist > 1.0) return 0f;
		double pow = (1.0 - dist) * exposure(center, e, gone, solid);
		float damage = (float) ((pow * pow + pow) / 2.0 * 7.0 * size + 1.0);
		return reduce(e, scale(e.level(), damage), 0f, true);
	}

	private static float scale(Level level, float damage) {
		Difficulty d = level.getDifficulty();
		if (d == Difficulty.PEACEFUL) return 0f;
		if (d == Difficulty.EASY) return Math.min(damage / 2f + 1f, damage);
		return d == Difficulty.HARD ? damage * 1.5f : damage;
	}

	/** @param breach ile z działania pancerza zabiera broń (Breach: 0,15 za poziom) */
	static float reduce(LivingEntity e, float damage, float breach, boolean blast) {
		float armor = e.getArmorValue();
		float toughness = 2f + (float) e.getAttributeValue(Attributes.ARMOR_TOUGHNESS) / 4f;
		float effective = Mth.clamp(armor - damage / toughness, armor * 0.2f, 20f) / 25f;
		damage *= 1f - Mth.clamp(effective - breach, 0f, 1f);
		MobEffectInstance resistance = e.getEffect(MobEffects.RESISTANCE);
		if (resistance != null) damage *= Math.max(0f, 1f - (resistance.getAmplifier() + 1) * 0.2f);
		int points = 0;
		for (EquipmentSlot slot : new EquipmentSlot[] {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET}) {
			ItemStack stack = e.getItemBySlot(slot);
			points += Util.enchantmentLevel(stack, Enchantments.PROTECTION);
			if (blast) points += 2 * Util.enchantmentLevel(stack, Enchantments.BLAST_PROTECTION);
		}
		return damage * (1f - Math.min(20, points) / 25f);
	}

	/** Czy ten wybuch by cię zabił. Totem się nie liczy. */
	public static boolean kills(LocalPlayer me, Vec3 center, float radius, BlockPos gone, BlockPos solid) {
		if (me.isCreative() || me.isSpectator()) return false;
		return damage(me, center, radius, gone, solid) + MARGIN >= me.getHealth() + me.getAbsorptionAmount();
	}

	/** Środek wybuchu kryształu stojącego na danym bloku. */
	public static Vec3 crystalOn(BlockPos base) {
		return new Vec3(base.getX() + 0.5, base.getY() + 1.0, base.getZ() + 0.5);
	}

	/** Czy w tym wymiarze anchor ustawia odrodzenie zamiast wybuchać (Nether). */
	public static boolean anchorSafeHere(Minecraft client, BlockPos pos) {
		return client.level.environmentAttributes().getValue(net.minecraft.world.attribute.EnvironmentAttributes.RESPAWN_ANCHOR_WORKS, pos);
	}
}
