package pl.vsake.pvptricks.mixin;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import pl.vsake.pvptricks.CosmicSky;
import pl.vsake.pvptricks.PvpTricksMod;

/** Kosmiczne menu: zamiast panoramy (menu główne i inne ekrany bez świata) nocne niebo z górami i zorzą. */
@Mixin(Screen.class)
public abstract class ScreenMixin {
	@Inject(method = "renderPanoramaBackground", at = @At("HEAD"), cancellable = true)
	private void pvptricks$cosmicMenu(DrawContext context, float deltaTicks, CallbackInfo ci) {
		Screen screen = (Screen) (Object) this;
		if (PvpTricksMod.config.menuCosmic && CosmicSky.drawBackdrop(context, screen.width, screen.height, true)) ci.cancel();
	}
}
