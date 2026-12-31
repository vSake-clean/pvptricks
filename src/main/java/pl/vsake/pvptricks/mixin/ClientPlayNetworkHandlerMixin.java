package pl.vsake.pvptricks.mixin;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundAddEntityPacket;
import net.minecraft.network.protocol.game.ClientboundEntityEventPacket;
import net.minecraft.network.protocol.game.ClientboundPlayerCombatKillPacket;
import net.minecraft.network.protocol.game.ClientboundPlayerPositionPacket;
import net.minecraft.network.protocol.game.ClientboundSetActionBarTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetEntityDataPacket;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSystemChatPacket;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import pl.vsake.pvptricks.BedPearl;
import pl.vsake.pvptricks.KillFx;
import pl.vsake.pvptricks.TargetHud;
import pl.vsake.pvptricks.PearlFollow;
import pl.vsake.pvptricks.PvpTricksMod;

/**
 * Perła na łóżko czyta z pakietów serwera dokładny start i prędkość własnej perły oraz miejsce,
 * w które perła przeniosła gracza, a kill effect: śmierć przeciwnika i wiadomości o niej. Wszystko po obsłudze pakietu przez grę, już w wątku klienta.
 */
@Mixin(ClientPacketListener.class)
public abstract class ClientPlayNetworkHandlerMixin {
	@Shadow private ClientLevel level;

	@Inject(method = "handleAddEntity", at = @At("RETURN"))
	private void pvptricks$pearlSpawned(ClientboundAddEntityPacket packet, CallbackInfo ci) {
		try {
			BedPearl.onSpawn(packet);
		} catch (RuntimeException e) {
			// Błąd w liczeniu toru nie może zerwać połączenia z serwerem.
			PvpTricksMod.LOGGER.warn("Perła na łóżko: błąd przy pojawieniu się perły", e);
		}
		try {
			PearlFollow.onSpawn(packet);
		} catch (RuntimeException e) {
			PvpTricksMod.LOGGER.warn("Pościg perłą: błąd przy pojawieniu się perły", e);
		}
	}

	@Inject(method = "handleSetEntityMotion", at = @At("RETURN"))
	private void pvptricks$pearlVelocity(ClientboundSetEntityMotionPacket packet, CallbackInfo ci) {
		try {
			BedPearl.onVelocity(packet.id(), packet.movement());
		} catch (RuntimeException e) {
			PvpTricksMod.LOGGER.warn("Perła na łóżko: błąd przy prędkości perły", e);
		}
		try {
			PearlFollow.onVelocity(packet.id(), packet.movement());
		} catch (RuntimeException e) {
			PvpTricksMod.LOGGER.warn("Pościg perłą: błąd przy prędkości perły", e);
		}
	}

	@Inject(method = "handleMovePlayer", at = @At("RETURN"))
	private void pvptricks$teleported(ClientboundPlayerPositionPacket packet, CallbackInfo ci) {
		try {
			BedPearl.onTeleport();
		} catch (RuntimeException e) {
			PvpTricksMod.LOGGER.warn("Perła na łóżko: błąd przy teleporcie", e);
		}
	}

	/** 3 to animacja śmierci, 35 zużyty totem. */
	@Inject(method = "handleEntityEvent", at = @At("RETURN"))
	private void pvptricks$died(ClientboundEntityEventPacket packet, CallbackInfo ci) {
		if (level == null) return;
		if (packet.getEventId() == 3) {
			KillFx.onDying(packet.getEntity(level));
			TargetHud.onDeath(packet.getEntity(level));
		} else if (packet.getEventId() == 35) {
			TargetHud.onTotem(packet.getEntity(level));
		}
	}

	/** Serwer potrafi w jednym ticku pokazać 0 HP i od razu uleczyć gracza, więc nie można czekać na koniec ticka. */
	@Inject(method = "handleSetEntityData", at = @At("RETURN"))
	private void pvptricks$health(ClientboundSetEntityDataPacket packet, CallbackInfo ci) {
		if (level != null && level.getEntity(packet.id()) instanceof Player player && player.isDeadOrDying()) KillFx.onDying(player);
	}

	@Inject(method = "handlePlayerCombatKill", at = @At("RETURN"))
	private void pvptricks$ownDeath(ClientboundPlayerCombatKillPacket packet, CallbackInfo ci) {
		KillFx.onOwnDeath();
	}

	@Inject(method = "handleSystemChat", at = @At("RETURN"))
	private void pvptricks$chat(ClientboundSystemChatPacket packet, CallbackInfo ci) {
		pvptricks$message(packet.content());
	}

	@Inject(method = "setActionBarText", at = @At("RETURN"))
	private void pvptricks$actionBar(ClientboundSetActionBarTextPacket packet, CallbackInfo ci) {
		pvptricks$message(packet.text());
	}

	@Inject(method = "setTitleText", at = @At("RETURN"))
	private void pvptricks$title(ClientboundSetTitleTextPacket packet, CallbackInfo ci) {
		pvptricks$message(packet.text());
	}

	@Inject(method = "setSubtitleText", at = @At("RETURN"))
	private void pvptricks$subtitle(ClientboundSetSubtitleTextPacket packet, CallbackInfo ci) {
		pvptricks$message(packet.text());
	}

	@Unique
	private static void pvptricks$message(Component text) {
		try {
			KillFx.onMessage(text);
		} catch (RuntimeException e) {
			PvpTricksMod.LOGGER.warn("Kill effect: błąd przy czytaniu wiadomości", e);
		}
	}
}
