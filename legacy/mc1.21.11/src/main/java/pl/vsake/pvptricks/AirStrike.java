package pl.vsake.pvptricks;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.network.ClientPlayerInteractionManager;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.PiercingWeaponComponent;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.Items;
import net.minecraft.network.packet.c2s.play.ClientCommandC2SPacket;
import net.minecraft.network.packet.c2s.play.PlayerMoveC2SPacket;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Hand;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import pl.vsake.pvptricks.mixin.InteractionManagerAccessor;

/**
 * Ataki z powietrza z mace, uderzające "w ostatnim momencie" - wtedy, gdy cel jest jeszcze w zasięgu,
 * a w następnym ticku już by nie był (albo zaraz lądujesz). Im później hit, tym dłuższy upadek i większy bonus.
 *
 * <ul>
 * <li><b>Spear macing</b>: z ziemi wind charge w górę; w powietrzu pchnięcie włócznią z Lunge w stronę celu
 * (poziomy doskok nad niego), potem slam mace z hotbara.</li>
 * <li><b>Back stab na elytrze</b>: lecisz na cel, przelatujesz przez niego, w ostatniej chwili elytra się zamyka
 * (bonus mace nie działa przy szybowaniu), odwracasz się i bijesz mace z całym nurkowaniem; potem elytra znów się otwiera.</li>
 * </ul>
 */
public final class AirStrike {
	private enum Mode { NONE, SPEAR, ELYTRA }

	private enum Phase { RISE, LUNGE, FALL }

	/** Po tylu tickach bez hitu technika się rozbraja. */
	private static final int GIVE_UP = 100;
	/** Cel wybierany w stożku przed celownikiem o tym kącie i do tej odległości. */
	private static final double CONE_DEG = 25.0;
	private static final double SEARCH = 48.0;

	private static Mode mode = Mode.NONE;
	private static Phase phase;
	private static int age;
	private static int targetId = -1;
	/** Elytra zamknięta przez nas do hitu - w następnym ticku otwieramy ją z powrotem. */
	private static boolean reopen;
	/** Back stab: elytra zamknięta, swobodny spadek na cel. */
	private static boolean falling;
	/** Na tyle ticków do przodu liczymy tor spadku po zamknięciu elytry. */
	private static final int FALL_LOOKAHEAD = 12;

	private AirStrike() {
	}

	public static boolean spearActive() {
		return mode == Mode.SPEAR;
	}

	public static boolean elytraActive() {
		return mode == Mode.ELYTRA;
	}

	public static void reset() {
		mode = Mode.NONE;
		reopen = false;
		falling = false;
		targetId = -1;
	}

	/** Klawisz spear macing. */
	public static void startSpear(MinecraftClient client) {
		ClientPlayerEntity player = client.player;
		if (player == null) return;
		if (mode == Mode.SPEAR) {
			reset();
			message(player, "pvptricks.msg.off", Formatting.GRAY, Text.translatable("pvptricks.name.spearmace"));
			return;
		}
		PlayerInventory inv = player.getInventory();
		if (Tricks.findHotbar(inv, s -> s.isOf(Items.MACE)) < 0 || LungeSwap.findSpear(inv) < 0) {
			message(player, "pvptricks.msg.spearmace.missing");
			return;
		}
		Entity target = pickTarget(client, player);
		if (target == null) {
			message(player, "pvptricks.msg.strike.notarget");
			return;
		}
		targetId = target.getId();
		age = 0;
		if (player.isOnGround()) {
			int wind = Tricks.findHotbar(inv, s -> s.isOf(Items.WIND_CHARGE));
			if (wind < 0) {
				message(player, "pvptricks.msg.wind.missing");
				return;
			}
			float pitch = player.getPitch();
			if (!Tricks.use(client, wind, player.getYaw(), 90f, PvpTricksMod.config.spearMaceShow)) return;
			if (PvpTricksMod.config.spearMaceShow) Visuals.flick(0f, 90f - pitch, 2);
			player.jump();
			phase = Phase.RISE;
		} else {
			phase = Phase.LUNGE;
		}
		mode = Mode.SPEAR;
	}

