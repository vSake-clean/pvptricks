package pl.vsake.pvptricks.mixin;

import java.net.Proxy;
import net.minecraft.client.renderer.texture.SkinTextureDownloader;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import pl.vsake.pvptricks.ProxyNet;

/** Proxy: obrazki skinów i peleryn. */
@Mixin(SkinTextureDownloader.class)
public abstract class SkinTextureDownloaderMixin {
	@ModifyArg(method = "downloadSkin", at = @At(value = "INVOKE",
			target = "Ljava/net/URL;openConnection(Ljava/net/Proxy;)Ljava/net/URLConnection;", remap = false))
	private Proxy pvptricks$proxy(Proxy proxy) {
		return ProxyNet.http(proxy);
	}
}
