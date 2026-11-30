package pl.vsake.pvptricks;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.network.protocol.game.ServerboundPlayerCommandPacket;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.MaceItem;
import net.minecraft.world.item.component.Weapon;

/**
 * Techniki opakowujące pojedynczy pakiet ataku: {@link #before} idzie do serwera tuż przed nim,
 * {@link #after} tuż po. Knockback displacement, attribute swap, topór na tarczę, stun slam
 * i zdjęcie sprintu pod krytyka.
 */
public final class AttackTricks {
	private static boolean spoofedYaw;
	private static boolean forcedSprint;
	private static boolean wasSprinting;
	private static boolean swapped;
	private static boolean droppedSprint;
	/** Slot, z którego przeszliśmy na topór; -1 gdy ten hit nie idzie toporem. */
	private static int axeReturnSlot = -1;
	private static boolean slamAfterAxe;
	/** Trwa drugi hit stun slama (mace zaraz po toporze) - bez ponownego sięgania po topór. */
	private static boolean followUp;
	/** Slot mace, na który wracamy po pierwszym hicie double tapa; -1 gdy ten hit nie jest double tapem. */
	private static int doubleTapReturnSlot = -1;
	/** Ustawiane na czas hitu, po którym elytra ma zostać (back stab z ponownym otwarciem). */
	static boolean keepElytra;

	private AttackTricks() {
	}

	/** Slot hotbara z bronią wyłączającą tarczę (topór); wybiera tę, która wyłącza na najdłużej. -1 gdy brak. */
	public static int findShieldBreaker(Inventory inv) {
		int best = -1;
		float bestSeconds = 0f;
		for (int i = 0; i < Inventory.getSelectionSize(); i++) {
			Weapon weapon = inv.getItem(i).get(DataComponents.WEAPON);
			if (weapon != null && weapon.disableBlockingForSeconds() > bestSeconds) {
				best = i;
				bestSeconds = weapon.disableBlockingForSeconds();
			}
		}
		return best;
	}

	/** Broń na pierwszy hit double tapa: miecz, a bez niego topór. -1 gdy brak. */
	public static int findPopper(Inventory inv) {
		int axe = -1;
		for (int i = 0; i < Inventory.getSelectionSize(); i++) {
			ItemStack stack = inv.getItem(i);
			if (stack.is(net.minecraft.tags.ItemTags.SWORDS)) return i;
			if (axe < 0 && stack.is(net.minecraft.tags.ItemTags.AXES)) axe = i;
		}
		return axe;
	}

	/** Czy w ręce jest mace, a upadek jest dość długi, żeby serwer doliczył obrażenia z uderzenia z góry. */
	public static boolean slamReady(Player player) {
		return player.getMainHandItem().is(Items.MACE) && MaceItem.canSmashAttack(player);
	}

	/**
	 * Czy najbliższy hit w podniesioną tarczę pójdzie bronią, która ją wyłączy:
	 * trzymaną w ręce albo podmienioną przez topór na tarczę / stun slam.
	 */
	public static boolean willBreakShield(Player player) {
		if (player.getSecondsToDisableBlocking() > 0f) return true;
		Config cfg = PvpTricksMod.config;
		if (!cfg.axeSwap && !(cfg.stunSlam && slamReady(player))) return false;
		return findShieldBreaker(player.getInventory()) >= 0;
	}

