package pl.vsake.pvptricks;

import com.mojang.blaze3d.Blaze3D;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

/** Ustawienia zapisu czatu: folder na pliki, włącznik i otwarcie folderu. */
public class ChatLogScreen extends Screen {
	private static final int LABEL = 0xFFAAAAAA;

	private final Screen parent;
	private final Config cfg = PvpTricksMod.config;
	private String typed = PvpTricksMod.config.chatLogFolder;
	/** Pełna ścieżka folderu; null, gdy z wpisanego tekstu nie da się jej zrobić. */
	private Path folder;
	private Component status = Component.empty();
	private Button openFolder;
	private int left;
	private int top;
	private int w;

	public ChatLogScreen(Screen parent) {
		super(Component.translatable("pvptricks.name.chatlog"));
		this.parent = parent;
	}

	@Override
	protected void init() {
		w = Math.min(310, width - 20);
		left = (width - w) / 2;
		top = Math.max(2, (height - 160) / 2);
		int half = (w - 6) / 2;

		EditBox box = new EditBox(font, left, top + 28, w, 20, Component.translatable("pvptricks.chatlog.folder.label"));
		box.setMaxLength(1000);
		box.setValue(typed);
		box.setHint(Component.literal("chat").withStyle(ChatFormatting.DARK_GRAY));
		box.setResponder(text -> {
			typed = text;
			check();
		});
		addRenderableWidget(box);

		addRenderableWidget(Button.builder(stateLabel(), b -> {
			cfg.chatLog = !cfg.chatLog;
			commit();
			b.setMessage(stateLabel());
		}).bounds(left, top + 90, half, 20).build());
		openFolder = addRenderableWidget(Button.builder(Component.translatable("pvptricks.chatlog.open"), b -> openFolder())
				.bounds(left + half + 6, top + 90, half, 20).build());
		addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, b -> onClose()).bounds(left, top + 134, w, 20).build());
		check();
	}

	private Component stateLabel() {
		boolean on = cfg.chatLog;
		return Component.translatable("pvptricks.chatlog.state", Component.translatable(on ? "pvptricks.proxy.on" : "pvptricks.proxy.off")
				.withStyle(on ? ChatFormatting.GREEN : ChatFormatting.GRAY));
	}

	private void check() {
		folder = ChatLog.resolve(typed, minecraft.gameDirectory.toPath());
		if (folder == null) status = Component.translatable("pvptricks.chatlog.bad").withStyle(ChatFormatting.RED);
		else if (!ChatLog.writable(folder)) status = Component.translatable("pvptricks.chatlog.readonly", folder.toString()).withStyle(ChatFormatting.RED);
		else status = Component.translatable("pvptricks.chatlog.target", folder.toString()).withStyle(ChatFormatting.GREEN);
		openFolder.active = folder != null;
	}

	/** Złej ścieżki nie zapisuje: zostaje poprzednia. */
	private void commit() {
		if (folder != null) cfg.chatLogFolder = typed.trim();
		cfg.save();
	}

	private void openFolder() {
		commit();
		try {
			Files.createDirectories(folder);
			Blaze3D.openPath(folder);
		} catch (IOException e) {
			status = Component.translatable("pvptricks.chatlog.readonly", folder.toString()).withStyle(ChatFormatting.RED);
		}
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor context, int mouseX, int mouseY, float delta) {
		super.extractRenderState(context, mouseX, mouseY, delta);
		context.centeredText(font, title, width / 2, top, 0xFFFFFFFF);
		context.text(font, Component.translatable("pvptricks.chatlog.folder.label"), left, top + 17, LABEL);
		int y = top + 54;
		for (FormattedCharSequence line : font.split(status, w)) {
			// Bardzo długa ścieżka nie może wejść na przyciski.
			if (y > top + 80) break;
			context.centeredText(font, line, width / 2, y, 0xFFFFFFFF);
			y += 10;
		}
		context.centeredText(font, Component.translatable("pvptricks.chatlog.hint"), width / 2, top + 117, LABEL);
	}

	@Override
	public void onClose() {
		commit();
		minecraft.gui.setScreen(parent);
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}
}
