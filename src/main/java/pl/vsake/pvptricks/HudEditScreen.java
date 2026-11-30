package pl.vsake.pvptricks;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;

/**
 * Ekran "Przesuń HUD": lewy przycisk przeciąga panel, kółko myszy zmienia jego wielkość, prawy przycisk
 * na linii panelu bindów chowa/przywraca ten bind. Przyciski na środku włączają panele i resetują.
 */
public class HudEditScreen extends Screen {
	private static final HudPanels.Panel[] TOP_FIRST = {HudPanels.Panel.BINDS, HudPanels.Panel.STATUS};

	private final Screen parent;
	private final Config cfg = PvpTricksMod.config;
	private HudPanels.Panel dragging;
	private HudElement draggingElement;
	private double grabX;
	private double grabY;
	private Button showAll;

	public HudEditScreen(Screen parent) {
		super(Component.translatable("pvptricks.hudedit.title"));
		this.parent = parent;
	}

	@Override
	protected void init() {
		int w = 150;
		int x = width / 2 - w / 2;
		int y = height / 2 - 40;
		addRenderableWidget(CycleButton.onOffBuilder(cfg.hudShowStatus)
				.create(x, y, w, 20, Component.translatable("pvptricks.hud.panel.status"), (b, v) -> cfg.hudShowStatus = v));
		addRenderableWidget(CycleButton.onOffBuilder(cfg.hudShowBinds)
				.create(x, y + 22, w, 20, Component.translatable("pvptricks.hud.panel.binds"), (b, v) -> cfg.hudShowBinds = v));
		showAll = addRenderableWidget(Button.builder(Component.translatable("pvptricks.hudedit.showall"), b -> cfg.hudHiddenBinds.clear())
				.bounds(x, y + 44, w, 20).build());
		addRenderableWidget(Button.builder(Component.translatable("pvptricks.hudedit.reset"), b -> {
			Config defaults = new Config();
			cfg.hudStatusX = defaults.hudStatusX;
			cfg.hudStatusY = defaults.hudStatusY;
			cfg.hudBindsX = defaults.hudBindsX;
			cfg.hudBindsY = defaults.hudBindsY;
			cfg.hudStatusScale = defaults.hudStatusScale;
			cfg.hudBindsScale = defaults.hudBindsScale;
			for (HudElement e : HudElement.ALL) e.resetPos();
		}).bounds(x, y + 66, w, 20).build());
		addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, b -> onClose()).bounds(x, y + 88, w, 20).build());
	}

	/** Linie panelu; pusty panel dostaje przykładową linię, żeby było co złapać. */
	private List<HudPanels.Line> lines(HudPanels.Panel panel) {
		List<HudPanels.Line> lines = new ArrayList<>(panel == HudPanels.Panel.STATUS ? PvpTricksMod.statusLines() : HudPanels.bindLines(true));
		if (lines.isEmpty()) {
			String key = panel == HudPanels.Panel.STATUS ? "pvptricks.hudedit.sample.status" : "pvptricks.hudedit.sample.binds";
			lines.add(new HudPanels.Line(Component.translatable(key).withStyle(ChatFormatting.ITALIC), 0xFFAAAAAA));
		}
		return lines;
	}

	private HudPanels.Rect rect(HudPanels.Panel panel) {
		return HudPanels.rect(panel, lines(panel), font, width, height);
	}

	private HudPanels.Panel panelAt(double x, double y) {
		for (HudPanels.Panel panel : TOP_FIRST) {
			if (rect(panel).contains(x, y)) return panel;
		}
		return null;
	}

	private boolean shown(HudPanels.Panel panel) {
		return panel == HudPanels.Panel.STATUS ? cfg.hudShowStatus : cfg.hudShowBinds;
	}

	@Override
	public void extractBackground(GuiGraphicsExtractor context, int mouseX, int mouseY, float delta) {
		// Bez rozmycia: widać grę i to, gdzie panel naprawdę będzie.
		context.fill(0, 0, width, height, 0x30000000);
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor context, int mouseX, int mouseY, float delta) {
		showAll.active = !cfg.hudHiddenBinds.isEmpty();
		super.extractRenderState(context, mouseX, mouseY, delta);
		context.centeredText(font, title, width / 2, height / 2 - 74, 0xFFFFFFFF);
		context.centeredText(font, Component.translatable("pvptricks.hudedit.hint"), width / 2, height / 2 - 62, 0xFFAAAAAA);
		context.centeredText(font, Component.translatable("pvptricks.hudedit.hint2"), width / 2, height / 2 - 52, 0xFFAAAAAA);
		HudPanels.Panel hover = dragging != null ? dragging : panelAt(mouseX, mouseY);
		for (HudPanels.Panel panel : HudPanels.Panel.values()) {
			List<HudPanels.Line> lines = lines(panel);
			HudPanels.Rect r = HudPanels.rect(panel, lines, font, width, height);
			boolean hot = hover == panel;
			context.fill(r.x() - 2, r.y() - 2, r.x() + r.w() + 2, r.y() + r.h() + 2, shown(panel) ? 0x50000000 : 0x28000000);
			context.outline(r.x() - 2, r.y() - 2, r.w() + 4, r.h() + 4, hot ? 0xFFFFFF55 : 0x90FFFFFF);
			Component label = Component.translatable(panel == HudPanels.Panel.STATUS ? "pvptricks.hud.panel.status" : "pvptricks.hud.panel.binds")
					.append(" " + Math.round(HudPanels.scale(panel) * 100) + "%");
			if (!shown(panel)) label = Component.translatable("pvptricks.hudedit.hidden", label);
			int labelY = r.y() > 14 ? r.y() - 12 : r.y() + r.h() + 4;
			context.text(font, label, r.x(), labelY, hot ? 0xFFFFFF55 : 0xFFCCCCCC);
			if (!shown(panel)) {
				// Wyłączony panel: tylko szare linie, żeby było widać, gdzie by był.
				for (int i = 0; i < lines.size(); i++) {
					Component t = Component.literal(lines.get(i).text().getString()).withStyle(ChatFormatting.DARK_GRAY);
					lines.set(i, new HudPanels.Line(t, 0xFF555555, lines.get(i).id()));
				}
			} else if (panel == HudPanels.Panel.BINDS && dragging == null) {
				// Podświetlenie linii, którą prawy przycisk schowa/przywróci.
				int line = HudPanels.lineAt(panel, lines, r, mouseX, mouseY);
				if (line >= 0 && lines.get(line).id() != null) {
					int lineH = Math.round(10 * HudPanels.scale(panel));
					int top = r.y() + line * lineH;
					context.fill(r.x() - 1, top - 1, r.x() + r.w() + 1, top + lineH - 1, 0x40FFFFFF);
				}
			}
			HudPanels.draw(context, font, panel, lines, r);
		}
		renderElements(context, mouseX, mouseY);
	}

	private HudPanels.Rect elementRect(HudElement e) {
		return e.rect(minecraft, width, height, true);
	}

	private HudElement elementAt(double x, double y) {
		if (minecraft == null) return null;
		for (int i = HudElement.ALL.size() - 1; i >= 0; i--) {
			HudElement e = HudElement.ALL.get(i);
			if (elementRect(e).contains(x, y)) return e;
		}
		return null;
	}

	/**
	 * Elementy HUD: włączone z treścią rysuje już HUD gry, tu tylko ramka i podpis. Wyłączone albo puste
	 * (np. brak efektów) dostają podgląd, wyłączone przyciemniony.
	 */
	private void renderElements(GuiGraphicsExtractor context, int mouseX, int mouseY) {
		if (minecraft == null) return;
		HudElement hover = draggingElement != null ? draggingElement : dragging == null ? elementAt(mouseX, mouseY) : null;
		boolean debug = minecraft.getDebugOverlay().showDebugScreen();
		for (HudElement e : HudElement.ALL) {
			HudPanels.Rect r = elementRect(e);
			boolean hot = hover == e;
			if (!e.enabled() || !e.hasContent(minecraft) || debug) {
				e.render(context, minecraft, r, true);
				if (!e.enabled()) context.fill(r.x(), r.y(), r.x() + r.w(), r.y() + r.h(), 0xA0202020);
			}
			context.outline(r.x() - 2, r.y() - 2, r.w() + 4, r.h() + 4, hot ? 0xFFFFFF55 : 0x90FFFFFF);
			Component label = Component.translatable(e.nameKey).append(" " + Math.round(e.pos().scale * 100) + "%");
			if (!e.enabled()) label = Component.translatable("pvptricks.hudedit.hidden", label);
			int labelY = r.y() > 14 ? r.y() - 12 : r.y() + r.h() + 4;
			context.text(font, label, r.x(), labelY, hot ? 0xFFFFFF55 : 0xFFCCCCCC);
		}
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent click, boolean doubled) {
		if (super.mouseClicked(click, doubled)) return true;
		HudElement element = elementAt(click.x(), click.y());
		if (element != null && click.button() == InputConstants.MOUSE_BUTTON_RIGHT) {
			element.setEnabled(!element.enabled());
			return true;
		}
		if (element != null && click.button() == InputConstants.MOUSE_BUTTON_LEFT) {
			HudPanels.Rect r = elementRect(element);
			draggingElement = element;
			grabX = click.x() - r.x();
			grabY = click.y() - r.y();
			return true;
		}
		HudPanels.Panel panel = panelAt(click.x(), click.y());
		if (panel == null) return false;
		if (click.button() == InputConstants.MOUSE_BUTTON_RIGHT && panel == HudPanels.Panel.BINDS) {
			List<HudPanels.Line> lines = lines(panel);
			int line = HudPanels.lineAt(panel, lines, rect(panel), click.x(), click.y());
			if (line >= 0 && lines.get(line).id() != null) {
				HudPanels.toggleHidden(lines.get(line).id());
				return true;
			}
			return false;
		}
		if (click.button() != InputConstants.MOUSE_BUTTON_LEFT) return false;
		HudPanels.Rect r = rect(panel);
		dragging = panel;
		grabX = click.x() - r.x();
		grabY = click.y() - r.y();
		return true;
	}

	@Override
	public boolean mouseDragged(MouseButtonEvent click, double offsetX, double offsetY) {
		if (draggingElement != null) {
			draggingElement.moveTo((int) Math.round(click.x() - grabX), (int) Math.round(click.y() - grabY), elementRect(draggingElement), width, height);
			return true;
		}
		if (dragging != null) {
			HudPanels.Rect r = rect(dragging);
			HudPanels.moveTo(dragging, (int) Math.round(click.x() - grabX), (int) Math.round(click.y() - grabY), r.w(), r.h(), width, height);
			return true;
		}
		return super.mouseDragged(click, offsetX, offsetY);
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent click) {
		if ((dragging != null || draggingElement != null) && click.button() == InputConstants.MOUSE_BUTTON_LEFT) {
			dragging = null;
			draggingElement = null;
			return true;
		}
		return super.mouseReleased(click);
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
		HudElement element = draggingElement != null ? draggingElement : dragging == null ? elementAt(mouseX, mouseY) : null;
		if (verticalAmount != 0 && element != null) {
			element.setScale(element.pos().scale + (verticalAmount > 0 ? 0.1f : -0.1f));
			return true;
		}
		HudPanels.Panel panel = dragging != null ? dragging : panelAt(mouseX, mouseY);
		if (panel != null && verticalAmount != 0) {
			// Zmiana wielkości względem kotwicy: panel przy krawędzi przy niej zostaje.
			HudPanels.setScale(panel, HudPanels.scale(panel) + (verticalAmount > 0 ? 0.1f : -0.1f));
			return true;
		}
		return super.mouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount);
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	@Override
	public void onClose() {
		cfg.save();
		if (minecraft != null) minecraft.gui.setScreen(parent);
	}
}
