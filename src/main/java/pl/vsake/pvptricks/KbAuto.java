package pl.vsake.pvptricks;

import java.util.List;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Kierunek "auto" dla knockback displacement: dla każdego kierunku (przód, lewo, prawo, do siebie)
 * mod liczy, gdzie poleci cel - tak jak serwer: bazowy odrzut 0.4 od atakującego, potem sterowany
 * odrzut w stronę wysłanego yaw - i symuluje jego lot tick po ticku z kolizjami z blokami.
 * Wygrywa kierunek, który wrzuca cel w pustkę, lawę albo w dół za krawędź; gdy żaden tego nie robi,
 * ten, po którym cel ląduje najbliżej krawędzi.
 */
public final class KbAuto {
	/** Przesunięcia yaw względem patrzenia: przód (vanilla), lewo, prawo, do siebie. */
	private static final float[] CANDIDATES = {0f, -90f, 90f, 180f};
	private static final int SIM_TICKS = 40;
	/** Upadek dłuższy niż tyle kratek uznajemy za "za krawędź" (poważne obrażenia albo koniec areny). */
	private static final double DROP = 6.0;
	/** Jak daleko za miejscem lądowania szukamy krawędzi, przy remisie. */
	private static final int EDGE_SCAN = 6;

	private KbAuto() {
	}

	/** Przesunięcie yaw dla tego hitu; 0 = bez zmiany (przód). */
	public static float choose(Player player, Entity target, boolean sprintHit) {
		if (!(target instanceof LivingEntity living) || !(player.level() instanceof ClientLevel world)) return 0f;

		double resist = 1.0 - living.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE);
		if (resist <= 0.0) return 0f;
		double extra = player.getAttributeValue(Attributes.ATTACK_KNOCKBACK);
		extra += world.registryAccess().lookup(Registries.ENCHANTMENT)
				.flatMap(registry -> registry.get(Enchantments.KNOCKBACK))
				.map(entry -> EnchantmentHelper.getItemEnchantmentLevel(entry, player.getMainHandItem()))
				.orElse(0);
		extra = extra / 2.0 + (sprintHit ? 0.5 : 0.0);
		if (extra <= 0.0) return 0f; // nie ma czym sterować

		Vec3 velocity = living.getDeltaMovement();
		// Bazowy odrzut: od atakującego.
		Vec3 v = knock(velocity, living.onGround(), 0.4 * resist, player.getX() - living.getX(), player.getZ() - living.getZ());

		float best = 0f;
		double bestScore = Double.NEGATIVE_INFINITY;
		for (float offset : CANDIDATES) {
			float yaw = (player.getYRot() + offset) * Mth.DEG_TO_RAD;
			Vec3 after = knock(v, living.onGround(), extra * resist, Mth.sin(yaw), -Mth.cos(yaw));
			double score = score(world, living, after);
			// Przy remisie wygrywa wcześniejszy na liście, czyli przód (bez podmiany yaw).
			if (score > bestScore + 1e-6) {
				bestScore = score;
				best = offset;
			}
		}
		return best;
	}

	/** LivingEntity.takeKnockback. */
	private static Vec3 knock(Vec3 v, boolean onGround, double strength, double x, double z) {
		if (strength <= 0.0) return v;
		if (x * x + z * z < 1.0E-5) return v;
		Vec3 push = new Vec3(x, 0.0, z).normalize().scale(strength);
		return new Vec3(v.x / 2.0 - push.x, onGround ? Math.min(0.4, v.y / 2.0 + strength) : v.y, v.z / 2.0 - push.z);
	}

	/**
	 * Ocena kierunku: lawa albo pustka ~1000 (im szybciej, tym lepiej), upadek za krawędź ~500+wysokość,
	 * bezpieczne lądowanie: im bliżej krawędzi, tym lepiej (0..EDGE_SCAN).
	 */
	private static double score(ClientLevel world, LivingEntity target, Vec3 velocity) {
		AABB box = target.getBoundingBox();
		double startY = box.minY;
		double vx = velocity.x, vy = velocity.y, vz = velocity.z;
		double gravity = target.getGravity();
		boolean onGround = false;
		for (int t = 1; t <= SIM_TICKS; t++) {
			Vec3 wanted = new Vec3(vx, vy, vz);
			Vec3 moved = Entity.collideBoundingBox(target, wanted, box, world, List.of());
			box = box.move(moved);
			onGround = wanted.y < 0 && moved.y > wanted.y + 1e-7;

			if (touchesLava(world, box)) return 1000.0 - t;
			if (box.minY < world.getMinY() - 2) return 1000.0 - t;
			if (!onGround && startY - box.minY > DROP
					&& noGroundBelow(world, box, Mth.ceil(box.minY) - world.getMinY() + 1)) {
				return 1000.0 - t; // pod spodem do samego dna nic nie ma: pustka
			}

			if (moved.x != wanted.x) vx = 0;
			if (moved.z != wanted.z) vz = 0;
			if (onGround) {
				vy = -gravity * 0.98; // jak w grze: stojący byt dalej "spada" o ułamek i zostaje na ziemi
				// Wylądował: dalej ślizga się po ziemi już tylko trochę.
				double fell = startY - box.minY;
				if (fell > DROP) return 500.0 + fell;
				if (Math.abs(vx) + Math.abs(vz) < 0.003) break;
				vx *= 0.546;
				vz *= 0.546;
			} else {
				vy = (vy - gravity) * 0.98;
				vx *= 0.91;
				vz *= 0.91;
			}
		}
		double fell = startY - box.minY;
		if (!onGround && fell > DROP) return 500.0 + fell;
		return edgeCloseness(world, box, velocity);
	}

	private static boolean touchesLava(ClientLevel world, AABB box) {
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		for (int x = Mth.floor(box.minX); x <= Mth.floor(box.maxX); x++) {
			for (int y = Mth.floor(box.minY); y <= Mth.floor(box.maxY); y++) {
				for (int z = Mth.floor(box.minZ); z <= Mth.floor(box.maxZ); z++) {
					if (world.getFluidState(pos.set(x, y, z)).is(FluidTags.LAVA)) return true;
				}
			}
		}
		return false;
	}

	/** Czy pod środkiem hitboxa przez {@code depth} kratek nie ma nic, na czym da się stanąć. */
	private static boolean noGroundBelow(ClientLevel world, AABB box, int depth) {
		double cx = (box.minX + box.maxX) / 2, cz = (box.minZ + box.maxZ) / 2;
		int top = Mth.floor(box.minY - 0.01);
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		for (int y = top; y > top - depth && y >= world.getMinY(); y--) {
			pos.set(Mth.floor(cx), y, Mth.floor(cz));
			if (!world.getBlockState(pos).getCollisionShape(world, pos).isEmpty() || !world.getFluidState(pos).isEmpty()) return false;
		}
		return true;
	}

	/** Po bezpiecznym lądowaniu: jak blisko (w kierunku lotu) jest krawędź z dużym spadkiem. */
	private static double edgeCloseness(ClientLevel world, AABB box, Vec3 velocity) {
		double len = Math.sqrt(velocity.x * velocity.x + velocity.z * velocity.z);
		if (len < 1e-4) return 0.0;
		double dx = velocity.x / len, dz = velocity.z / len;
		for (int step = 1; step <= EDGE_SCAN; step++) {
			AABB ahead = box.move(dx * step, 0, dz * step);
			if (noGroundBelow(world, ahead, (int) DROP)) return EDGE_SCAN + 1 - step;
		}
		return 0.0;
	}
}
