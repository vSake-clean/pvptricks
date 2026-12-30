package pl.vsake.pvptricks;

import java.util.List;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.util.FormattedCharSequence;

/** Ustawienia proxy: adres, login, hasło, włącznik i próba połączenia. */
public class ProxyScreen extends Screen {
	private static final int LABEL = 0xFFAAAAAA;

	private static Button serverListButton;

	private final Screen parent;
	private String address = ProxySettings.endpoint().address();
	private String user = ProxySettings.endpoint().user();
	private String password = ProxySettings.endpoint().password();
	private Component status = Component.empty();
	private boolean testing;
	private int left;
	private int top;
	private int w;

	public ProxyScreen(Screen parent) {
		super(Component.translatable("pvptricks.proxy.title"));
		this.parent = parent;
	}

	/** Przycisk na liście serwerów, żeby stan proxy było widać przed wejściem. */
	static void register() {
		ScreenEvents.AFTER_INIT.register((client, screen, width, height) -> {
			if (!(screen instanceof JoinMultiplayerScreen)) return;
			Button button = Button.builder(stateLabel(), b -> client.gui.setScreen(new ProxyScreen(screen)))
					.bounds(5, 6, 100, 20).tooltip(Tooltip.create(Component.translatable("pvptricks.tip.proxy"))).build();
			List<AbstractWidget> widgets = Screens.getWidgets(screen);
			// Powrót na listę i zmiana rozmiaru okna zostawiają stare przyciski, więc poprzedni trzeba zdjąć.
			widgets.remove(serverListButton);
			serverListButton = button;
			// Inne mody też stawiają tu przyciski (ViaFabricPlus po prawej), więc gdy lewy róg zajęty, idziemy w prawy.
			if (widgets.stream().anyMatch(other -> other.getRectangle().overlaps(button.getRectangle()))) button.setX(width - 105);
			widgets.add(button);
		});
	}

	private static Component stateLabel() {
		boolean on = ProxySettings.enabled();
		MutableComponent state = Component.translatable(on ? "pvptricks.proxy.on" : "pvptricks.proxy.off");
		return Component.translatable("pvptricks.proxy.state", state.withStyle(on ? ChatFormatting.GREEN : ChatFormatting.GRAY));
	}

	@Override
	protected void init() {
		w = Math.min(310, width - 20);
		left = (width - w) / 2;
		top = Math.max(2, (height - 190) / 2);
		int half = (w - 6) / 2;

		EditBox addressBox = box(left, top + 28, w, "pvptricks.proxy.address", address);
		addressBox.setHint(Component.literal("host:port").withStyle(ChatFormatting.DARK_GRAY));
		addressBox.setResponder(text -> address = text);
		EditBox userBox = box(left, top + 64, half, "pvptricks.proxy.user", user);
		userBox.setResponder(text -> user = text);
		EditBox passwordBox = box(left + half + 6, top + 64, half, "pvptricks.proxy.password", password);
		passwordBox.addFormatter((text, offset) -> FormattedCharSequence.forward("*".repeat(text.length()), Style.EMPTY));
		passwordBox.setResponder(text -> password = text);

		addRenderableWidget(Button.builder(stateLabel(), b -> toggle()).bounds(left, top + 94, half, 20).build());
		Button test = addRenderableWidget(Button.builder(Component.translatable("pvptricks.proxy.test"), b -> test())
				.bounds(left + half + 6, top + 94, half, 20).tooltip(Tooltip.create(Component.translatable("pvptricks.tip.proxy.test"))).build());
		test.active = !testing;
		addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, b -> onClose()).bounds(left, top + 170, w, 20).build());
	}

	private EditBox box(int x, int y, int width, String labelKey, String value) {
		EditBox box = new EditBox(font, x, y, width, 20, Component.translatable(labelKey));
		box.setMaxLength(600);
		box.setValue(value);
		return addRenderableWidget(box);
	}

	/** Zapisuje pola. Login i hasło wklejone razem z adresem trafiają na swoje miejsca. */
	private boolean commit() {
		ProxySettings.Endpoint proxy = ProxySettings.parse(address, user, password);
		ProxySettings.setEndpoint(proxy);
		if (!proxy.valid()) return false;
		address = proxy.address();
		user = proxy.user();
		password = proxy.password();
		return true;
	}

	private void toggle() {
		boolean valid = commit();
		if (ProxySettings.enabled()) {
			ProxySettings.setEnabled(false);
			status = Component.empty();
		} else if (valid) {
			ProxySettings.setEnabled(true);
			status = Component.translatable("pvptricks.proxy.rejoin").withStyle(ChatFormatting.YELLOW);
		} else {
			status = Component.translatable("pvptricks.proxy.error.address").withStyle(ChatFormatting.RED);
		}
		rebuildWidgets();
	}

	private void test() {
		if (!commit()) {
			status = Component.translatable("pvptricks.proxy.error.address").withStyle(ChatFormatting.RED);
			rebuildWidgets();
			return;
		}
		testing = true;
		status = Component.translatable("pvptricks.proxy.testing");
		rebuildWidgets();
		ProxyNet.test(ProxySettings.endpoint(), result -> {
			testing = false;
			status = result;
			if (minecraft.gui.screen() == this) rebuildWidgets();
		});
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor context, int mouseX, int mouseY, float delta) {
		super.extractRenderState(context, mouseX, mouseY, delta);
		int half = (w - 6) / 2;
		context.centeredText(font, title, width / 2, top, 0xFFFFFFFF);
		context.text(font, Component.translatable("pvptricks.proxy.address"), left, top + 17, LABEL);
		context.text(font, Component.translatable("pvptricks.proxy.user"), left, top + 53, LABEL);
		context.text(font, Component.translatable("pvptricks.proxy.password"), left + half + 6, top + 53, LABEL);
		int y = top + 119;
		for (FormattedCharSequence line : font.split(status, w)) {
			context.centeredText(font, line, width / 2, y, 0xFFFFFFFF);
			y += 10;
		}
		y = top + 142;
		List<FormattedCharSequence> hint = font.split(Component.translatable("pvptricks.proxy.hint"), w);
		for (FormattedCharSequence line : hint) {
			context.centeredText(font, line, width / 2, y, LABEL);
			y += 10;
		}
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
