package pl.vsake.pvptricks;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.component.DataComponents;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.BlocksAttacks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Auto tarcza: podnosi tarczę, gdy ktoś spada na ciebie z mace albo leci strzała. Bierze ją z lewej ręki,
 * a gdy jest tam co innego (totem), na chwilę przełącza się na tarczę z hotbara.
 */
public final class AutoShield {
	private static final int ARROW_TICKS = 20;
	/** Tyle ticków tarcza zostaje w górze po ostatnim zagrożeniu. */
	private static final int LINGER = 4;
	private static final int MAX_HOLD = 60;

	private static int calm;
	private static int held;

	private AutoShield() {
	}

	private record Danger(int eta, Vec3 from) {
	}

	public static void tick(Minecraft client) {
		Config cfg = PvpTricksMod.config;
		LocalPlayer p = client.player;
		boolean holding = UseHold.owner() == UseHold.Owner.SHIELD;
		if (!cfg.autoShield || p == null || client.level == null || client.gui.screen() != null || p.isSpectator() || p.isCreative()) {
			if (holding) UseHold.stop(client);
			return;
		}
		int slot = shieldSlot(p);
		Danger danger = danger(client, p, cfg, slot);
		if (holding) {
			calm = danger == null ? calm + 1 : 0;
			if (danger != null && cfg.autoShieldTurn) face(p, danger.from());
			if (calm > LINGER || ++held > MAX_HOLD) UseHold.stop(client);
			return;
		}
		if (danger == null || slot == Integer.MIN_VALUE) return;
		if (cfg.autoShieldTurn) face(p, danger.from());
		// Tarcza kryje tylko przód: podniesiona tyłem do ciosu nic nie da, a spowolni.
		else if (!facing(p, danger.from())) return;
		if (UseHold.owner() == UseHold.Owner.APPLE) UseHold.stop(client);
		if (UseHold.start(client, UseHold.Owner.SHIELD, slot)) calm = held = 0;
	}

	/** -1 lewa ręka, 0-8 hotbar, MIN_VALUE brak (albo tarcza wyłączona toporem). */
	private static int shieldSlot(LocalPlayer p) {
		if (usable(p, p.getOffhandItem())) return -1;
		int slot = Tricks.findHotbar(p.getInventory(), s -> usable(p, s));
		return slot >= 0 ? slot : Integer.MIN_VALUE;
	}

	private static boolean usable(LocalPlayer p, ItemStack stack) {
		return stack.is(Items.SHIELD) && stack.has(DataComponents.BLOCKS_ATTACKS) && !p.getCooldowns().isOnCooldown(stack);
	}

	private static Danger danger(Minecraft client, LocalPlayer p, Config cfg, int slot) {
		// Tarcza blokuje dopiero kilka ticków po podniesieniu, a pakiet jeszcze leci do serwera.
		ItemStack shield = slot == Integer.MIN_VALUE ? ItemStack.EMPTY : slot < 0 ? p.getOffhandItem() : p.getInventory().getItem(slot);
		BlocksAttacks blocks = shield.get(DataComponents.BLOCKS_ATTACKS);
		int lead = (blocks == null ? 5 : blocks.blockDelayTicks()) + Util.rttTicks(client) + 4;
		Danger best = null;
		if (cfg.autoShieldMace) {
			MaceAlarm.Threat t = MaceAlarm.threat();
			if (t != null && t.eta() >= 0 && t.eta() <= lead) best = new Danger(t.eta(), t.impact());
		}
		if (cfg.autoShieldArrows) {
			for (Entity e : client.level.getEntities(p, p.getBoundingBox().inflate(48), e -> e instanceof AbstractArrow)) {
				int eta = arrowEta(p, (AbstractArrow) e);
				if (eta >= 0 && eta <= lead && (best == null || eta < best.eta())) best = new Danger(eta, e.position());
			}
		}
		return best;
	}

	/** Za ile ticków strzała wejdzie w hitbox; -1 gdy nie wejdzie. */
	private static int arrowEta(LocalPlayer p, AbstractArrow arrow) {
		Vec3 v = Util.motion(arrow);
		if (arrow.getOwner() == p || !arrow.isAlive()) return -1;
		if (v.lengthSqr() < 0.04) {
			// Pierwszy tick po pojawieniu się: jeszcze bez ruchu, prędkość jest z pakietu. Wbita w blok stoi dłużej.
			if (arrow.tickCount > 1) return -1;
			v = arrow.getDeltaMovement();
		}
		AABB box = p.getBoundingBox().inflate(0.4);
		Vec3 pos = arrow.position();
		for (int i = 1; i <= ARROW_TICKS; i++) {
			Vec3 next = pos.add(v);
			if (box.contains(pos) || box.clip(pos, next).isPresent()) return i;
			pos = next;
			v = v.scale(0.99).add(0, -0.05, 0);
		}
		return -1;
	}

	private static float yawTo(LocalPlayer p, Vec3 from) {
		return (float) (Mth.atan2(from.z - p.getZ(), from.x - p.getX()) * Mth.RAD_TO_DEG) - 90f;
	}

	private static boolean overhead(LocalPlayer p, Vec3 from) {
		return Math.hypot(from.x - p.getX(), from.z - p.getZ()) < 0.4;
	}

	private static boolean facing(LocalPlayer p, Vec3 from) {
		return overhead(p, from) || Math.abs(Mth.wrapDegrees(yawTo(p, from) - p.getYRot())) < 85f;
	}

	private static void face(LocalPlayer p, Vec3 from) {
		if (!overhead(p, from) && !facing(p, from)) p.setYRot(p.getYRot() + Mth.wrapDegrees(yawTo(p, from) - p.getYRot()));
	}

	public static void reset() {
		calm = held = 0;
	}
}