	/** Wołane na początku attackEntity, przed syncSelectedSlot() i pakietem ataku. */
	public static void before(ClientPacketListener net, Player player, Entity target) {
		Config cfg = PvpTricksMod.config;
		Inventory inv = player.getInventory();

		// Hit mace w elytrze: najpierw napierśnik (pancerz na wymianę ciosów). Pakiety zakładania idą przed
		// pakietem ataku, więc serwer przy hicie widzi już napierśnik.
		if (!followUp && cfg.maceChest && !keepElytra && player instanceof net.minecraft.client.player.LocalPlayer self
				&& self.getMainHandItem().is(Items.MACE) && Tricks.wearingElytra(self) && Tricks.hasChestItem(self, false)) {
			if (Tricks.swapChest(Minecraft.getInstance(), false, cfg.elytraShow)) {
				PvpTricksMod.LOGGER.info("pvptricks: hit mace w elytrze - zakładam napierśnik");
			}
		}

		if (!followUp && (cfg.axeSwap || cfg.stunSlam)
				&& target instanceof LivingEntity living
				&& player.getSecondsToDisableBlocking() <= 0f) {
			boolean slam = cfg.stunSlam && slamReady(player);
			if ((cfg.axeSwap || slam)
					&& AutoHit.shieldRaised(player, living, Util.rttTicks(Minecraft.getInstance()))) {
				int axe = findShieldBreaker(inv);
				if (axe >= 0) {
					// Serwer bierze "czy broń wyłącza tarczę" z przedmiotu w ręce w chwili hitu.
					// Zablokowany hit i tak nie zadaje obrażeń ani odrzutu, więc pozostałe techniki
					// zostają uzbrojone na następne uderzenie.
					axeReturnSlot = inv.getSelectedSlot();
					slamAfterAxe = slam;
					if (slam ? cfg.stunShow : cfg.axeShow) Visuals.showSlot(axe);
					inv.setSelectedSlot(axe); // attackEntity zaraz samo wyśle zmianę slotu
					return;
				}
			}
		}

		// Double tap: spadając z mace, najpierw hit mieczem (zbija totem, jeśli jest śmiertelny), a w tym samym
		// ticku slam mace. Drugi hit w czasie nietykalności zadaje nadwyżkę ponad pierwszy, a bonus za upadek
		// serwer dolicza w całości - przebija absorpcję z totemu, zanim cel zdąży założyć drugi.
		if (!followUp && cfg.doubleTap && target instanceof LivingEntity && slamReady(player)) {
			int popper = findPopper(inv);
			if (popper >= 0) {
				doubleTapReturnSlot = inv.getSelectedSlot();
				if (cfg.doubleTapShow) Visuals.showSlot(popper);
				inv.setSelectedSlot(popper); // attackEntity zaraz samo wyśle zmianę slotu
				return;
			}
		}

		if (cfg.swapAlways || PvpTricksMod.swapArmed) {
			PvpTricksMod.swapArmed = false;
			if (cfg.slot1 != cfg.slot2 && inv.getSelectedSlot() == cfg.slot1) {
				if (cfg.swapShow) Visuals.showSlot(cfg.slot2);
				// attackEntity zaraz samo wyśle zmianę slotu (syncSelectedSlot)
				inv.setSelectedSlot(cfg.slot2);
				swapped = true;
			}
		}

		boolean kb = cfg.kbAlways || PvpTricksMod.kbArmed;
		if (kb) {
			PvpTricksMod.kbArmed = false;
			if (cfg.kbForceSprint) {
				// Serwer zeruje flagę sprintu po każdym hicie z odrzutem, a klient nie wysyła jej
				// ponownie, dopóki realnie nie przerwie sprintu. Bez tego dodatkowy odrzut
				// (jedyny, którego kierunek zależy od yaw) często w ogóle nie istnieje.
				wasSprinting = player.isSprinting();
				net.send(new ServerboundPlayerCommandPacket(player, ServerboundPlayerCommandPacket.Action.START_SPRINTING));
				forcedSprint = true;
			}
			float offset = cfg.direction == Config.Direction.AUTO
					? KbAuto.choose(player, target, (cfg.kbForceSprint || player.isSprinting())
							&& player.getAttackStrengthScale(0.5f) > 0.9f)
					: cfg.yawOffset();
			if (offset != 0f) {
				net.send(new ServerboundMovePlayerPacket.Rot(
						player.getYRot() + offset, player.getXRot(), player.onGround(), player.horizontalCollision));
				spoofedYaw = true;
			}
			if (cfg.kbShow) Visuals.flick(offset);
		}

		// Krytyk nie wchodzi w sprincie. Zdejmujemy sprint także po stronie klienta, żeby jego własna
		// symulacja hitu zgadzała się z serwerem (bez hamowania jak po hicie ze sprintu).
		if (cfg.critTiming && cfg.critDropSprint && !(kb && cfg.kbForceSprint)
				&& player.isSprinting() && target instanceof LivingEntity && AutoHit.critConditions(player)) {
			net.send(new ServerboundPlayerCommandPacket(player, ServerboundPlayerCommandPacket.Action.STOP_SPRINTING));
			player.setSprinting(false);
			droppedSprint = true;
		}
	}

	/**
	 * Wołane na końcu attackEntity, po pakiecie ataku.
	 *
	 * @param attackAgain wysyła kolejny atak w ten sam cel (drugi hit stun slama)
	 */
	public static void after(ClientPacketListener net, Player player, Runnable syncSelectedSlot, Runnable attackAgain) {
		if (spoofedYaw) {
			spoofedYaw = false;
			net.send(new ServerboundMovePlayerPacket.Rot(
					player.getYRot(), player.getXRot(), player.onGround(), player.horizontalCollision));
		}
		if (forcedSprint) {
			forcedSprint = false;
			// Klient, który nie sprintował, uważa że serwer też ma sprint wyłączony - przywracamy to.
			if (!wasSprinting) {
				net.send(new ServerboundPlayerCommandPacket(player, ServerboundPlayerCommandPacket.Action.STOP_SPRINTING));
			}
		}
		if (droppedSprint) {
			droppedSprint = false;
			player.setSprinting(true);
			net.send(new ServerboundPlayerCommandPacket(player, ServerboundPlayerCommandPacket.Action.START_SPRINTING));
		}
		if (swapped) {
			swapped = false;
			if (PvpTricksMod.config.returnToSlot1) {
				player.getInventory().setSelectedSlot(PvpTricksMod.config.slot1);
				syncSelectedSlot.run();
			}
		}
		if (doubleTapReturnSlot >= 0) {
			int slot = doubleTapReturnSlot;
			doubleTapReturnSlot = -1;
			player.getInventory().setSelectedSlot(slot);
			syncSelectedSlot.run();
			followUp = true;
			try {
				attackAgain.run();
			} finally {
				followUp = false;
			}
			return;
		}
		if (axeReturnSlot >= 0) {
			int slot = axeReturnSlot;
			boolean slam = slamAfterAxe;
			axeReturnSlot = -1;
			slamAfterAxe = false;
			player.getInventory().setSelectedSlot(slot);
			syncSelectedSlot.run();
			if (slam) {
				// Tarcza już wyłączona, a zablokowany hit nie zużył upadku: mace wchodzi w tym samym ticku.
				followUp = true;
				try {
					attackAgain.run();
				} finally {
					followUp = false;
				}
			}
		}
	}
}
