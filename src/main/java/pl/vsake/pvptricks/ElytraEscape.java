package pl.vsake.pvptricks;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ServerboundPlayerCommandPacket;
import net.minecraft.world.item.Items;

/**
 * Ucieczka na elytrze jednym klawiszem, krok po kroku w kolejnych tickach (jak Easy 360):
 * wind charge pod nogi ze skokiem, w locie zamiana napierśnika na elytrę, otwarcie elytry,
 * fajerwerk z hotbara w kierunku patrzenia. Po wylądowaniu napierśnik wraca na miejsce.
 */
public final class ElytraEscape {
	private enum Phase { IDLE, EQUIP, OPEN, BOOST, FLYING }

	/** Ile ticków po otwarciu bez szybowania uznajemy, że serwer elytry nie otworzył. */
	private static final int OPEN_TRIES = 8;
	/** Tyle ticków na ziemi po locie, zanim napierśnik wróci (serwer musi skończyć szybowanie). */
	private static final int LANDED_TICKS = 2;

	private static Phase phase = Phase.IDLE;
	private static int tick;
	/** Czy przed ucieczką gracz miał napierśnik (albo nic) - wtedy po locie wraca napierśnik. */
	private static boolean returnChest;
	private static int landedFor;

	private ElytraEscape() {
	}

	public static boolean active() {
		return phase != Phase.IDLE;
	}

	public static void reset() {
		phase = Phase.IDLE;
	}

	public static void start(Minecraft client) {
		LocalPlayer player = client.player;
		if (player == null || client.gameMode == null) return;
		Config cfg = PvpTricksMod.config;
		if (phase != Phase.IDLE && phase != Phase.FLYING) {
			// Ponowne wciśnięcie przed startem przerywa; założona już elytra wróci na napierśnik po lądowaniu.
			phase = Phase.FLYING;
			message(player, "pvptricks.msg.escape.cancel");
			return;
		}
		if (player.containerMenu != player.inventoryMenu || player.isPassenger() || player.getAbilities().flying) return;

		boolean wearing = Tricks.wearingElytra(player);
		if (!wearing && !Tricks.hasChestItem(player, true)) {
			message(player, "pvptricks.msg.elytra.none");
			return;
		}
		int firework = Tricks.findHotbar(player.getInventory(), stack -> stack.is(Items.FIREWORK_ROCKET));
		if (firework < 0) {
			message(player, "pvptricks.msg.escape.firework");
			return;
		}

		if (player.onGround()) {
			int wind = Tricks.findHotbar(player.getInventory(), stack -> stack.is(Items.WIND_CHARGE));
			if (wind < 0) {
				message(player, "pvptricks.msg.wind.missing");
				return;
			}
			float pitch = player.getXRot();
			if (!Tricks.use(client, wind, player.getYRot(), 90f, cfg.escapeShow)) {
				message(player, "pvptricks.msg.escape.wind");
				return;
			}
			if (cfg.escapeShow) Visuals.flick(0f, 90f - pitch, 2);
			player.jumpFromGround();
		}
		// Już w powietrzu: od razu elytra, bez wind charga.
		returnChest = phase == Phase.FLYING ? returnChest : !wearing;
		phase = Phase.EQUIP;
		tick = 0;
		landedFor = 0;
	}

	/** Koniec ticka klienta. */
	public static void tick(Minecraft client) {
		if (phase == Phase.IDLE) return;
		LocalPlayer player = client.player;
		if (player == null || !player.isAlive()) {
			phase = Phase.IDLE;
			return;
		}
		Config cfg = PvpTricksMod.config;
		tick++;
		switch (phase) {
			case EQUIP -> {
				if (tick < 1) return;
				if (!Tricks.swapChest(client, true, cfg.escapeShow)) {
					message(player, "pvptricks.msg.elytra.none");
					phase = Phase.IDLE;
					return;
				}
				phase = Phase.OPEN;
			}
			case OPEN -> {
				if (tick < cfg.escapeOpenDelay) return;
				if (player.isFallFlying()) {
					phase = Phase.BOOST;
					return;
				}
				if (!player.onGround() && !player.isInWater() && !player.onClimbable() && player.tryToStartFallFlying()) {
					// To samo, co robi gra po wciśnięciu skoku w powietrzu.
					player.connection.send(new ServerboundPlayerCommandPacket(player, ServerboundPlayerCommandPacket.Action.START_FALL_FLYING));
					phase = Phase.BOOST;
				} else if (tick > cfg.escapeOpenDelay + OPEN_TRIES) {
					message(player, "pvptricks.msg.escape.open");
					phase = Phase.FLYING; // napierśnik i tak wraca
				}
			}
			case BOOST -> {
				if (!player.isFallFlying()) {
					message(player, "pvptricks.msg.escape.open");
					phase = Phase.FLYING;
					return;
				}
				int firework = Tricks.findHotbar(player.getInventory(), stack -> stack.is(Items.FIREWORK_ROCKET));
				if (firework >= 0) Tricks.use(client, firework, player.getYRot(), player.getXRot(), cfg.escapeShow);
				phase = Phase.FLYING;
			}
			case FLYING -> {
				boolean landed = !player.isFallFlying() && (player.onGround() || player.isInWater());
				landedFor = landed ? landedFor + 1 : 0;
				if (landedFor < LANDED_TICKS) return;
				if (returnChest && Tricks.wearingElytra(player)) Tricks.swapChest(client, false, cfg.escapeShow);
				phase = Phase.IDLE;
			}
			default -> {
			}
		}
	}

	private static void message(LocalPlayer player, String key) {
		player.sendOverlayMessage(Component.translatable(key).withStyle(ChatFormatting.YELLOW));
	}
}