	/** Klawisz back staba: uzbraja technikę na najbliższy przelot na elytrze. */
	public static void startElytra(MinecraftClient client) {
		ClientPlayerEntity player = client.player;
		if (player == null) return;
		Text name = Text.translatable("pvptricks.name.backstab");
		if (mode == Mode.ELYTRA) {
			reset();
			message(player, "pvptricks.msg.off", Formatting.GRAY, name);
			return;
		}
		if (Tricks.findHotbar(player.getInventory(), s -> s.isOf(Items.MACE)) < 0) {
			message(player, "pvptricks.msg.backstab.missing");
			return;
		}
		Entity target = pickTarget(client, player);
		targetId = target == null ? -1 : target.getId();
		mode = Mode.ELYTRA;
		age = 0;
		message(player, "pvptricks.msg.armed", Formatting.GOLD, name);
	}

	/** Koniec ticka klienta. */
	public static void tick(MinecraftClient client) {
		ClientPlayerEntity player = client.player;
		if (player == null || client.interactionManager == null) {
			reset();
			return;
		}
		if (reopen) {
			reopen = false;
			if (!player.isOnGround() && Tricks.wearingElytra(player) && player.checkGliding()) {
				player.networkHandler.sendPacket(new ClientCommandC2SPacket(player, ClientCommandC2SPacket.Mode.START_FALL_FLYING));
			}
		}
		if (mode == Mode.NONE) return;
		if (++age > GIVE_UP || !player.isAlive()) {
			reset();
			return;
		}
		Entity target = client.world == null ? null : client.world.getEntityById(targetId);
		if (target == null || !target.isAlive()) {
			target = pickTarget(client, player);
			targetId = target == null ? -1 : target.getId();
		}
		if (mode == Mode.SPEAR) spearTick(client, player, target);
		else elytraTick(client, player, target);
	}

	private static void spearTick(MinecraftClient client, ClientPlayerEntity player, Entity target) {
		if (target == null) {
			reset();
			return;
		}
		switch (phase) {
			case RISE -> {
				// Pchnięcie przy szczycie lotu: wtedy doskok idzie najdalej, zanim zacznie się spadanie.
				if (age > 3 && !player.isOnGround() && player.getVelocity().y < 0.15) phase = Phase.LUNGE;
				else if (age > 20) reset();
			}
			case LUNGE -> {
				if (player.isOnGround()) {
					reset();
					return;
				}
				// Pchnięcie dopiero wtedy, gdy doskok w czasie, który został do spadnięcia na wysokość celu,
				// doniesie nad cel, a nie za niego (Lunge III z samego szczytu przerzuciłby o kilkanaście kratek).
				if (lungeTravel(player, target) > horizontalDistance(player, target) + 0.3) return;
				if (lunge(client, player, target)) phase = Phase.FALL;
				else if (age > 30) reset();
			}
			case FALL -> {
				if (player.isOnGround() || player.isTouchingWater()) {
					reset();
					return;
				}
				if (player.fallDistance > 1.5 && lastMoment(player, target)) {
					maceHit(client, player, target, PvpTricksMod.config.spearMaceShow);
					reset();
				}
			}
		}
	}

	private static void elytraTick(MinecraftClient client, ClientPlayerEntity player, Entity target) {
		Config cfg = PvpTricksMod.config;
		if (!falling) {
			if (!player.isGliding()) {
				// Rozbrojenie dopiero po wylądowaniu - przed startem elytry technika czeka uzbrojona.
				if (player.isOnGround() && age > 40) reset();
				return;
			}
			if (target == null) return;
			// Serwer przy szybowaniu co tick obcina upadek do 1 kratki, więc bonus mace daje tylko swobodny spadek
			// po zamknięciu elytry. Zamykamy ją najwcześniej, jak się da, ale tak, żeby tor spadku dalej przechodził
			// w zasięgu celu.
			int hitIn = ballisticHitTick(player, target);
			if (hitIn < 0) {
				// Swobodny spadek nie doniesie do celu: przynajmniej hit w ostatniej chwili przelotu (mały bonus).
				if (lastMoment(player, target)) {
					closeElytra(player);
					strike(client, player, target, cfg);
				}
				return;
			}
			PvpTricksMod.LOGGER.info("pvptricks: back stab - zamykam elytrę, cel w zasięgu za {} ticków", hitIn);
			closeElytra(player);
			if (hitIn <= 1 && lastMoment(player, target)) {
				strike(client, player, target, cfg);
				return;
			}
			falling = true;
			return;
		}
		if (player.isOnGround() || player.isTouchingWater() || target == null) {
			reset();
			return;
		}
		if (lastMoment(player, target)) {
			strike(client, player, target, cfg);
			return;
		}
		// Minęliśmy cel poza zasięgiem: elytra z powrotem, technika dalej uzbrojona.
		Vec3d eye = player.getEyePos();
		double now = eye.distanceTo(closestPoint(target.getBoundingBox(), eye));
		Vec3d next = eye.add(player.getVelocity().subtract(motion(target)));
		if (now > player.getEntityInteractionRange() && next.distanceTo(closestPoint(target.getBoundingBox(), next)) > now) {
			falling = false;
			reopen = cfg.backstabReopen;
		}
	}

