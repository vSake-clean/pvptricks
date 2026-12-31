package pl.vsake.pvptricks;

import pl.vsake.pvptricks.mixin.MinecraftClientAccessor;

import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.BlocksAttacks;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Bicie przy trzymanym przycisku ataku, zgrane z:
 * - tickami obrażeń od ognia/trucizny/withera na celu (tick sync),
 * - momentami, w których cel nie zasłania się tarczą (shield timing),
 * - momentem, w którym własny hit wchodzi jako krytyk (crit timing).
 * Gdy żaden moduł nie jest "zaangażowany" dla celu pod celownikiem, nic się nie zmienia względem vanilli.
 */
public final class AutoHit {
	public enum Decision {
		/** Żaden moduł nie dotyczy tego celu - zachowanie vanilla. */
		NOT_ENGAGED,
		/** Hit teraz trafiłby w zły moment - czekamy. */
		WAIT,
		/** Dobry moment na hit. */
		GO
	}

	/** Ostatni zaobserwowany tick obrażeń okresowych dla jednego celu. */
	private static final class Track {
		long lastDot = Long.MIN_VALUE / 2;
		String kind = "";
		boolean fire;
		/** Odstęp między tickami obrażeń; 0 = jeszcze nieznany. */
		int period;
	}

	/** Przez tyle ticków po tickach obrażeń ofiara ma i-frame'y (timeUntilRegen > 10). */
	private static final int IFRAME_TICKS = 10;
	/** Jak długo "pamiętamy" kliknięcie wstrzymane przez moduł (starcza na pełny okres trucizny). */
	private static final int PENDING_TICKS = 26;
	private static final float MIN_COOLDOWN = 0.95f;

	private static final Map<Integer, Track> TRACKS = new HashMap<>();
	private static long ticks;
	private static long pendingUntil = -1;
	private static boolean internalAttack;

	private AutoHit() {
	}

	/** Z pakietu obrażeń. Serwer wysyła go tylko dla trafień, które zaczynają nowe i-frame'y. */
	public static void onDamaged(LivingEntity entity, DamageSource source) {
		if (source.getEntity() != null) return;
		boolean fire = source.is(DamageTypeTags.IS_FIRE);
		if (!fire && !source.is(DamageTypes.MAGIC) && !source.is(DamageTypes.WITHER)) return;

		Track track = TRACKS.computeIfAbsent(entity.getId(), id -> new Track());
		String kind = source.getMsgId();
		long gap = ticks - track.lastDot;
		if (source.is(DamageTypes.ON_FIRE)) {
			track.period = 20; // podpalony byt obrywa co 20 ticków
		} else if (!kind.equals(track.kind)) {
			track.period = 0;
		} else if (gap >= 5 && gap <= 60) {
			track.period = (int) gap;
		}
		track.kind = kind;
		track.fire = fire;
		track.lastDot = ticks;
	}

	public static Decision decide(Minecraft client) {
		Config cfg = PvpTricksMod.config;
		if (!cfg.tickSync && !cfg.shieldTiming && !cfg.critTiming) return Decision.NOT_ENGAGED;
		// PvP 1.8: liczy się stałe tempo klikania, więc żaden klik nie czeka na lepszy moment.
		if (TriggerBot.spam()) return Decision.NOT_ENGAGED;
		LocalPlayer player = client.player;
		if (player == null
				|| !(client.hitResult instanceof EntityHitResult hit)
				|| !(hit.getEntity() instanceof LivingEntity target)
				|| !target.isAlive()
				|| Friends.blocksHit(target)) { // w przyjaciela hit i tak nie wyjdzie
			return Decision.NOT_ENGAGED;
		}

		int rtt = Util.rttTicks(client);
		boolean engaged = false;

		if (cfg.shieldTiming && holdsShield(target)) {
			engaged = true;
			if (shieldWouldBlock(player, target, rtt)) {
				if (cfg.shieldShow) Feedback.waiting(Component.translatable("pvptricks.show.wait.shield"), 0xFF7777FF);
				return Decision.WAIT;
			}
		}

		if (cfg.tickSync) {
			Track track = TRACKS.get(target.getId());
			if (track != null && tickEngaged(track, target)) {
				engaged = true;
				if (!tickAllows(track, cfg.tickMode, rtt)) {
					if (cfg.tickShow) Feedback.waiting(Component.translatable("pvptricks.show.wait.tick"), 0xFFFF55FF);
					return Decision.WAIT;
				}
			}
		}

		if (cfg.critTiming && critPossible(player, cfg)) {
			engaged = true;
			if (!critConditions(player)) { // jeszcze się wznosimy
				if (cfg.critShow) Feedback.waiting(Component.translatable("pvptricks.show.wait.crit"), 0xFFFFFF55);
				return Decision.WAIT;
			}
		}

		return engaged ? Decision.GO : Decision.NOT_ENGAGED;
	}

	/**
	 * Warunki krytyka po stronie atakującego, te same co na serwerze (poza sprintem i naładowaniem ataku).
	 * Stan klienta po jego ticku jest tym, co serwer będzie miał po odebraniu wysłanego właśnie pakietu ruchu.
	 */
	public static boolean critConditions(Player player) {
		return player.fallDistance > 0.0
				&& !player.onGround()
				&& !player.onClimbable()
				&& !player.isInWater()
				&& !player.isMobilityRestricted()
				&& !player.isPassenger();
	}

