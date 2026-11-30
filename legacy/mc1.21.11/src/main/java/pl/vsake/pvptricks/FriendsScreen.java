package pl.vsake.pvptricks;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.tooltip.Tooltip;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.client.input.KeyInput;
import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.screen.ScreenTexts;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;
import java.util.TreeSet;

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
	private TextFieldWidget field;
	private String typed = "";
	private int page;
	private int pages = 1;
	private int top;

	public FriendsScreen(Screen parent) {
		super(Text.translatable("pvptricks.friends.title"));
		this.parent = parent;
	}

	/** Do testów i dla ekranu: przyjaciele alfabetycznie, potem reszta graczy z serwera. */
	private List<Entry> entries() {
		TreeSet<String> online = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
		if (client != null && client.getNetworkHandler() != null) {
			String self = client.player == null ? "" : client.player.getNameForScoreboard();
			for (PlayerListEntry entry : client.getNetworkHandler().getPlayerList()) {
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

		field = new TextFieldWidget(textRenderer, left, top + 13, w - 84, 20, Text.translatable("pvptricks.friends.field"));
		field.setMaxLength(32);
		field.setText(typed);
		field.setChangedListener(text -> typed = text);
		field.setPlaceholder(Text.translatable("pvptricks.friends.field").formatted(Formatting.DARK_GRAY));
		addDrawableChild(field);
		addDrawableChild(ButtonWidget.builder(Text.translatable("pvptricks.friends.add"), b -> addTyped())
				.dimensions(left + w - 80, top + 13, 80, 20).build());

		List<Entry> entries = entries();
		int perPage = COLUMNS * ROWS;
		pages = Math.max(1, (entries.size() + perPage - 1) / perPage);
		page = Math.clamp(page, 0, pages - 1);
		int cell = (w - (COLUMNS - 1) * 4) / COLUMNS;
		int gridTop = top + 50;
		for (int i = page * perPage; i < Math.min(entries.size(), (page + 1) * perPage); i++) {
			Entry entry = entries.get(i);
			int slot = i - page * perPage;
			Text label = entry.friend()
					? Text.literal("★ " + entry.name()).formatted(entry.online() ? Formatting.AQUA : Formatting.DARK_AQUA)
					: Text.literal(entry.name());
			ButtonWidget button = addDrawableChild(ButtonWidget.builder(label, b -> {
				Friends.toggle(entry.name());
				clearAndInit();
			}).dimensions(left + (slot % COLUMNS) * (cell + 4), gridTop + (slot / COLUMNS) * ROW, cell, 20).build());
			button.setTooltip(Tooltip.of(Text.translatable(entry.friend()
					? (entry.online() ? "pvptricks.friends.tip.remove" : "pvptricks.friends.tip.remove.offline")
					: "pvptricks.friends.tip.add")));
		}

		int bottom = gridTop + ROWS * ROW + 4;
		ButtonWidget previous = addDrawableChild(ButtonWidget.builder(Text.literal("<"), b -> {
			page--;
			clearAndInit();
		}).dimensions(left, bottom, 40, 20).build());
		previous.active = page > 0;
		ButtonWidget next = addDrawableChild(ButtonWidget.builder(Text.literal(">"), b -> {
			page++;
			clearAndInit();
		}).dimensions(left + w - 40, bottom, 40, 20).build());
		next.active = page < pages - 1;
		addDrawableChild(ButtonWidget.builder(ScreenTexts.DONE, b -> close())
				.dimensions(width / 2 - 100, bottom, 200, 20).build());
		setInitialFocus(field);
	}

	private void addTyped() {
		if (Friends.add(typed)) typed = "";
		clearAndInit();
	}

	@Override
	public boolean keyPressed(KeyInput input) {
		if (field != null && field.isFocused() && (input.key() == GLFW.GLFW_KEY_ENTER || input.key() == GLFW.GLFW_KEY_KP_ENTER)) {
			addTyped();
			return true;
		}
		return super.keyPressed(input);
	}

	@Override
	public void render(DrawContext context, int mouseX, int mouseY, float delta) {
		super.render(context, mouseX, mouseY, delta);
		context.drawCenteredTextWithShadow(textRenderer, title, width / 2, top, 0xFFFFFFFF);
		context.drawCenteredTextWithShadow(textRenderer, Text.translatable("pvptricks.friends.hint"), width / 2, top + 37, 0xFFAAAAAA);
		if (pages > 1) {
			int bottom = top + 50 + ROWS * ROW + 4;
			context.drawTextWithShadow(textRenderer, Text.literal((page + 1) + "/" + pages), (width - Math.min(410, width - 20)) / 2 + 46,
					bottom + 6, 0xFFAAAAAA);
		}
	}

	@Override
	public void close() {
		if (client != null) client.setScreen(parent);
	}

	@Override
	public boolean shouldPause() {
		return false;
	}
}