	private static void closeElytra(ClientPlayerEntity player) {
		// Serwer na START_FALL_FLYING w trakcie lotu odpowiada stopGliding().
		player.networkHandler.sendPacket(new ClientCommandC2SPacket(player, ClientCommandC2SPacket.Mode.START_FALL_FLYING));
		player.stopGliding();
	}

	private static void strike(MinecraftClient client, ClientPlayerEntity player, Entity target, Config cfg) {
		// Back stab z ponownym otwarciem elytry: elytra musi zostać na plecach.
		AttackTricks.keepElytra = cfg.backstabReopen;
		try {
			maceHit(client, player, target, cfg.backstabShow);
		} finally {
			AttackTricks.keepElytra = false;
		}
		reset();
		reopen = cfg.backstabReopen;
	}

	/**
	 * Za ile ticków swobodnego spadku (bez elytry) cel znajdzie się w zasięgu ręki, licząc od teraz;
	 * -1 gdy w ciągu {@link #FALL_LOOKAHEAD} ticków tor nie przechodzi koło celu albo spadek byłby za krótki na bonus.
	 */
	private static int ballisticHitTick(ClientPlayerEntity player, Entity target) {
		double reach = player.getEntityInteractionRange() - 0.3;
		// Po zamknięciu elytry oczy wracają na wysokość stojącego gracza.
		Vec3d pos = player.getEntityPos().add(0, 1.62, 0);
		Vec3d v = player.getVelocity();
		Vec3d tv = motion(target);
		Box box = target.getBoundingBox();
		double gravity = player.getFinalGravity(), fell = 0.0;
		for (int t = 1; t <= FALL_LOOKAHEAD; t++) {
			pos = pos.add(v);
			fell -= Math.min(0.0, v.y);
			v = new Vec3d(v.x * 0.91, (v.y - gravity) * 0.98, v.z * 0.91);
			Box at = box.offset(tv.multiply(t));
			if (pos.y < at.minY - 1.0) return -1; // spadlibyśmy pod cel
			if (pos.distanceTo(closestPoint(at, pos)) <= reach) return fell > 1.6 ? t : (t <= 1 ? t : -1);
		}
		return -1;
	}

	private static double horizontalDistance(ClientPlayerEntity player, Entity target) {
		double dx = target.getX() - player.getX(), dz = target.getZ() - player.getZ();
		return Math.sqrt(dx * dx + dz * dz);
	}

	/**
	 * Ile kratek w poziomie przeleci gracz w stronę celu, jeśli pchnie teraz: impuls Lunge (0.458 na poziom)
	 * plus obecna prędkość w tę stronę, z oporem powietrza 0.91, aż stopy zejdą na wysokość czubka celu.
	 */
	private static double lungeTravel(ClientPlayerEntity player, Entity target) {
		int spearSlot = LungeSwap.findSpear(player.getInventory());
		if (spearSlot < 0) return 0.0;
		int level = player.getEntityWorld().getRegistryManager().getOptional(net.minecraft.registry.RegistryKeys.ENCHANTMENT)
				.flatMap(registry -> registry.getOptional(net.minecraft.enchantment.Enchantments.LUNGE))
				.map(entry -> net.minecraft.enchantment.EnchantmentHelper.getLevel(entry, player.getInventory().getStack(spearSlot)))
				.orElse(0);
		double dx = target.getX() - player.getX(), dz = target.getZ() - player.getZ();
		double len = Math.max(1e-6, Math.sqrt(dx * dx + dz * dz));
		Vec3d v = player.getVelocity();
		double h = 0.458 * level + (v.x * dx + v.z * dz) / len;
		double y = player.getY(), vy = v.y, top = target.getBoundingBox().maxY;
		double gravity = player.getFinalGravity(), travel = 0.0;
		for (int t = 0; t < 80 && y > top; t++) {
			travel += h;
			y += vy;
			h *= 0.91;
			vy = (vy - gravity) * 0.98;
		}
		return travel;
	}

