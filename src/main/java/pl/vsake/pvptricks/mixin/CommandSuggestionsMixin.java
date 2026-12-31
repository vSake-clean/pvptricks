package pl.vsake.pvptricks.mixin;

import com.mojang.brigadier.ParseResults;
import com.mojang.brigadier.context.StringRange;
import com.mojang.brigadier.suggestion.Suggestion;
import com.mojang.brigadier.suggestion.Suggestions;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.CommandSuggestions;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.multiplayer.ClientSuggestionProvider;
import net.minecraft.util.FormattedCharSequence;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import pl.vsake.pvptricks.CommandHints;
import pl.vsake.pvptricks.CommandPopup;
import pl.vsake.pvptricks.PvpTricksMod;

/** Podpowiedzi do komend moda w tej samej liście, którą gra pokazuje po "/". */
@Mixin(CommandSuggestions.class)
public abstract class CommandSuggestionsMixin implements CommandPopup {
	@Shadow @Final private Minecraft minecraft;
	@Shadow @Final private EditBox input;
	@Shadow @Final private boolean commandsOnly;
	@Shadow @Final private List<FormattedCharSequence> commandUsage;
	@Shadow private ParseResults<ClientSuggestionProvider> currentParse;
	@Shadow private CompletableFuture<Suggestions> pendingSuggestions;
	@Shadow private CommandSuggestions.SuggestionsList suggestions;
	@Shadow private boolean currentParseIsCommand;
	@Shadow private boolean currentParseIsMessage;
	@Shadow private boolean allowSuggestions;
	@Shadow private boolean keepSuggestions;

	/** Podpowiedzi, z których jest obecna lista; null: to nie komenda moda. */
	@Unique
	private CommandHints.Hints pvptricks$hints;
	/** Gracz wybierał z listy (strzałki, Tab), więc Enter bierze zaznaczoną pozycję. */
	@Unique
	private boolean pvptricks$chosen;

	@Shadow
	public abstract void showSuggestions(boolean immediateNarration);

	@Shadow
	public abstract void hide();

	@Unique
	private boolean pvptricks$isCommand(String text) {
		return !commandsOnly && text.startsWith(PvpTricksMod.config.commandPrefix);
	}

	@Inject(method = "updateCommandInfo", at = @At("HEAD"), cancellable = true)
	private void pvptricks$suggest(CallbackInfo ci) {
		String text = input.getValue();
		if (!pvptricks$isCommand(text)) {
			pvptricks$hints = null;
			return;
		}
		ci.cancel();
		currentParse = null;
		currentParseIsCommand = false;
		currentParseIsMessage = false;
		commandUsage.clear();
		// Tab właśnie wpisał podpowiedź: lista zostaje, żeby kolejny Tab wziął następną.
		if (keepSuggestions && pvptricks$hints != null) return;
		input.setSuggestion(null);
		suggestions = null;
		pvptricks$chosen = false;
		int cursor = Math.max(input.getCursorPosition(), PvpTricksMod.config.commandPrefix.length());
		CommandHints.Hints hints = CommandHints.of(text.substring(0, cursor));
		pvptricks$hints = hints;
		StringRange range = StringRange.between(Math.min(hints.start(), cursor), cursor);
		pendingSuggestions = CompletableFuture.completedFuture(new Suggestions(range,
				hints.options().stream().map(o -> new Suggestion(range, o.text(), o.tip())).toList()));
		if (allowSuggestions && minecraft.options.autoSuggestions().get()) showSuggestions(false);
	}

	@Inject(method = "keyPressed", at = @At("HEAD"))
	private void pvptricks$choose(KeyEvent event, CallbackInfoReturnable<Boolean> cir) {
		if (suggestions != null && (event.isUp() || event.isDown() || event.isCycleFocus())) pvptricks$chosen = true;
	}

	@Override
	public boolean pvptricks$enter() {
		String before = input.getValue();
		CommandHints.Hints hints = pvptricks$hints;
		if (suggestions == null || hints == null || !pvptricks$isCommand(before)) return false;
		if (!pvptricks$chosen && CommandHints.of(before).ready()) return false;
		suggestions.useSuggestion();
		int end = input.getCursorPosition();
		if (hints.more(input.getValue().substring(Math.min(hints.start(), end), end))) {
			// Spacja od razu otwiera podpowiedzi do następnej części.
			input.insertText(" ");
			return true;
		}
		hide();
		input.setSuggestion(null);
		return !input.getValue().equals(before);
	}
}
