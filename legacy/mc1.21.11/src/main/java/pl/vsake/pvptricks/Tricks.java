package pl.vsake.pvptricks;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.network.ClientPlayerInteractionManager;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.EquippableComponent;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Formatting;
import net.minecraft.util.Hand;
import pl.vsake.pvptricks.mixin.InteractionManagerAccessor;

import java.util.function.Predicate;

/** Techniki pod jeden klawisz: wind charge pod nogi, perła w wind charge, zamiana elytry z napierśnikiem. */
public final class Tricks {
	/** Slot napierśnika w ekwipunku gracza (PlayerScreenHandler). */
	private static final int CHEST_HANDLER_SLOT = 6;

	private static int windIn = -1;
	private static float windYaw;
	private static float windPitch;

	private Tricks() {
	}

	public static void reset() {
		windIn = -1;
	}

	/** Koniec ticka klienta: odlicza do wind charga wysyłanego za perłą. */
	public static void tick(MinecraftClient client) {
		if (windIn < 0 || client.player == null) return;
		if (windIn-- > 0) return;
		int wind = findHotbar(client.player.getInventory(), stack -> stack.isOf(Items.WIND_CHARGE));
		if (wind >= 0) use(client, wind, windYaw, windPitch, PvpTricksMod.config.pearlShow);
	}

	/** Wind charge prosto pod nogi, razem ze skokiem. */
	public static void windJump(MinecraftClient client) {
		ClientPlayerEntity player = client.player;
		if (player == null) return;
		Config cfg = PvpTricksMod.config;
		int wind = findHotbar(player.getInventory(), stack -> stack.isOf(Items.WIND_CHARGE));
		if (wind < 0) {
			message(player, "pvptricks.msg.wind.missing");
			return;
		}
		float pitch = player.getPitch();
		if (!use(client, wind, player.getYaw(), 90f, cfg.windShow)) return;
		if (cfg.windShow) Visuals.flick(0f, 90f - pitch, 2);
		if (cfg.windJump && player.isOnGround()) player.jump();
	}

	/**
	 * Perła, a za nią wind charge w tę samą stronę. Wind charge leci stałą prędkością, perła zwalnia,
	 * więc wind charge ją wyprzedza - wtedy perła w niego trafia i teleportuje gracza w to miejsce w powietrzu.
	 */
	public static void windPearl(MinecraftClient client) {
		ClientPlayerEntity player = client.player;
		if (player == null || windIn >= 0) return;
		Config cfg = PvpTricksMod.config;
		PlayerInventory inv = player.getInventory();
		int pearl = findHotbar(inv, stack -> stack.isOf(Items.ENDER_PEARL));
		int wind = findHotbar(inv, stack -> stack.isOf(Items.WIND_CHARGE));
		if (pearl < 0 || wind < 0) {
			message(player, "pvptricks.msg.pearl.missing");
			return;
		}
		if (player.getItemCooldownManager().isCoolingDown(inv.getStack(pearl))
				|| player.getItemCooldownManager().isCoolingDown(inv.getStack(wind))) {
			message(player, "pvptricks.msg.pearl.cooldown");
			return;
		}
		float yaw = player.getYaw();
		float pitch = cfg.pearlUp ? -90f : player.getPitch();
		float realPitch = player.getPitch();
		if (!use(client, pearl, yaw, pitch, cfg.pearlShow)) return;
		if (cfg.pearlShow) Visuals.flick(0f, pitch - realPitch, cfg.pearlDelay + 2);
		if (cfg.pearlDelay <= 0) {
			use(client, wind, yaw, pitch, cfg.pearlShow);
		} else {
			windYaw = yaw;
			windPitch = pitch;
			windIn = cfg.pearlDelay - 1;
		}
	}

	/** Zamienia to, co gracz ma na klacie: elytra na napierśnik albo odwrotnie. */
	public static void elytraSwap(MinecraftClient client) {
		ClientPlayerEntity player = client.player;
		if (player == null || client.interactionManager == null) return;
		if (player.currentScreenHandler != player.playerScreenHandler) return;
		boolean wearingElytra = wearingElytra(player);
		if (swapChest(client, !wearingElytra, PvpTricksMod.config.elytraShow)) {
			message(player, wearingElytra ? "pvptricks.msg.elytra.off" : "pvptricks.msg.elytra.on", Formatting.GREEN);
		} else {
			message(player, wearingElytra ? "pvptricks.msg.elytra.nochest" : "pvptricks.msg.elytra.none");
		}
	}

