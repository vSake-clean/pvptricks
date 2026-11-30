package pl.vsake.pvptricks.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.LogoDrawer;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.SplashTextRenderer;
import net.minecraft.client.gui.screen.TitleScreen;
import net.minecraft.text.Text;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import pl.vsake.pvptricks.CosmicSky;
import pl.vsake.pvptricks.Theme;

/** Kosmiczne menu: logo Shake zamiast napisu Minecraft, bez żółtego tekstu obok (był ułożony pod stare logo). */
@Mixin(TitleScreen.class)
public abstract class TitleScreenMixin extends Screen {
	protected TitleScreenMixin(Text title) {
		super(title);
	}

	@WrapOperation(method = "render", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/client/gui/LogoDrawer;draw(Lnet/minecraft/client/gui/DrawContext;IF)V"))
	private void pvptricks$logo(LogoDrawer logo, DrawContext context, int screenWidth, float alpha, Operation<Void> original) {
		if (CosmicSky.menuActive()) Theme.titleLogo(context, textRenderer, screenWidth);
		else original.call(logo, context, screenWidth, alpha);
	}

	@WrapOperation(method = "render", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/client/gui/screen/SplashTextRenderer;render(Lnet/minecraft/client/gui/DrawContext;ILnet/minecraft/client/font/TextRenderer;F)V"))
	private void pvptricks$splash(SplashTextRenderer splash, DrawContext context, int screenWidth, TextRenderer font, float alpha,
			Operation<Void> original) {
		if (!CosmicSky.menuActive()) original.call(splash, context, screenWidth, font, alpha);
	}
}
