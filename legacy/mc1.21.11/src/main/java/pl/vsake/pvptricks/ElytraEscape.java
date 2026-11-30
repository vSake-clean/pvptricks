package pl.vsake.pvptricks;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.item.Items;
import net.minecraft.network.packet.c2s.play.ClientCommandC2SPacket;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;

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

	public static void start(MinecraftClient client) {
		ClientPlayerEntity player = client.player;
		if (player == null || client.interactionManager == null) return;
		Config cfg = PvpTricksMod.config;
		if (phase != Phase.IDLE && phase != Phase.FLYING) {
			// Ponowne wciśnięcie przed startem przerywa; założona już elytra wróci na napierśnik po lądowaniu.
			phase = Phase.FLYING;
			message(player, "pvptricks.msg.escape.cancel");
			return;
		}
		if (player.currentScreenHandler != player.playerScreenHandler || player.hasVehicle() || player.getAbilities().flying) return;

		boolean wearing = Tricks.wearingElytra(player);
		if (!wearing && !Tricks.hasChestItem(player, true)) {
			message(player, "pvptricks.msg.elytra.none");
			return;
		}
		int firework = Tricks.findHotbar(player.getInventory(), stack -> stack.isOf(Items.FIREWORK_ROCKET));
		if (firework < 0) {
			message(player, "pvptricks.msg.escape.firework");
			return;
		}

		if (player.isOnGround()) {
			int wind = Tricks.findHotbar(player.getInventory(), stack -> stack.isOf(Items.WIND_CHARGE));
			if (wind < 0) {
				message(player, "pvptricks.msg.wind.missing");
				return;
			}
			float pitch = player.getPitch();
			if (!Tricks.use(client, wind, player.getYaw(), 90f, cfg.escapeShow)) {
				message(player, "pvptricks.msg.escape.wind");
				return;
			}
			if (cfg.escapeShow) Visuals.flick(0f, 90f - pitch, 2);
			player.jump();
		}
		// Już w powietrzu: od razu elytra, bez wind charga.
		returnChest = phase == Phase.FLYING ? returnChest : !wearing;
		phase = Phase.EQUIP;
		tick = 0;
		landedFor = 0;
	}

	/** Koniec ticka klienta. */
	public static void tick(MinecraftClient client) {
		if (phase == Phase.IDLE) return;
		ClientPlayerEntity player = client.player;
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
				if (player.isGliding()) {
					phase = Phase.BOOST;
					return;
				}
				if (!player.isOnGround() && !player.isTouchingWater() && !player.isClimbing() && player.checkGliding()) {
					// To samo, co robi gra po wciśnięciu skoku w powietrzu.
					player.networkHandler.sendPacket(new ClientCommandC2SPacket(player, ClientCommandC2SPacket.Mode.START_FALL_FLYING));
					phase = Phase.BOOST;
				} else if (tick > cfg.escapeOpenDelay + OPEN_TRIES) {
					message(player, "pvptricks.msg.escape.open");
					phase = Phase.FLYING; // napierśnik i tak wraca
				}
			}
			case BOOST -> {
				if (!player.isGliding()) {
					message(player, "pvptricks.msg.escape.open");
					phase = Phase.FLYING;
					return;
				}
				int firework = Tricks.findHotbar(player.getInventory(), stack -> stack.isOf(Items.FIREWORK_ROCKET));
				if (firework >= 0) Tricks.use(client, firework, player.getYaw(), player.getPitch(), cfg.escapeShow);
				phase = Phase.FLYING;
			}
			case FLYING -> {
				boolean landed = !player.isGliding() && (player.isOnGround() || player.isTouchingWater());
				landedFor = landed ? landedFor + 1 : 0;
				if (landedFor < LANDED_TICKS) return;
				if (returnChest && Tricks.wearingElytra(player)) Tricks.swapChest(client, false, cfg.escapeShow);
				phase = Phase.IDLE;
			}
			default -> {
			}
		}
	}

	private static void message(ClientPlayerEntity player, String key) {
		player.sendMessage(Text.translatable(key).formatted(Formatting.YELLOW), true);
	}
}
