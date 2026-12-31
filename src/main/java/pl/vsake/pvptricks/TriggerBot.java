package pl.vsake.pvptricks;

import pl.vsake.pvptricks.mixin.MinecraftClientAccessor;

import com.mojang.blaze3d.platform.InputConstants;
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
 * Triggerbot: gdy celownik jest na przeciwniku, mod sam klika atak. W trybie 1.9+ raz, gdy cios się
 * naładuje, a w trybie 1.8 ciągle, w ustawionym tempie (CPS) i z ustawionym rozrzutem odstępów.
 * Klik idzie przez Minecraft.startAttack, czyli tak jak kliknięcie myszą - działają na nim wszystkie
 * techniki (knockback displacement, swapy, timing krytyków i tarczy, przyjaciele).
 */
public final class TriggerBot {
	private static final Random RANDOM = new Random();
	/** Tyle kliknięć najwyżej wychodzi w jednym ticku. */
	private static final int MAX_CLICKS = 2;

	private static int targetId = -1;
	/** Ticki do kliknięcia w obecny cel; -1 = jeszcze nie wylosowane. */
	private static int wait = -1;
	/** Tryb 1.8: kiedy wypada następne kliknięcie (ms) i czy seria trwa. */
	private static double nextClick;
	private static boolean clicking;

	private TriggerBot() {
	}

	/** Tryb 1.8 jest włączony: kliknięcia idą w stałym tempie i nic ich nie wstrzymuje. */
	public static boolean spam() {
		Config cfg = PvpTricksMod.config;
		return cfg.triggerBot && cfg.triggerMode == Config.TriggerMode.SPAM;
	}

	/** Przerwa między kliknięciami w ms; offset od -1 (najkrótsza) do 1 (najdłuższa). */
	static double interval(Config cfg, double offset) {
		return 1000.0 / cfg.triggerCps * (1 + offset * cfg.triggerSpread / 100.0);
	}

	private static double randomInterval(Config cfg) {
		return interval(cfg, RANDOM.nextDouble() * 2 - 1);
	}

	/** Ile kliknięć wypada w tym ticku. Liczy w milisekundach, bo np. 12 CPS to 1,67 ticka. */
	private static int due(Config cfg, double now) {
		if (!clicking) {
			clicking = true;
			// Nowa seria zaczyna się w losowym miejscu rytmu, a krótkie zjechanie z celu go nie zmienia.
			if (nextClick <= now || nextClick > now + interval(cfg, 1)) nextClick = now + RANDOM.nextDouble() * randomInterval(cfg);
		}
		int clicks = 0;
		while (nextClick <= now && clicks < MAX_CLICKS) {
			clicks++;
			nextClick += randomInterval(cfg);
		}
		// Zaległości po przycięciu gry przepadają, zamiast wyjść serią.
		if (nextClick <= now) nextClick = now + randomInterval(cfg);
		return clicks;
	}

	private static void stop() {
		wait = -1;
		clicking = false;
	}

	public static void tick(Minecraft client) {
		tick(client, System.nanoTime() / 1e6);
	}

	private static void tick(Minecraft client, double now) {
		Config cfg = PvpTricksMod.config;
		LocalPlayer player = client.player;
		if (!cfg.triggerBot || player == null || client.level == null || client.gameMode == null
				|| client.gui.screen() != null || !client.mouseHandler.isMouseGrabbed()
				|| player.isUsingItem() || player.isSpectator() || Freecam.active()
				|| cfg.triggerHold && !client.options.keyAttack.isDown()
				|| cfg.triggerWeaponOnly && !player.getMainHandItem().has(DataComponents.WEAPON)
				|| !(client.hitResult instanceof EntityHitResult hit) || !valid(player, hit.getEntity(), cfg)) {
			stop();
			return;
		}
		if (cfg.triggerMode == Config.TriggerMode.SPAM) {
			for (int clicks = due(cfg, now); clicks > 0; clicks--) {
				// Przy trzymanym LPM gra nie zdejmuje blokady po chybieniu, a klikający puszcza przycisk co klik.
				((MinecraftClientAccessor) client).pvptricks$setMissTime(0);
				Keystrokes.click(InputConstants.MOUSE_BUTTON_LEFT);
				((MinecraftClientAccessor) client).pvptricks$doAttack();
			}
			return;
		}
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
		stop();
		targetId = -1;
	}
}
