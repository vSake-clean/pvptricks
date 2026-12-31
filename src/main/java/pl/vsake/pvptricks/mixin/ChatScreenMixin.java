package pl.vsake.pvptricks.mixin;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.client.gui.components.CommandSuggestions;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Style;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import pl.vsake.pvptricks.CommandPopup;
import pl.vsake.pvptricks.Commands;

@Mixin(ChatScreen.class)
public abstract class ChatScreenMixin {
	@Shadow protected EditBox input;
	@Shadow private CommandSuggestions commandSuggestions;
	@Shadow private int historyPos;

	/** Enter wybiera podpowiedź do komendy moda. */
	@Inject(method = "keyPressed", at = @At("HEAD"), cancellable = true)
	private void pvptricks$enter(KeyEvent event, CallbackInfoReturnable<Boolean> cir) {
		if (event.isConfirmation() && ((CommandPopup) commandSuggestions).pvptricks$enter()) cir.setReturnValue(true);
	}

	/** Odpowiedź z przyciskiem, np. [wyślij]: czat zostaje otwarty, żeby dało się od razu kliknąć. */
	@WrapWithCondition(method = "keyPressed", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/client/gui/Gui;setScreen(Lnet/minecraft/client/gui/screens/Screen;)V"))
	private boolean pvptricks$close(Gui gui, Screen screen) {
		if (!Commands.takeKeepOpen()) return true;
		ChatComponent chat = Minecraft.getInstance().gui.hud.getChat();
		input.setValue("");
		historyPos = chat.getRecentChat().size();
		chat.resetChatScroll();
		return false;
	}

	/** Przyciski moda działają u gracza; zwykłe własne zdarzenie gra wysłałaby do serwera. */
	@Inject(method = "handleComponentClicked", at = @At("HEAD"), cancellable = true)
	private void pvptricks$click(Style clicked, boolean allowInsertions, CallbackInfoReturnable<Boolean> cir) {
		if (!allowInsertions && Commands.clicked(clicked.getClickEvent())) cir.setReturnValue(true);
	}
}
