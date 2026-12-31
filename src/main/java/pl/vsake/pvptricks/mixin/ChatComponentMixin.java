package pl.vsake.pvptricks.mixin;

import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.client.multiplayer.chat.GuiMessage;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import pl.vsake.pvptricks.ChatLog;

@Mixin(ChatComponent.class)
public abstract class ChatComponentMixin {
	/** Tu gra sama dopisuje czat do swojego loga: raz na wiadomość, z gotowym tekstem. */
	@Inject(method = "logChatMessage", at = @At("HEAD"))
	private void pvptricks$chatLog(GuiMessage message, CallbackInfo ci) {
		ChatLog.onMessage(message.content());
	}
}
