package pl.vsake.pvptricks.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.mojang.realmsclient.client.RealmsClientConfig;
import java.net.Proxy;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import pl.vsake.pvptricks.ProxyNet;

/** Proxy: zapytania do Realms (gra wysyła je już z ekranu głównego). */
@Mixin(RealmsClientConfig.class)
public abstract class RealmsClientConfigMixin {
	@ModifyReturnValue(method = "getProxy", at = @At("RETURN"))
	private static Proxy pvptricks$proxy(Proxy proxy) {
		return ProxyNet.http(proxy);
	}
}