	static boolean wearingElytra(ClientPlayerEntity player) {
		return player.getEquippedStack(EquipmentSlot.CHEST).contains(DataComponentTypes.GLIDER);
	}

	/** Czy w ekwipunku (hotbar albo reszta) jest elytra / napierśnik do założenia. */
	static boolean hasChestItem(ClientPlayerEntity player, boolean elytra) {
		PlayerInventory inv = player.getInventory();
		Predicate<ItemStack> wanted = chestItem(elytra);
		for (int i = 0; i < 36; i++) {
			if (wanted.test(inv.getStack(i))) return true;
		}
		return false;
	}

	private static Predicate<ItemStack> chestItem(boolean elytra) {
		return stack -> {
			EquippableComponent equippable = stack.get(DataComponentTypes.EQUIPPABLE);
			return equippable != null && equippable.slot() == EquipmentSlot.CHEST
					&& stack.contains(DataComponentTypes.GLIDER) == elytra;
		};
	}

	/**
	 * Zakłada elytrę ({@code toElytra}) albo napierśnik. Z hotbara - tak jak ręcznie, prawym przyciskiem
	 * z przedmiotem w ręce; z reszty ekwipunku - przez kliknięcia w slot napierśnika.
	 */
	static boolean swapChest(MinecraftClient client, boolean toElytra, boolean show) {
		ClientPlayerEntity player = client.player;
		ClientPlayerInteractionManager manager = client.interactionManager;
		if (player == null || manager == null) return false;
		if (player.currentScreenHandler != player.playerScreenHandler) return false;
		if (wearingElytra(player) == toElytra && !player.getEquippedStack(EquipmentSlot.CHEST).isEmpty()) return true;

		Predicate<ItemStack> wanted = chestItem(toElytra);
		PlayerInventory inv = player.getInventory();
		int hotbar = findHotbar(inv, wanted);
		if (hotbar >= 0) return use(client, hotbar, player.getYaw(), player.getPitch(), show);
		for (int i = PlayerInventory.getHotbarSize(); i < 36; i++) {
			if (!wanted.test(inv.getStack(i))) continue;
			int syncId = player.playerScreenHandler.syncId;
			manager.clickSlot(syncId, i, 0, SlotActionType.PICKUP, player);
			manager.clickSlot(syncId, CHEST_HANDLER_SLOT, 0, SlotActionType.PICKUP, player);
			manager.clickSlot(syncId, i, 0, SlotActionType.PICKUP, player);
			return true;
		}
		return false;
	}

	/**
	 * Używa przedmiotu z danego slotu hotbara z podanym obrotem, w jednym ticku:
	 * zmiana slotu, prawy przycisk, powrót na poprzedni slot i poprzedni obrót.
	 */
	static boolean use(MinecraftClient client, int slot, float yaw, float pitch, boolean show) {
		ClientPlayerEntity player = client.player;
		ClientPlayerInteractionManager manager = client.interactionManager;
		if (player == null || manager == null || player.isUsingItem() || player.isSpectator()) return false;
		PlayerInventory inv = player.getInventory();
		if (player.getItemCooldownManager().isCoolingDown(inv.getStack(slot))) return false;

		int previous = inv.getSelectedSlot();
		float realYaw = player.getYaw(), realPitch = player.getPitch();
		inv.setSelectedSlot(slot);
		player.setYaw(yaw);
		player.setPitch(pitch);
		ActionResult result = manager.interactItem(player, Hand.MAIN_HAND); // zmiana slotu + pakiet użycia z obrotem
		player.setYaw(realYaw);
		player.setPitch(realPitch);
		inv.setSelectedSlot(previous);
		((InteractionManagerAccessor) manager).pvptricks$syncSelectedSlot();

		if (show) {
			Visuals.showSlot(slot);
			if (result instanceof ActionResult.Success success && success.swingSource() == ActionResult.SwingSource.CLIENT) {
				player.swingHand(Hand.MAIN_HAND);
			}
		}
		return result.isAccepted();
	}

	static int findHotbar(PlayerInventory inv, Predicate<ItemStack> predicate) {
		for (int i = 0; i < PlayerInventory.getHotbarSize(); i++) {
			if (predicate.test(inv.getStack(i))) return i;
		}
		return -1;
	}

	private static void message(ClientPlayerEntity player, String key) {
		message(player, key, Formatting.YELLOW);
	}

	private static void message(ClientPlayerEntity player, String key, Formatting color) {
		player.sendMessage(Text.translatable(key).formatted(color), true);
	}
}
