package pl.vsake.pvptricks.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.realmsclient.client.Ping;
import java.net.Proxy;
import java.net.Socket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import pl.vsake.pvptricks.ProxyNet;

/** Proxy: pomiar pingu do regionów Realms. */
@Mixin(Ping.class)
public abstract class RealmsPingMixin {
	@WrapOperation(method = "ping(Ljava/lang/String;)I", at = @At(value = "NEW", target = "()Ljava/net/Socket;", remap = false))
	private static Socket pvptricks$proxy(Operation<Socket> original) {
		Proxy proxy = ProxyNet.http(null);
		return proxy == null ? original.call() : new Socket(proxy);
	}
}
