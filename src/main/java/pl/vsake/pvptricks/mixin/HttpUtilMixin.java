package pl.vsake.pvptricks.mixin;

import java.net.Proxy;
import net.minecraft.util.HttpUtil;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import pl.vsake.pvptricks.ProxyNet;

/** Proxy: paczki zasobów, których adres podaje serwer. */
@Mixin(HttpUtil.class)
public abstract class HttpUtilMixin {
	@ModifyArg(method = "downloadFile", at = @At(value = "INVOKE",
			target = "Ljava/net/URL;openConnection(Ljava/net/Proxy;)Ljava/net/URLConnection;", remap = false))
	private static Proxy pvptricks$proxy(Proxy proxy) {
		return ProxyNet.http(proxy);
	}
}