	/** Pchnięcie włócznią z Lunge w poziomie w stronę celu. */
	private static boolean lunge(MinecraftClient client, ClientPlayerEntity player, Entity target) {
		ClientPlayerInteractionManager manager = client.interactionManager;
		PlayerInventory inv = player.getInventory();
		int spearSlot = LungeSwap.findSpear(inv);
		if (spearSlot < 0 || player.isGliding() || player.isTouchingWater() || player.hasVehicle()) return false;
		var spear = inv.getStack(spearSlot);
		PiercingWeaponComponent piercing = spear.get(DataComponentTypes.PIERCING_WEAPON);
		if (piercing == null || player.isBelowMinimumAttackCharge(spear, 0)) return false;

		float realYaw = player.getYaw(), realPitch = player.getPitch();
		float yaw = yawTo(player.getEyePos(), target.getEntityPos());
		int previous = inv.getSelectedSlot();
		boolean show = PvpTricksMod.config.spearMaceShow;
		if (show) {
			Visuals.showSlot(spearSlot);
			Visuals.flick(MathHelper.wrapDegrees(yaw - realYaw), -realPitch, 3);
		}
		// Lunge bierze kierunek patrzenia i zeruje pion: patrząc w dół, doskok byłby krótszy - stąd pitch 0.
		player.setYaw(yaw);
		player.setPitch(0f);
		player.networkHandler.sendPacket(new PlayerMoveC2SPacket.LookAndOnGround(yaw, 0f, false, player.horizontalCollision));
		inv.setSelectedSlot(spearSlot);
		manager.attackWithPiercingWeapon(piercing);
		player.swingHand(Hand.MAIN_HAND);
		inv.setSelectedSlot(previous);
		((InteractionManagerAccessor) manager).pvptricks$syncSelectedSlot();
		player.setYaw(realYaw);
		player.setPitch(realPitch);
		player.networkHandler.sendPacket(new PlayerMoveC2SPacket.LookAndOnGround(realYaw, realPitch, false, player.horizontalCollision));
		return true;
	}

	/**
	 * Hit mace z hotbara w podany cel: obrót do celu, zmiana slotu, atak, powrót. Atak idzie przez
	 * attackEntity, więc double tap, stun slam i knockback displacement działają tak jak przy zwykłym hicie.
	 */
	static void maceHit(MinecraftClient client, ClientPlayerEntity player, Entity target, boolean show) {
		ClientPlayerInteractionManager manager = client.interactionManager;
		PlayerInventory inv = player.getInventory();
		int mace = Tricks.findHotbar(inv, s -> s.isOf(Items.MACE));
		if (mace < 0) return;
		float realYaw = player.getYaw(), realPitch = player.getPitch();
		Vec3d eye = player.getEyePos();
		Vec3d aim = closestPoint(target.getBoundingBox(), eye);
		float[] rot = Mlg.rotationTo(eye, aim, realYaw);
		int previous = inv.getSelectedSlot();
		if (show) {
			Visuals.showSlot(mace);
			Visuals.flick(MathHelper.wrapDegrees(rot[0] - realYaw), rot[1] - realPitch, 3);
		}
		// Serwer liczy kierunek odrzutu ze swojego obrotu gracza: odwracamy się do celu.
		player.setYaw(rot[0]);
		player.setPitch(rot[1]);
		player.networkHandler.sendPacket(new PlayerMoveC2SPacket.LookAndOnGround(rot[0], rot[1], false, player.horizontalCollision));
		PvpTricksMod.LOGGER.info("pvptricks: hit z powietrza mace w {} #{} z {} kratek, upadek {}",
				target.getType().getUntranslatedName(), target.getId(),
				String.format(java.util.Locale.ROOT, "%.2f", eye.distanceTo(aim)), String.format(java.util.Locale.ROOT, "%.1f", player.fallDistance));
		inv.setSelectedSlot(mace);
		manager.attackEntity(player, target);
		player.swingHand(Hand.MAIN_HAND);
		inv.setSelectedSlot(previous);
		((InteractionManagerAccessor) manager).pvptricks$syncSelectedSlot();
		player.setYaw(realYaw);
		player.setPitch(realPitch);
		player.networkHandler.sendPacket(new PlayerMoveC2SPacket.LookAndOnGround(realYaw, realPitch, false, player.horizontalCollision));
	}