	/** Czy gracz jest w skoku/locie, w którym krytyk w ogóle może wejść (teraz albo gdy zacznie spadać). */
	private static boolean critPossible(LocalPlayer player, Config cfg) {
		if (player.onGround() || player.onClimbable() || player.isInWater() || player.isPassenger()
				|| player.isMobilityRestricted() || player.isFallFlying() || player.getAbilities().flying
				|| player.hasEffect(MobEffects.LEVITATION) || player.hasEffect(MobEffects.SLOW_FALLING)) {
			return false;
		}
		// Hit ze sprintu nie jest krytykiem: wymuszony sprint pod knockback displacement albo sprint,
		// którego nie wolno nam zdjąć.
		if ((cfg.kbAlways || PvpTricksMod.kbArmed) && cfg.kbForceSprint) return false;
		return cfg.critDropSprint || !player.isSprinting();
	}

	/** Czy seria ticków obrażeń na celu nadal trwa (spodziewamy się kolejnego ticka). */
	private static boolean tickEngaged(Track track, LivingEntity target) {
		long age = ticks - track.lastDot;
		if (track.fire && !target.isOnFire()) return age <= IFRAME_TICKS;
		return age <= (track.period > 0 ? track.period : 25) + 3;
	}

	/**
	 * @param rtt ping w tickach: tick obrażeń widzimy z opóźnieniem, a nasz hit też leci do serwera,
	 *            więc na serwerze od ticka obrażeń do hitu mija (wiek + rtt) ticków.
	 */
	static boolean tickAllows(Track track, Config.TickMode mode, int rtt) {
		long sinceTick = (ticks - track.lastDot) + rtt;
		if (mode == Config.TickMode.IN_TICK) {
			return sinceTick <= IFRAME_TICKS - 2; // z zapasem, żeby na pewno zmieścić się w i-frame'ach
		}
		int period = track.period;
		if (period > 0 && period < IFRAME_TICKS + 3) return true; // i-frame'y non stop, czystego okna nie ma
		if (sinceTick <= IFRAME_TICKS) return false;
		return period <= 0 || sinceTick < period - 1; // nie tuż przed kolejnym tickiem
	}

	private static boolean holdsShield(LivingEntity target) {
		return target.getMainHandItem().has(DataComponents.BLOCKS_ATTACKS)
				|| target.getOffhandItem().has(DataComponents.BLOCKS_ATTACKS);
	}

	/** Czy hit wysłany teraz ma czekać, bo tarcza by go zablokowała, a my jej tym hitem nie wyłączymy. */
	static boolean shieldWouldBlock(Player attacker, LivingEntity target, int rtt) {
		if (AttackTricks.willBreakShield(attacker)) return false; // topór: bijemy w tarczę, żeby ją wyłączyć
		return shieldRaised(attacker, target, rtt);
	}

	/** Czy hit wysłany teraz trafi w podniesioną tarczę, gdy dotrze do serwera. */
	public static boolean shieldRaised(LivingEntity attacker, LivingEntity target, int rtt) {
		if (!target.isUsingItem()) return false;
		ItemStack active = target.getUseItem();
		BlocksAttacks blocks = active.get(DataComponents.BLOCKS_ATTACKS);
		if (blocks == null) return false;
		// Tarcza blokuje dopiero po kilku tickach od podniesienia - przy niskim pingu zdążymy przed nią.
		// +2: podniesienie widzimy do ticka później, a hit dociera w kolejnym ticku serwera.
		if (target.getTicksUsingItem() + rtt + 2 < blocks.blockDelayTicks()) return false;

		Vec3 facing = target.calculateViewVector(0f, target.getYHeadRot());
		Vec3 toAttacker = attacker.position().subtract(target.position());
		toAttacker = new Vec3(toAttacker.x, 0.0, toAttacker.z);
		if (toAttacker.lengthSqr() < 1.0e-6) return true;
		double angle = Math.toDegrees(Math.acos(Math.clamp(toAttacker.normalize().dot(facing), -1.0, 1.0)));
		return angle <= 100.0; // tarcza kryje 90° na boki; 10° zapasu na obrót celu w trakcie lotu pakietu
	}

	/** Z doAttack: czy zwykłe kliknięcie ma zostać wstrzymane do lepszego momentu. */
	public static boolean shouldHoldClick(Minecraft client) {
		if (internalAttack) return false;
		if (decide(client) != Decision.WAIT) return false;
		pendingUntil = ticks + PENDING_TICKS;
		return true;
	}

	public static void tick(Minecraft client) {
		ticks++;
		if (ticks % 200 == 0) TRACKS.values().removeIf(track -> ticks - track.lastDot > 200);

		LocalPlayer player = client.player;
		if (player == null || client.level == null || client.gui.screen() != null || !client.mouseHandler.isMouseGrabbed()) {
			pendingUntil = -1;
			return;
		}
		boolean held = client.options.keyAttack.isDown();
		if (!held && ticks > pendingUntil) return;
		if (player.isUsingItem()) return;

		Decision decision = decide(client);
		if (decision == Decision.NOT_ENGAGED) pendingUntil = -1;
		if (decision != Decision.GO) return;
		if (player.getAttackStrengthScale(0.5f) < MIN_COOLDOWN) return;

		internalAttack = true;
		try {
			((MinecraftClientAccessor) client).pvptricks$doAttack();
		} finally {
			internalAttack = false;
		}
		pendingUntil = -1;
	}

	public static void reset() {
		TRACKS.clear();
		pendingUntil = -1;
	}
}
