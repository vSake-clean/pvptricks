package pl.vsake.pvptricks;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.network.protocol.game.ServerboundPlayerCommandPacket;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.PiercingWeapon;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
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
	public static void startSpear(Minecraft client) {
		LocalPlayer player = client.player;
		if (player == null) return;
		if (mode == Mode.SPEAR) {
			reset();
			message(player, "pvptricks.msg.off", ChatFormatting.GRAY, Component.translatable("pvptricks.name.spearmace"));
			return;
		}
		Inventory inv = player.getInventory();
		if (Tricks.findHotbar(inv, s -> s.is(Items.MACE)) < 0 || LungeSwap.findSpear(inv) < 0) {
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
		if (player.onGround()) {
			int wind = Tricks.findHotbar(inv, s -> s.is(Items.WIND_CHARGE));
			if (wind < 0) {
				message(player, "pvptricks.msg.wind.missing");
				return;
			}
			float pitch = player.getXRot();
			if (!Tricks.use(client, wind, player.getYRot(), 90f, PvpTricksMod.config.spearMaceShow)) return;
			if (PvpTricksMod.config.spearMaceShow) Visuals.flick(0f, 90f - pitch, 2);
			player.jumpFromGround();
			phase = Phase.RISE;
		} else {
			phase = Phase.LUNGE;
		}
		mode = Mode.SPEAR;
	}

	/** Klawisz back staba: uzbraja technikę na najbliższy przelot na elytrze. */
	public static void startElytra(Minecraft client) {
		LocalPlayer player = client.player;
		if (player == null) return;
		Component name = Component.translatable("pvptricks.name.backstab");
		if (mode == Mode.ELYTRA) {
			reset();
			message(player, "pvptricks.msg.off", ChatFormatting.GRAY, name);
			return;
		}
		if (Tricks.findHotbar(player.getInventory(), s -> s.is(Items.MACE)) < 0) {
			message(player, "pvptricks.msg.backstab.missing");
			return;
		}
		Entity target = pickTarget(client, player);
		targetId = target == null ? -1 : target.getId();
		mode = Mode.ELYTRA;
		age = 0;
		message(player, "pvptricks.msg.armed", ChatFormatting.GOLD, name);
	}

	/** Koniec ticka klienta. */
	public static void tick(Minecraft client) {
		LocalPlayer player = client.player;
		if (player == null || client.gameMode == null) {
			reset();
			return;
		}
		if (reopen) {
			reopen = false;
			if (!player.onGround() && Tricks.wearingElytra(player) && player.tryToStartFallFlying()) {
				player.connection.send(new ServerboundPlayerCommandPacket(player, ServerboundPlayerCommandPacket.Action.START_FALL_FLYING));
			}
		}
		if (mode == Mode.NONE) return;
		if (++age > GIVE_UP || !player.isAlive()) {
			reset();
			return;
		}
		Entity target = client.level == null ? null : client.level.getEntity(targetId);
		if (target == null || !target.isAlive()) {
			target = pickTarget(client, player);
			targetId = target == null ? -1 : target.getId();
		}
		if (mode == Mode.SPEAR) spearTick(client, player, target);
		else elytraTick(client, player, target);
	}

	private static void spearTick(Minecraft client, LocalPlayer player, Entity target) {
		if (target == null) {
			reset();
			return;
		}
		switch (phase) {
			case RISE -> {
				// Pchnięcie przy szczycie lotu: wtedy doskok idzie najdalej, zanim zacznie się spadanie.
				if (age > 3 && !player.onGround() && player.getDeltaMovement().y < 0.15) phase = Phase.LUNGE;
				else if (age > 20) reset();
			}
			case LUNGE -> {
				if (player.onGround()) {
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
				if (player.onGround() || player.isInWater()) {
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

	private static void elytraTick(Minecraft client, LocalPlayer player, Entity target) {
		Config cfg = PvpTricksMod.config;
		if (!falling) {
			if (!player.isFallFlying()) {
				// Rozbrojenie dopiero po wylądowaniu - przed startem elytry technika czeka uzbrojona.
				if (player.onGround() && age > 40) reset();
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
		if (player.onGround() || player.isInWater() || target == null) {
			reset();
			return;
		}
		if (lastMoment(player, target)) {
			strike(client, player, target, cfg);
			return;
		}
		// Minęliśmy cel poza zasięgiem: elytra z powrotem, technika dalej uzbrojona.
		Vec3 eye = player.getEyePosition();
		double now = eye.distanceTo(closestPoint(target.getBoundingBox(), eye));
		Vec3 next = eye.add(player.getDeltaMovement().subtract(motion(target)));
		if (now > player.entityInteractionRange() && next.distanceTo(closestPoint(target.getBoundingBox(), next)) > now) {
			falling = false;
			reopen = cfg.backstabReopen;
		}
	}

	private static void closeElytra(LocalPlayer player) {
		// Serwer na START_FALL_FLYING w trakcie lotu odpowiada stopGliding().
		player.connection.send(new ServerboundPlayerCommandPacket(player, ServerboundPlayerCommandPacket.Action.START_FALL_FLYING));
		player.stopFallFlying();
	}

	private static void strike(Minecraft client, LocalPlayer player, Entity target, Config cfg) {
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
	private static int ballisticHitTick(LocalPlayer player, Entity target) {
		double reach = player.entityInteractionRange() - 0.3;
		// Po zamknięciu elytry oczy wracają na wysokość stojącego gracza.
		Vec3 pos = player.position().add(0, 1.62, 0);
		Vec3 v = player.getDeltaMovement();
		Vec3 tv = motion(target);
		AABB box = target.getBoundingBox();
		double gravity = player.getGravity(), fell = 0.0;
		for (int t = 1; t <= FALL_LOOKAHEAD; t++) {
			pos = pos.add(v);
			fell -= Math.min(0.0, v.y);
			v = new Vec3(v.x * 0.91, (v.y - gravity) * 0.98, v.z * 0.91);
			AABB at = box.move(tv.scale(t));
			if (pos.y < at.minY - 1.0) return -1; // spadlibyśmy pod cel
			if (pos.distanceTo(closestPoint(at, pos)) <= reach) return fell > 1.6 ? t : (t <= 1 ? t : -1);
		}
		return -1;
	}

	private static double horizontalDistance(LocalPlayer player, Entity target) {
		double dx = target.getX() - player.getX(), dz = target.getZ() - player.getZ();
		return Math.sqrt(dx * dx + dz * dz);
	}

	/**
	 * Ile kratek w poziomie przeleci gracz w stronę celu, jeśli pchnie teraz: impuls Lunge (0.458 na poziom)
	 * plus obecna prędkość w tę stronę, z oporem powietrza 0.91, aż stopy zejdą na wysokość czubka celu.
	 */
	private static double lungeTravel(LocalPlayer player, Entity target) {
		int spearSlot = LungeSwap.findSpear(player.getInventory());
		if (spearSlot < 0) return 0.0;
		int level = player.level().registryAccess().lookup(net.minecraft.core.registries.Registries.ENCHANTMENT)
				.flatMap(registry -> registry.get(net.minecraft.world.item.enchantment.Enchantments.LUNGE))
				.map(entry -> net.minecraft.world.item.enchantment.EnchantmentHelper.getItemEnchantmentLevel(entry, player.getInventory().getItem(spearSlot)))
				.orElse(0);
		double dx = target.getX() - player.getX(), dz = target.getZ() - player.getZ();
		double len = Math.max(1e-6, Math.sqrt(dx * dx + dz * dz));
		Vec3 v = player.getDeltaMovement();
		double h = 0.458 * level + (v.x * dx + v.z * dz) / len;
		double y = player.getY(), vy = v.y, top = target.getBoundingBox().maxY;
		double gravity = player.getGravity(), travel = 0.0;
		for (int t = 0; t < 80 && y > top; t++) {
			travel += h;
			y += vy;
			h *= 0.91;
			vy = (vy - gravity) * 0.98;
		}
		return travel;
	}

	/** Pchnięcie włócznią z Lunge w poziomie w stronę celu. */
	private static boolean lunge(Minecraft client, LocalPlayer player, Entity target) {
		MultiPlayerGameMode manager = client.gameMode;
		Inventory inv = player.getInventory();
		int spearSlot = LungeSwap.findSpear(inv);
		if (spearSlot < 0 || player.isFallFlying() || player.isInWater() || player.isPassenger()) return false;
		var spear = inv.getItem(spearSlot);
		PiercingWeapon piercing = spear.get(DataComponents.PIERCING_WEAPON);
		if (piercing == null || player.cannotAttackWithItem(spear, 0)) return false;

		float realYaw = player.getYRot(), realPitch = player.getXRot();
		float yaw = yawTo(player.getEyePosition(), target.position());
		int previous = inv.getSelectedSlot();
		boolean show = PvpTricksMod.config.spearMaceShow;
		if (show) {
			Visuals.showSlot(spearSlot);
			Visuals.flick(Mth.wrapDegrees(yaw - realYaw), -realPitch, 3);
		}
		// Lunge bierze kierunek patrzenia i zeruje pion: patrząc w dół, doskok byłby krótszy - stąd pitch 0.
		player.setYRot(yaw);
		player.setXRot(0f);
		player.connection.send(new ServerboundMovePlayerPacket.Rot(yaw, 0f, false, player.horizontalCollision));
		inv.setSelectedSlot(spearSlot);
		manager.piercingAttack(player.getMainHandItem().getAttackAnimation(), piercing);
		inv.setSelectedSlot(previous);
		((InteractionManagerAccessor) manager).pvptricks$syncSelectedSlot();
		player.setYRot(realYaw);
		player.setXRot(realPitch);
		player.connection.send(new ServerboundMovePlayerPacket.Rot(realYaw, realPitch, false, player.horizontalCollision));
		return true;
	}

	/**
	 * Hit mace z hotbara w podany cel: obrót do celu, zmiana slotu, atak, powrót. Atak idzie przez
	 * attackEntity, więc double tap, stun slam i knockback displacement działają tak jak przy zwykłym hicie.
	 */
	static void maceHit(Minecraft client, LocalPlayer player, Entity target, boolean show) {
		MultiPlayerGameMode manager = client.gameMode;
		Inventory inv = player.getInventory();
		int mace = Tricks.findHotbar(inv, s -> s.is(Items.MACE));
		if (mace < 0) return;
		float realYaw = player.getYRot(), realPitch = player.getXRot();
		Vec3 eye = player.getEyePosition();
		Vec3 aim = closestPoint(target.getBoundingBox(), eye);
		float[] rot = Mlg.rotationTo(eye, aim, realYaw);
		int previous = inv.getSelectedSlot();
		if (show) {
			Visuals.showSlot(mace);
			Visuals.flick(Mth.wrapDegrees(rot[0] - realYaw), rot[1] - realPitch, 3);
		}
		// Serwer liczy kierunek odrzutu ze swojego obrotu gracza: odwracamy się do celu.
		player.setYRot(rot[0]);
		player.setXRot(rot[1]);
		player.connection.send(new ServerboundMovePlayerPacket.Rot(rot[0], rot[1], false, player.horizontalCollision));
		PvpTricksMod.LOGGER.info("pvptricks: hit z powietrza mace w {} #{} z {} kratek, upadek {}",
				target.getType().toShortString(), target.getId(),
				String.format(java.util.Locale.ROOT, "%.2f", eye.distanceTo(aim)), String.format(java.util.Locale.ROOT, "%.1f", player.fallDistance));
		inv.setSelectedSlot(mace);
		manager.attack(player, target);
		Util.punch(player);
		inv.setSelectedSlot(previous);
		((InteractionManagerAccessor) manager).pvptricks$syncSelectedSlot();
		player.setYRot(realYaw);
		player.setXRot(realPitch);
		player.connection.send(new ServerboundMovePlayerPacket.Rot(realYaw, realPitch, false, player.horizontalCollision));
	}

	/**
	 * Czy to ostatni tick, w którym hit sięga celu: teraz w zasięgu, a w następnym ticku poza nim,
	 * już się oddalamy albo zaraz lądujemy.
	 */
	static boolean lastMoment(LocalPlayer player, Entity target) {
		double reach = player.entityInteractionRange() - 0.1;
		Vec3 eye = player.getEyePosition();
		AABB box = target.getBoundingBox();
		double now = eye.distanceTo(closestPoint(box, eye));
		if (now > reach) return false;
		Vec3 rel = player.getDeltaMovement().subtract(motion(target));
		Vec3 nextEye = eye.add(rel);
		double next = nextEye.distanceTo(closestPoint(box, nextEye));
		boolean landing = !player.level().noCollision(player, player.getBoundingBox().expandTowards(player.getDeltaMovement()));
		return next > reach || next >= now - 1e-3 || landing;
	}

	/** Cel: byt pod celownikiem albo najbliższy żywy byt (gracz ma pierwszeństwo) w stożku przed celownikiem. */
	private static Entity pickTarget(Minecraft client, LocalPlayer player) {
		if (client.crosshairPickEntity instanceof LivingEntity living && living.isAlive() && !Friends.is(living)) return living;
		if (client.level == null) return null;
		Vec3 eye = player.getEyePosition();
		Vec3 look = player.getLookAngle();
		double cos = Math.cos(Math.toRadians(CONE_DEG));
		Entity best = null;
		double bestScore = Double.MAX_VALUE;
		for (Entity entity : client.level.entitiesForRendering()) {
			if (entity == player || !(entity instanceof LivingEntity living) || !living.isAlive() || entity.isSpectator()) continue;
			if (entity.isInvisible() && !(entity instanceof Player)) continue;
			if (Friends.is(entity)) continue;
			Vec3 to = entity.getBoundingBox().getCenter().subtract(eye);
			double dist = to.length();
			if (dist > SEARCH || dist < 1e-3 || to.normalize().dot(look) < cos) continue;
			double score = dist * (entity instanceof Player ? 0.5 : 1.0);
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
	private static Vec3 motion(Entity target) {
		return new Vec3(target.getX() - target.xo, target.getY() - target.yo, target.getZ() - target.zo);
	}

	private static Vec3 closestPoint(AABB box, Vec3 p) {
		return new Vec3(Mth.clamp(p.x, box.minX, box.maxX), Mth.clamp(p.y, box.minY, box.maxY),
				Mth.clamp(p.z, box.minZ, box.maxZ));
	}

	private static float yawTo(Vec3 from, Vec3 to) {
		return (float) (Mth.atan2(to.z - from.z, to.x - from.x) * Mth.RAD_TO_DEG) - 90f;
	}

	private static void message(LocalPlayer player, String key) {
		player.sendOverlayMessage(Component.translatable(key).withStyle(ChatFormatting.YELLOW));
	}

	private static void message(LocalPlayer player, String key, ChatFormatting color, Object... args) {
		player.sendOverlayMessage(Component.translatable(key, args).withStyle(color));
	}
}
