package pl.vsake.pvptricks.mixin;

import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundAddEntityPacket;
import net.minecraft.network.protocol.game.ClientboundPlayerPositionPacket;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import pl.vsake.pvptricks.BedPearl;
import pl.vsake.pvptricks.PearlFollow;
import pl.vsake.pvptricks.PvpTricksMod;

/**
 * Perła na łóżko czyta z pakietów serwera dokładny start i prędkość własnej perły oraz miejsce,
 * w które perła przeniosła gracza. Wszystko po obsłudze pakietu przez grę, już w wątku klienta.
 */
@Mixin(ClientPacketListener.class)
public abstract class ClientPlayNetworkHandlerMixin {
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
}