	/**
	 * Czy to ostatni tick, w którym hit sięga celu: teraz w zasięgu, a w następnym ticku poza nim,
	 * już się oddalamy albo zaraz lądujemy.
	 */
	static boolean lastMoment(ClientPlayerEntity player, Entity target) {
		double reach = player.getEntityInteractionRange() - 0.1;
		Vec3d eye = player.getEyePos();
		Box box = target.getBoundingBox();
		double now = eye.distanceTo(closestPoint(box, eye));
		if (now > reach) return false;
		Vec3d rel = player.getVelocity().subtract(motion(target));
		Vec3d nextEye = eye.add(rel);
		double next = nextEye.distanceTo(closestPoint(box, nextEye));
		boolean landing = !player.getEntityWorld().isSpaceEmpty(player, player.getBoundingBox().stretch(player.getVelocity()));
		return next > reach || next >= now - 1e-3 || landing;
	}

	/** Cel: byt pod celownikiem albo najbliższy żywy byt (gracz ma pierwszeństwo) w stożku przed celownikiem. */
	private static Entity pickTarget(MinecraftClient client, ClientPlayerEntity player) {
		if (client.targetedEntity instanceof LivingEntity living && living.isAlive() && !Friends.is(living)) return living;
		if (client.world == null) return null;
		Vec3d eye = player.getEyePos();
		Vec3d look = player.getRotationVector();
		double cos = Math.cos(Math.toRadians(CONE_DEG));
		Entity best = null;
		double bestScore = Double.MAX_VALUE;
		for (Entity entity : client.world.getEntities()) {
			if (entity == player || !(entity instanceof LivingEntity living) || !living.isAlive() || entity.isSpectator()) continue;
			if (entity.isInvisible() && !(entity instanceof PlayerEntity)) continue;
			if (Friends.is(entity)) continue;
			Vec3d to = entity.getBoundingBox().getCenter().subtract(eye);
			double dist = to.length();
			if (dist > SEARCH || dist < 1e-3 || to.normalize().dotProduct(look) < cos) continue;
			double score = dist * (entity instanceof PlayerEntity ? 0.5 : 1.0);
			if (score < bestScore) {
				bestScore = score;
				best = entity;
			}
		}
		return best;
	}

	/**
	 * Ruch celu w ostatnim ticku. Prędkość, którą klient trzyma dla innych graczy, nie odpowiada ich ruchowi
	 * (serwer jej nie wysyła), więc liczymy z przesunięcia pozycji.
	 */
	private static Vec3d motion(Entity target) {
		return new Vec3d(target.getX() - target.lastX, target.getY() - target.lastY, target.getZ() - target.lastZ);
	}

	private static Vec3d closestPoint(Box box, Vec3d p) {
		return new Vec3d(MathHelper.clamp(p.x, box.minX, box.maxX), MathHelper.clamp(p.y, box.minY, box.maxY),
				MathHelper.clamp(p.z, box.minZ, box.maxZ));
	}

	private static float yawTo(Vec3d from, Vec3d to) {
		return (float) (MathHelper.atan2(to.z - from.z, to.x - from.x) * MathHelper.DEGREES_PER_RADIAN) - 90f;
	}

	private static void message(ClientPlayerEntity player, String key) {
		player.sendMessage(Text.translatable(key).formatted(Formatting.YELLOW), true);
	}

	private static void message(ClientPlayerEntity player, String key, Formatting color, Object... args) {
		player.sendMessage(Text.translatable(key, args).formatted(color), true);
	}
}
