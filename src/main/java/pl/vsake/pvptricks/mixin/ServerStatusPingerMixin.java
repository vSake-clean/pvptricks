package pl.vsake.pvptricks.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import io.netty.bootstrap.Bootstrap;
import io.netty.channel.ChannelFuture;
import java.net.InetAddress;
import net.minecraft.client.multiplayer.ServerStatusPinger;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import pl.vsake.pvptricks.ProxyNet;

/**
 * Proxy: stary ping (serwery sprzed 1.7), który ma własne połączenie. ViaFabricPlus podmienia tę metodę na pustą;
 * stąd wyższy priorytet i require = 0, bo wtedy nie ma tu żadnego połączenia do przepuszczenia.
 */
@Mixin(value = ServerStatusPinger.class, priority = 1100)
public abstract class ServerStatusPingerMixin {
	@WrapOperation(method = "pingLegacyServer", require = 0, at = @At(value = "INVOKE",
			target = "Lio/netty/bootstrap/Bootstrap;connect(Ljava/net/InetAddress;I)Lio/netty/channel/ChannelFuture;", remap = false))
	private ChannelFuture pvptricks$proxy(Bootstrap bootstrap, InetAddress address, int port, Operation<ChannelFuture> original) {
		return ProxyNet.connect(bootstrap, address, port, original);
	}
}
