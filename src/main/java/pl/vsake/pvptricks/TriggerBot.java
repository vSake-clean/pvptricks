package pl.vsake.pvptricks;

import pl.vsake.pvptricks.mixin.MinecraftClientAccessor;

import java.util.Random;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.EntityHitResult;

/**
 * Triggerbot: gdy celownik jest na przeciwniku, a cios jest naładowany, mod sam klika atak.
 * Klik idzie przez Minecraft.startAttack, czyli tak jak kliknięcie myszą - działają na nim wszystkie
 * techniki (knockback displacement, swapy, timing krytyków i tarczy, przyjaciele).
 */
public final class TriggerBot {
	private static final Random RANDOM = new Random();

	private static int targetId = -1;
	/** Ticki do kliknięcia w obecny cel; -1 = jeszcze nie wylosowane. */
	private static int wait = -1;

	private TriggerBot() {
	}

	public static void tick(Minecraft client) {
		Config cfg = PvpTricksMod.config;
		LocalPlayer player = client.player;
		if (!cfg.triggerBot || player == null || client.level == null || client.gameMode == null
				|| client.gui.screen() != null || !client.mouseHandler.isMouseGrabbed()
				|| player.isUsingItem() || player.isSpectator() || Freecam.active()) {
			wait = -1;
			return;
		}
		if (!(client.hitResult instanceof EntityHitResult hit) || !valid(player, hit.getEntity(), cfg)) {
			wait = -1;
			return;
		}
		if (cfg.triggerWeaponOnly && !player.getMainHandItem().has(DataComponents.WEAPON)) return;
		if (player.getAttackStrengthScale(0.5f) < cfg.triggerCharge / 100f) return;

		Entity target = hit.getEntity();
		if (wait < 0 || target.getId() != targetId) {
			targetId = target.getId();
			wait = cfg.triggerDelay > 0 ? RANDOM.nextInt(cfg.triggerDelay + 1) : 0;
		}
		if (wait-- > 0) return;
		((MinecraftClientAccessor) client).pvptricks$doAttack();
		wait = -1;
	}

	private static boolean valid(LocalPlayer player, Entity entity, Config cfg) {
		if (!(entity instanceof LivingEntity living) || !living.isAlive() || entity instanceof ArmorStand) return false;
		if (Friends.is(entity)) return false;
		if (entity instanceof Player other) {
			return !other.isCreative() && !other.isSpectator() && !player.isAlliedTo(other);
		}
		return !cfg.triggerPlayersOnly;
	}

	public static void reset() {
		wait = -1;
		targetId = -1;
	}
}
