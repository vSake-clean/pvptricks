package pl.vsake.pvptricks.mixin;

import com.mojang.authlib.minecraft.client.MinecraftClient;
import java.net.Proxy;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import pl.vsake.pvptricks.ProxyNet;

/** Proxy: logowanie, profile i reszta usług Mojang (authlib ma na to jedno wspólne miejsce). */
@Mixin(value = MinecraftClient.class, remap = false)
public abstract class AuthlibClientMixin {
	@ModifyArg(method = "createUrlConnection", at = @At(value = "INVOKE",
			target = "Ljava/net/URL;openConnection(Ljava/net/Proxy;)Ljava/net/URLConnection;"))
	private Proxy pvptricks$proxy(Proxy proxy) {
		return ProxyNet.http(proxy);
	}
}
