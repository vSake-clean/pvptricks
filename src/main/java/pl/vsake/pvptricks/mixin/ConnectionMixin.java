package pl.vsake.pvptricks.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import io.netty.bootstrap.Bootstrap;
import io.netty.channel.ChannelFuture;
import java.net.InetAddress;
import net.minecraft.network.Connection;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import pl.vsake.pvptricks.ProxyNet;

/** Proxy: wejście na serwer i zwykły ping listy serwerów. */
@Mixin(Connection.class)
public abstract class ConnectionMixin {
	@WrapOperation(method = "connect", at = @At(value = "INVOKE",
			target = "Lio/netty/bootstrap/Bootstrap;connect(Ljava/net/InetAddress;I)Lio/netty/channel/ChannelFuture;", remap = false))
	private static ChannelFuture pvptricks$proxy(Bootstrap bootstrap, InetAddress address, int port, Operation<ChannelFuture> original) {
		return ProxyNet.connect(bootstrap, address, port, original);
	}
}
