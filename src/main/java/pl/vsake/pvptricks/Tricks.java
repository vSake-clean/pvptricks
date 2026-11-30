package pl.vsake.pvptricks;

import pl.vsake.pvptricks.mixin.InteractionManagerAccessor;

import java.util.function.Predicate;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.equipment.Equippable;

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
	public static void tick(Minecraft client) {
		if (windIn < 0 || client.player == null) return;
		if (windIn-- > 0) return;
		int wind = findHotbar(client.player.getInventory(), stack -> stack.is(Items.WIND_CHARGE));
		if (wind >= 0) use(client, wind, windYaw, windPitch, PvpTricksMod.config.pearlShow);
	}

	/** Wind charge prosto pod nogi, razem ze skokiem. */
	public static void windJump(Minecraft client) {
		LocalPlayer player = client.player;
		if (player == null) return;
		Config cfg = PvpTricksMod.config;
		int wind = findHotbar(player.getInventory(), stack -> stack.is(Items.WIND_CHARGE));
		if (wind < 0) {
			message(player, "pvptricks.msg.wind.missing");
			return;
		}
		float pitch = player.getXRot();
		if (!use(client, wind, player.getYRot(), 90f, cfg.windShow)) return;
		if (cfg.windShow) Visuals.flick(0f, 90f - pitch, 2);
		if (cfg.windJump && player.onGround()) player.jumpFromGround();
	}

	/**
	 * Perła, a za nią wind charge w tę samą stronę. Wind charge leci stałą prędkością, perła zwalnia,
	 * więc wind charge ją wyprzedza - wtedy perła w niego trafia i teleportuje gracza w to miejsce w powietrzu.
	 */
	public static void windPearl(Minecraft client) {
		LocalPlayer player = client.player;
		if (player == null || windIn >= 0) return;
		Config cfg = PvpTricksMod.config;
		Inventory inv = player.getInventory();
		int pearl = findHotbar(inv, stack -> stack.is(Items.ENDER_PEARL));
		int wind = findHotbar(inv, stack -> stack.is(Items.WIND_CHARGE));
		if (pearl < 0 || wind < 0) {
			message(player, "pvptricks.msg.pearl.missing");
			return;
		}
		if (player.getCooldowns().isOnCooldown(inv.getItem(pearl))
				|| player.getCooldowns().isOnCooldown(inv.getItem(wind))) {
			message(player, "pvptricks.msg.pearl.cooldown");
			return;
		}
		float yaw = player.getYRot();
		float pitch = cfg.pearlUp ? -90f : player.getXRot();
		float realPitch = player.getXRot();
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
	public static void elytraSwap(Minecraft client) {
		LocalPlayer player = client.player;
		if (player == null || client.gameMode == null) return;
		if (player.containerMenu != player.inventoryMenu) return;
		boolean wearingElytra = wearingElytra(player);
		if (swapChest(client, !wearingElytra, PvpTricksMod.config.elytraShow)) {
			message(player, wearingElytra ? "pvptricks.msg.elytra.off" : "pvptricks.msg.elytra.on", ChatFormatting.GREEN);
		} else {
			message(player, wearingElytra ? "pvptricks.msg.elytra.nochest" : "pvptricks.msg.elytra.none");
		}
	}

	static boolean wearingElytra(LocalPlayer player) {
		return player.getItemBySlot(EquipmentSlot.CHEST).has(DataComponents.GLIDER);
	}

	/** Czy w ekwipunku (hotbar albo reszta) jest elytra / napierśnik do założenia. */
	static boolean hasChestItem(LocalPlayer player, boolean elytra) {
		Inventory inv = player.getInventory();
		Predicate<ItemStack> wanted = chestItem(elytra);
		for (int i = 0; i < 36; i++) {
			if (wanted.test(inv.getItem(i))) return true;
		}
		return false;
	}

	private static Predicate<ItemStack> chestItem(boolean elytra) {
		return stack -> {
			Equippable equippable = stack.get(DataComponents.EQUIPPABLE);
			return equippable != null && equippable.slot() == EquipmentSlot.CHEST
					&& stack.has(DataComponents.GLIDER) == elytra;
		};
	}

	/**
	 * Zakłada elytrę ({@code toElytra}) albo napierśnik. Z hotbara - tak jak ręcznie, prawym przyciskiem
	 * z przedmiotem w ręce; z reszty ekwipunku - przez kliknięcia w slot napierśnika.
	 */
	static boolean swapChest(Minecraft client, boolean toElytra, boolean show) {
		LocalPlayer player = client.player;
		MultiPlayerGameMode manager = client.gameMode;
		if (player == null || manager == null) return false;
		if (player.containerMenu != player.inventoryMenu) return false;
		if (wearingElytra(player) == toElytra && !player.getItemBySlot(EquipmentSlot.CHEST).isEmpty()) return true;

		Predicate<ItemStack> wanted = chestItem(toElytra);
		Inventory inv = player.getInventory();
		int hotbar = findHotbar(inv, wanted);
		if (hotbar >= 0) return use(client, hotbar, player.getYRot(), player.getXRot(), show);
		for (int i = Inventory.getSelectionSize(); i < 36; i++) {
			if (!wanted.test(inv.getItem(i))) continue;
			int syncId = player.inventoryMenu.containerId;
			manager.handleContainerInput(syncId, i, 0, ContainerInput.PICKUP, player);
			manager.handleContainerInput(syncId, CHEST_HANDLER_SLOT, 0, ContainerInput.PICKUP, player);
			manager.handleContainerInput(syncId, i, 0, ContainerInput.PICKUP, player);
			return true;
		}
		return false;
	}

	/**
	 * Używa przedmiotu z danego slotu hotbara z podanym obrotem, w jednym ticku:
	 * zmiana slotu, prawy przycisk, powrót na poprzedni slot i poprzedni obrót.
	 */
	static boolean use(Minecraft client, int slot, float yaw, float pitch, boolean show) {
		LocalPlayer player = client.player;
		MultiPlayerGameMode manager = client.gameMode;
		if (player == null || manager == null || player.isUsingItem() || player.isSpectator()) return false;
		Inventory inv = player.getInventory();
		if (player.getCooldowns().isOnCooldown(inv.getItem(slot))) return false;

		int previous = inv.getSelectedSlot();
		float realYaw = player.getYRot(), realPitch = player.getXRot();
		inv.setSelectedSlot(slot);
		player.setYRot(yaw);
		player.setXRot(pitch);
		InteractionResult result = manager.useItem(player, InteractionHand.MAIN_HAND); // zmiana slotu + pakiet użycia z obrotem
		player.setYRot(realYaw);
		player.setXRot(realPitch);
		inv.setSelectedSlot(previous);
		((InteractionManagerAccessor) manager).pvptricks$syncSelectedSlot();

		if (show) {
			Visuals.showSlot(slot);
			if (result instanceof InteractionResult.Success success && success.swingSource() == InteractionResult.SwingSource.PREDICTED) {
				player.swing(InteractionHand.MAIN_HAND, player.getMainHandItem().getInteractAnimation(), false);
			}
		}
		return result.consumesAction();
	}

	static int findHotbar(Inventory inv, Predicate<ItemStack> predicate) {
		for (int i = 0; i < Inventory.getSelectionSize(); i++) {
			if (predicate.test(inv.getItem(i))) return i;
		}
		return -1;
	}

	private static void message(LocalPlayer player, String key) {
		message(player, key, ChatFormatting.YELLOW);
	}

	private static void message(LocalPlayer player, String key, ChatFormatting color) {
		player.sendOverlayMessage(Component.translatable(key).withStyle(color));
	}
}
