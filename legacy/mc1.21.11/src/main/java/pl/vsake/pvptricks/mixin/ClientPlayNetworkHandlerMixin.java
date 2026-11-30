package pl.vsake.pvptricks.mixin;

import net.minecraft.client.network.ClientPlayNetworkHandler;
import net.minecraft.network.packet.s2c.play.EntitySpawnS2CPacket;
import net.minecraft.network.packet.s2c.play.EntityVelocityUpdateS2CPacket;
import net.minecraft.network.packet.s2c.play.PlayerPositionLookS2CPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import pl.vsake.pvptricks.BedPearl;
import pl.vsake.pvptricks.PvpTricksMod;

/**
 * Perła na łóżko czyta z pakietów serwera dokładny start i prędkość własnej perły oraz miejsce,
 * w które perła przeniosła gracza. Wszystko po obsłudze pakietu przez grę, już w wątku klienta.
 */
@Mixin(ClientPlayNetworkHandler.class)
public abstract class ClientPlayNetworkHandlerMixin {
	@Inject(method = "onEntitySpawn", at = @At("RETURN"))
	private void pvptricks$pearlSpawned(EntitySpawnS2CPacket packet, CallbackInfo ci) {
		try {
			BedPearl.onSpawn(packet);
		} catch (RuntimeException e) {
			// Błąd w liczeniu toru nie może zerwać połączenia z serwerem.
			PvpTricksMod.LOGGER.warn("Perła na łóżko: błąd przy pojawieniu się perły", e);
		}
	}

	@Inject(method = "onEntityVelocityUpdate", at = @At("RETURN"))
	private void pvptricks$pearlVelocity(EntityVelocityUpdateS2CPacket packet, CallbackInfo ci) {
		try {
			BedPearl.onVelocity(packet.getEntityId(), packet.getVelocity());
		} catch (RuntimeException e) {
			PvpTricksMod.LOGGER.warn("Perła na łóżko: błąd przy prędkości perły", e);
		}
	}

	@Inject(method = "onPlayerPositionLook", at = @At("RETURN"))
	private void pvptricks$teleported(PlayerPositionLookS2CPacket packet, CallbackInfo ci) {
		try {
			BedPearl.onTeleport();
		} catch (RuntimeException e) {
			PvpTricksMod.LOGGER.warn("Perła na łóżko: błąd przy teleporcie", e);
		}
	}
}
