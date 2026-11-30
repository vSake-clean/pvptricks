package pl.vsake.pvptricks;

import com.mojang.blaze3d.platform.InputConstants;

import java.util.ArrayList;
import java.util.List;
import java.util.TreeSet;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;

/**
 * Lista przyjaciół: pole na nick i kafelki. Najpierw przyjaciele (z gwiazdką), potem pozostali gracze
 * z listy pod Tab. Kliknięcie kafelka dodaje albo usuwa.
 */
public class FriendsScreen extends Screen {
	private static final int COLUMNS = 3;
	private static final int ROWS = 6;
	private static final int ROW = 21;

	/** @param online jest teraz na serwerze */
	private record Entry(String name, boolean friend, boolean online) {
	}

	private final Screen parent;
	private EditBox field;
	private String typed = "";
	private int page;
	private int pages = 1;
	private int top;

	public FriendsScreen(Screen parent) {
		super(Component.translatable("pvptricks.friends.title"));
		this.parent = parent;
	}

	/** Do testów i dla ekranu: przyjaciele alfabetycznie, potem reszta graczy z serwera. */
	private List<Entry> entries() {
		TreeSet<String> online = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
		if (minecraft != null && minecraft.getConnection() != null) {
			String self = minecraft.player == null ? "" : minecraft.player.getScoreboardName();
			for (PlayerInfo entry : minecraft.getConnection().getOnlinePlayers()) {
				String name = entry.getProfile().name();
				if (name != null && !name.isBlank() && !name.equalsIgnoreCase(self)) online.add(name);
			}
		}
		List<Entry> entries = new ArrayList<>();
		for (String friend : Friends.list()) entries.add(new Entry(friend, true, online.contains(friend)));
		for (String name : online) {
			if (!Friends.has(name)) entries.add(new Entry(name, false, true));
		}
		return entries;
	}

	@Override
	protected void init() {
		int w = Math.min(410, width - 20);
		int left = (width - w) / 2;
		top = Math.max(2, (height - 236) / 2);

		field = new EditBox(font, left, top + 13, w - 84, 20, Component.translatable("pvptricks.friends.field"));
		field.setMaxLength(32);
		field.setValue(typed);
		field.setResponder(text -> typed = text);
		field.setHint(Component.translatable("pvptricks.friends.field").withStyle(ChatFormatting.DARK_GRAY));
		addRenderableWidget(field);
		addRenderableWidget(Button.builder(Component.translatable("pvptricks.friends.add"), b -> addTyped())
				.bounds(left + w - 80, top + 13, 80, 20).build());

		List<Entry> entries = entries();
		int perPage = COLUMNS * ROWS;
		pages = Math.max(1, (entries.size() + perPage - 1) / perPage);
		page = Math.clamp(page, 0, pages - 1);
		int cell = (w - (COLUMNS - 1) * 4) / COLUMNS;
		int gridTop = top + 50;
		for (int i = page * perPage; i < Math.min(entries.size(), (page + 1) * perPage); i++) {
			Entry entry = entries.get(i);
			int slot = i - page * perPage;
			Component label = entry.friend()
					? Component.literal("★ " + entry.name()).withStyle(entry.online() ? ChatFormatting.AQUA : ChatFormatting.DARK_AQUA)
					: Component.literal(entry.name());
			Button button = addRenderableWidget(Button.builder(label, b -> {
				Friends.toggle(entry.name());
				rebuildWidgets();
			}).bounds(left + (slot % COLUMNS) * (cell + 4), gridTop + (slot / COLUMNS) * ROW, cell, 20).build());
			button.setTooltip(Tooltip.create(Component.translatable(entry.friend()
					? (entry.online() ? "pvptricks.friends.tip.remove" : "pvptricks.friends.tip.remove.offline")
					: "pvptricks.friends.tip.add")));
		}

		int bottom = gridTop + ROWS * ROW + 4;
		Button previous = addRenderableWidget(Button.builder(Component.literal("<"), b -> {
			page--;
			rebuildWidgets();
		}).bounds(left, bottom, 40, 20).build());
		previous.active = page > 0;
		Button next = addRenderableWidget(Button.builder(Component.literal(">"), b -> {
			page++;
			rebuildWidgets();
		}).bounds(left + w - 40, bottom, 40, 20).build());
		next.active = page < pages - 1;
		addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, b -> onClose())
				.bounds(width / 2 - 100, bottom, 200, 20).build());
		setInitialFocus(field);
	}

	private void addTyped() {
		if (Friends.add(typed)) typed = "";
		rebuildWidgets();
	}

	@Override
	public boolean keyPressed(KeyEvent input) {
		if (field != null && field.isFocused() && (input.key() == InputConstants.KEY_RETURN || input.key() == InputConstants.KEY_NUMPADENTER)) {
			addTyped();
			return true;
		}
		return super.keyPressed(input);
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor context, int mouseX, int mouseY, float delta) {
		super.extractRenderState(context, mouseX, mouseY, delta);
		context.centeredText(font, title, width / 2, top, 0xFFFFFFFF);
		context.centeredText(font, Component.translatable("pvptricks.friends.hint"), width / 2, top + 37, 0xFFAAAAAA);
		if (pages > 1) {
			int bottom = top + 50 + ROWS * ROW + 4;
			context.text(font, Component.literal((page + 1) + "/" + pages), (width - Math.min(410, width - 20)) / 2 + 46,
					bottom + 6, 0xFFAAAAAA);
		}
	}

	@Override
	public void onClose() {
		if (minecraft != null) minecraft.gui.setScreen(parent);
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}
}
