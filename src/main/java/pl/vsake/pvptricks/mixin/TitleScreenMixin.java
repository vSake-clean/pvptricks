package pl.vsake.pvptricks.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.LogoRenderer;
import net.minecraft.client.gui.components.SplashRenderer;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import pl.vsake.pvptricks.CosmicSky;
import pl.vsake.pvptricks.Theme;

/** Kosmiczne menu: logo Shake zamiast napisu Minecraft, bez żółtego tekstu obok (był ułożony pod stare logo). */
@Mixin(TitleScreen.class)
public abstract class TitleScreenMixin extends Screen {
	protected TitleScreenMixin(Component title) {
		super(title);
	}

	@WrapOperation(method = "extractRenderState", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/client/gui/components/LogoRenderer;extractRenderState(Lnet/minecraft/client/gui/GuiGraphicsExtractor;IF)V"))
	private void pvptricks$logo(LogoRenderer logo, GuiGraphicsExtractor context, int screenWidth, float alpha, Operation<Void> original) {
		if (CosmicSky.menuActive()) Theme.titleLogo(context, font, screenWidth);
		else original.call(logo, context, screenWidth, alpha);
	}

	@WrapOperation(method = "extractRenderState", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/client/gui/components/SplashRenderer;extractRenderState(Lnet/minecraft/client/gui/GuiGraphicsExtractor;ILnet/minecraft/client/gui/Font;F)V"))
	private void pvptricks$splash(SplashRenderer splash, GuiGraphicsExtractor context, int screenWidth, Font font, float alpha,
			Operation<Void> original) {
		if (!CosmicSky.menuActive()) original.call(splash, context, screenWidth, font, alpha);
	}
}
