package pl.vsake.pvptricks;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.IntConsumer;
import java.util.function.IntSupplier;
import java.util.stream.IntStream;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;

public class SettingsScreen extends Screen {
	/** Strony: techniki na jedno kliknięcie, automaty w tle, ruch i widok, parkour, mace, cel/HUD, gracze, podgląd. */
	public static final int PAGES = 8;
	/** Kolejność zakładek (numer strony = klucz tłumaczenia pvptricks.page.N). */
	private static final int[] TAB_ORDER = {0, 1, 2, 6, 3, 4, 7, 5};
	private static final List<Integer> SLOTS = IntStream.range(0, 9).boxed().toList();
	/** Każda strona mieści się w 240 px wysokości - tyle ma GUI w domyślnym oknie gry. */
	private static final int ROW = 21;
	private static final int HEADER = 11;
	private static final int GAP = 3;
	private static final int CONTENT_TOP = 35;
	private static final int CONTENT_HEIGHT = 172;

	/** Ostatnio oglądana strona - GUI otwiera się tam, gdzie je zamknięto. */
	private static int page;

	private record Header(int centerX, int y, Component text, int color) {
	}

	private final Screen parent;
	private final Config cfg = PvpTricksMod.config;
	private final List<Header> headers = new ArrayList<>();
	private int top;
	private int slotIconX;
	private int slot1Y = -1;
	private int slot2Y = -1;

	public SettingsScreen(Screen parent) {
		super(Component.translatable("pvptricks.title"));
		this.parent = parent;
	}

	public void showPage(int index) {
		page = Math.clamp(index, 0, PAGES - 1);
		rebuildWidgets();
	}

	@Override
	protected void init() {
		headers.clear();
		slot1Y = slot2Y = -1;
		int w = Math.min(200, (width - 30) / 2);
		int left = width / 2 - 5 - w;
		int right = width / 2 + 5;
		top = Math.max(2, (height - (CONTENT_TOP + CONTENT_HEIGHT + 24)) / 2);

		int total = 2 * w + 10;
		for (int i = 0; i < PAGES; i++) {
			int index = TAB_ORDER[i];
			int from = left + total * i / PAGES;
			int to = left + total * (i + 1) / PAGES;
			Button tab = addRenderableWidget(Button.builder(Component.translatable("pvptricks.page." + index), b -> showPage(index))
					.bounds(from, top + 11, to - from - (i < PAGES - 1 ? 2 : 0), 20).build());
			tab.active = page != index;
		}

		int y = top + CONTENT_TOP;
		switch (page) {
			case 0 -> singleHitPage(left, right, w, y);
			case 1 -> automationPage(left, right, w, y);
			case 2 -> movementPage(left, right, w, y);
			case 3 -> macePage(left, right, w, y);
			case 4 -> aimPage(left, right, w, y);
			case 6 -> parkourPage(left, right, w, y);
			case 7 -> playersPage(left, right, w, y);
			default -> previewPage(left, right, w, y);
		}

		addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, b -> onClose())
				.bounds(width / 2 - 100, y + CONTENT_HEIGHT + 2, 200, 20).build());
	}

	private void singleHitPage(int left, int right, int w, int top) {
		// ---------- lewa kolumna ----------
		int y = top;
		header(left, w, y, "pvptricks.name.kb", 0xFFFF5555);
		y += HEADER;
		onOff(left, y, w, "pvptricks.opt.always", "pvptricks.tip.kb.always", cfg.kbAlways, v -> cfg.kbAlways = v);
		y += ROW;
		AngleSlider kbAngle = new AngleSlider(left, y + ROW, w, "pvptricks.kb.angle", () -> cfg.customAngle, v -> cfg.customAngle = v);
		kbAngle.active = cfg.direction == Config.Direction.CUSTOM;
		tip(addRenderableWidget(CycleButton.<Config.Direction>builder(Config.Direction::label, cfg.direction)
				.withValues(Config.Direction.values())
				.create(left, y, w, 20, Component.translatable("pvptricks.kb.direction"), (button, value) -> {
					cfg.direction = value;
					kbAngle.active = value == Config.Direction.CUSTOM;
				})), "pvptricks.tip.kb.direction");
		y += ROW;
		addRenderableWidget(kbAngle);
		y += ROW;
		onOff(left, y, w, "pvptricks.kb.sprint", "pvptricks.tip.kb.sprint", cfg.kbForceSprint, v -> cfg.kbForceSprint = v);

		y += ROW + GAP;
		header(left, w, y, "pvptricks.name.lunge", 0xFFFFAA00);
		y += HEADER;
		onOff(left, y, w, "pvptricks.opt.always", "pvptricks.tip.lunge", cfg.lungeAlways, v -> cfg.lungeAlways = v);

		// ---------- prawa kolumna ----------
		y = top;
		header(right, w, y, "pvptricks.name.swap", 0xFF55FFFF);
		y += HEADER;
		onOff(right, y, w, "pvptricks.opt.always", "pvptricks.tip.swap.always", cfg.swapAlways, v -> cfg.swapAlways = v);
		y += ROW;
		slotIconX = right + w - 18;
		slot1Y = y;
		slotButton(right, y, w - 22, "pvptricks.swap.slot1", "pvptricks.tip.swap.slot1", cfg.slot1, v -> cfg.slot1 = v);
		y += ROW;
		slot2Y = y;
		slotButton(right, y, w - 22, "pvptricks.swap.slot2", "pvptricks.tip.swap.slot2", cfg.slot2, v -> cfg.slot2 = v);
		y += ROW;
		onOff(right, y, w, "pvptricks.swap.return", "pvptricks.tip.swap.return", cfg.returnToSlot1, v -> cfg.returnToSlot1 = v);

		y += ROW + GAP;
		header(right, w, y, "pvptricks.name.ldir", 0xFFFFD700);
		y += HEADER;
		onOff(right, y, w, "pvptricks.opt.always", "pvptricks.tip.ldir.always", cfg.ldirAlways, v -> cfg.ldirAlways = v);
		y += ROW;
		AngleSlider lungeAngle = new AngleSlider(right, y + ROW, w, "pvptricks.kb.angle", () -> cfg.lungeAngle, v -> cfg.lungeAngle = v);
		lungeAngle.active = cfg.lungeDirection == Config.LungeDir.CUSTOM;
		tip(addRenderableWidget(CycleButton.<Config.LungeDir>builder(Config.LungeDir::label, cfg.lungeDirection)
				.withValues(Config.LungeDir.values())
				.create(right, y, w, 20, Component.translatable("pvptricks.kb.direction"), (button, value) -> {
					cfg.lungeDirection = value;
					lungeAngle.active = value == Config.LungeDir.CUSTOM;
				})), "pvptricks.tip.ldir.direction");
		addRenderableWidget(lungeAngle);
	}

	private void automationPage(int left, int right, int w, int top) {
		// ---------- lewa kolumna ----------
		int y = top;
		header(left, w, y, "pvptricks.name.tick", 0xFFFF55FF);
		y += HEADER;
		onOff(left, y, w, "pvptricks.opt.enabled", "pvptricks.tip.tick", cfg.tickSync, v -> cfg.tickSync = v);
		y += ROW;
		tip(addRenderableWidget(CycleButton.<Config.TickMode>builder(Config.TickMode::label, cfg.tickMode)
				.withValues(Config.TickMode.values())
				.create(left, y, w, 20, Component.translatable("pvptricks.tick.mode"), (button, value) -> cfg.tickMode = value)),
				"pvptricks.tip.tick.mode");

		y += ROW + GAP;
		header(left, w, y, "pvptricks.name.crit", 0xFFFFFF55);
		y += HEADER;
		onOff(left, y, w, "pvptricks.opt.enabled", "pvptricks.tip.crit", cfg.critTiming, v -> cfg.critTiming = v);
		y += ROW;
		onOff(left, y, w, "pvptricks.crit.sprint", "pvptricks.tip.crit.sprint", cfg.critDropSprint, v -> cfg.critDropSprint = v);

		y += ROW + GAP;
		header(left, w, y, "pvptricks.name.cart", 0xFF55FF55);
		y += HEADER;
		onOff(left, y, w, "pvptricks.opt.enabled", "pvptricks.tip.cart", cfg.cartBow, v -> cfg.cartBow = v);

		// ---------- prawa kolumna ----------
		y = top;
		header(right, w, y, "pvptricks.name.shield", 0xFF7777FF);
		y += HEADER;
		onOff(right, y, w, "pvptricks.opt.enabled", "pvptricks.tip.shield", cfg.shieldTiming, v -> cfg.shieldTiming = v);

		y += ROW + GAP;
		header(right, w, y, "pvptricks.name.axe", 0xFFBBBBBB);
		y += HEADER;
		onOff(right, y, w, "pvptricks.opt.enabled", "pvptricks.tip.axe", cfg.axeSwap, v -> cfg.axeSwap = v);

		y += ROW + GAP;
		header(right, w, y, "pvptricks.name.stun", 0xFFAA55FF);
		y += HEADER;
		onOff(right, y, w, "pvptricks.opt.enabled", "pvptricks.tip.stun", cfg.stunSlam, v -> cfg.stunSlam = v);

		y += ROW + GAP;
		header(right, w, y, "pvptricks.name.mlg", 0xFF3F76E4);
		y += HEADER;
		onOff(right, y, w, "pvptricks.opt.enabled", "pvptricks.tip.mlg", cfg.mlg, v -> cfg.mlg = v);

		y += ROW + GAP;
		header(right, w, y, "pvptricks.name.dtap", 0xFFFFD700);
		y += HEADER;
		int half = (w - 4) / 2;
		onOff(right, y, half, "pvptricks.opt.enabled", "pvptricks.tip.dtap", cfg.doubleTap, v -> cfg.doubleTap = v);
		onOff(right + w - half, y, half, "pvptricks.opt.show.short", "pvptricks.tip.show.dtap", cfg.doubleTapShow, v -> cfg.doubleTapShow = v);
	}

	private void movementPage(int left, int right, int w, int top) {
		// ---------- lewa kolumna ----------
		int y = top;
		header(left, w, y, "pvptricks.name.wind", 0xFF99DDFF);
		y += HEADER;
		onOff(left, y, w, "pvptricks.wind.jump", "pvptricks.tip.wind.jump", cfg.windJump, v -> cfg.windJump = v);

		y += ROW + GAP;
		header(left, w, y, "pvptricks.name.elytra", 0xFFCC99FF);
		y += HEADER;
		onOff(left, y, w, "pvptricks.opt.show", "pvptricks.tip.show.elytra", cfg.elytraShow, v -> cfg.elytraShow = v);

		y += ROW + GAP;
		header(left, w, y, "pvptricks.name.escape", 0xFFDDAAFF);
		y += HEADER;
		tip(addRenderableWidget(new IntSlider(left, y, w, "pvptricks.escape.delay", 2, 12,
				() -> cfg.escapeOpenDelay, v -> cfg.escapeOpenDelay = v)), "pvptricks.tip.escape.delay");

		y += ROW + GAP;
		header(left, w, y, "pvptricks.name.spearmace", 0xFFFFAA00);
		y += HEADER;
		onOff(left, y, w, "pvptricks.opt.show", "pvptricks.tip.spearmace", cfg.spearMaceShow, v -> cfg.spearMaceShow = v);

		// ---------- prawa kolumna ----------
		y = top;
		header(right, w, y, "pvptricks.name.pearl", 0xFF55DDAA);
		y += HEADER;
		tip(addRenderableWidget(CycleButton.<Boolean>builder(
						up -> Component.translatable(up ? "pvptricks.pearl.dir.up" : "pvptricks.pearl.dir.look"), cfg.pearlUp)
				.withValues(Boolean.TRUE, Boolean.FALSE)
				.create(right, y, w, 20, Component.translatable("pvptricks.kb.direction"), (button, value) -> cfg.pearlUp = value)),
				"pvptricks.tip.pearl.dir");
		y += ROW;
		tip(addRenderableWidget(new IntSlider(right, y, w, "pvptricks.pearl.delay", 0, 4, () -> cfg.pearlDelay, v -> cfg.pearlDelay = v)),
				"pvptricks.tip.pearl.delay");

		y += ROW + GAP;
		header(right, w, y, "pvptricks.name.pearlpath", 0xFF33FFCC);
		y += HEADER;
		onOff(right, y, w, "pvptricks.opt.enabled", "pvptricks.tip.pearlpath", cfg.pearlPath, v -> cfg.pearlPath = v);

		y += ROW + GAP;
		header(right, w, y, "pvptricks.name.health", 0xFFFF5555);
		y += HEADER;
		onOff(right, y, w, "pvptricks.opt.enabled", "pvptricks.tip.health", cfg.healthTags, v -> cfg.healthTags = v);

		y += ROW + GAP;
		header(right, w, y, "pvptricks.name.backstab", 0xFFFF5555);
		y += HEADER;
		int half = (w - 4) / 2;
		onOff(right, y, half, "pvptricks.backstab.reopen", "pvptricks.tip.backstab", cfg.backstabReopen, v -> cfg.backstabReopen = v);
		onOff(right + w - half, y, half, "pvptricks.opt.show.short", "pvptricks.tip.show.backstab", cfg.backstabShow, v -> cfg.backstabShow = v);
	}

	/** Easy 360, skok z krawędzi, czy doskoczę, perła na łóżko. */
	private void parkourPage(int left, int right, int w, int top) {
		// ---------- lewa kolumna ----------
		int y = top;
		header(left, w, y, "pvptricks.name.e360", 0xFFFFFFFF);
		y += HEADER;
		tip(addRenderableWidget(CycleButton.<Config.Side>builder(Config.Side::label, cfg.e360Side)
				.withValues(Config.Side.values())
				.create(left, y, w, 20, Component.translatable("pvptricks.e360.side"), (button, value) -> cfg.e360Side = value)),
				"pvptricks.tip.e360.side");

		y += ROW + GAP;
		header(left, w, y, "pvptricks.name.edge", 0xFF77DDFF);
		y += HEADER;
		onOff(left, y, w, "pvptricks.opt.enabled", "pvptricks.tip.edge", cfg.edgeJump, v -> cfg.edgeJump = v);
		y += ROW;
		onOff(left, y, w, "pvptricks.edge.sprint", "pvptricks.tip.edge.sprint", cfg.edgeJumpSprintOnly, v -> cfg.edgeJumpSprintOnly = v);

		y += ROW + GAP;
		header(left, w, y, "pvptricks.name.jumpcheck", 0xFF55FF55);
		y += HEADER;
		onOff(left, y, w, "pvptricks.opt.enabled", "pvptricks.tip.jumpcheck", cfg.jumpCheck, v -> cfg.jumpCheck = v);
		y += ROW;
		onOff(left, y, w, "pvptricks.jumpcheck.path", "pvptricks.tip.jumpcheck.path", cfg.jumpCheckPath, v -> cfg.jumpCheckPath = v);

		// ---------- prawa kolumna ----------
		y = top;
		header(right, w, y, "pvptricks.name.bedpearl", 0xFFFF77AA);
		y += HEADER;
		tip(addRenderableWidget(CycleButton.<Config.BedTarget>builder(Config.BedTarget::label, cfg.bedPearlTarget)
				.withValues(Config.BedTarget.values())
				.create(right, y, w, 20, Component.translatable("pvptricks.bedpearl.target"), (button, value) -> cfg.bedPearlTarget = value)),
				"pvptricks.tip.bedpearl.target");
		y += ROW;
		tip(addRenderableWidget(CycleButton.<Config.PearlArc>builder(Config.PearlArc::label, cfg.bedPearlArc)
				.withValues(Config.PearlArc.values())
				.create(right, y, w, 20, Component.translatable("pvptricks.bedpearl.arc"), (button, value) -> cfg.bedPearlArc = value)),
				"pvptricks.tip.bedpearl.arc");
		y += ROW;
		tip(addRenderableWidget(CycleButton.<Config.PearlPhysics>builder(Config.PearlPhysics::label, cfg.bedPearlPhysics)
				.withValues(Config.PearlPhysics.values())
				.create(right, y, w, 20, Component.translatable("pvptricks.bedpearl.physics"), (button, value) -> cfg.bedPearlPhysics = value)),
				"pvptricks.tip.bedpearl.physics");
		y += ROW;
		onOff(right, y, w, "pvptricks.opt.show", "pvptricks.tip.show.bedpearl", cfg.bedPearlShow, v -> cfg.bedPearlShow = v);
	}

	/** Auto mace i napierśnik przy hicie mace. */
	private void macePage(int left, int right, int w, int top) {
		int y = top;
		header(left, w, y, "pvptricks.name.automace", 0xFFFF7F3F);
		y += HEADER;
		onOff(left, y, w, "pvptricks.opt.enabled", "pvptricks.tip.automace", cfg.autoMace, v -> cfg.autoMace = v);
		y += ROW;
		onOff(left, y, w, "pvptricks.automace.wind", "pvptricks.tip.automace.wind", cfg.autoMaceWind, v -> cfg.autoMaceWind = v);
		y += ROW;
		onOff(left, y, w, "pvptricks.aim.players", "pvptricks.tip.automace.players", cfg.autoMacePlayersOnly, v -> cfg.autoMacePlayersOnly = v);
		y += ROW;
		onOff(left, y, w, "pvptricks.opt.show.short", "pvptricks.tip.show.automace", cfg.autoMaceShow, v -> cfg.autoMaceShow = v);

		y = top;
		header(right, w, y, "pvptricks.name.macechest", 0xFFAAAAAA);
		y += HEADER;
		onOff(right, y, w, "pvptricks.opt.enabled", "pvptricks.tip.macechest", cfg.maceChest, v -> cfg.maceChest = v);
	}

	/** Wsparcie celowania. */
	private void aimPage(int left, int right, int w, int top) {
		int y = top;
		header(left, w, y, "pvptricks.name.aim", 0xFF55FF55);
		y += HEADER;
		onOff(left, y, w, "pvptricks.opt.enabled", "pvptricks.tip.aim", cfg.aimAssist, v -> cfg.aimAssist = v);
		y += ROW;
		tip(addRenderableWidget(CycleButton.<Config.AimMode>builder(Config.AimMode::label, cfg.aimMode)
				.withValues(Config.AimMode.values())
				.create(left, y, w, 20, Component.translatable("pvptricks.aim.mode"), (button, value) -> cfg.aimMode = value)),
				"pvptricks.tip.aim.mode");
		y += ROW;
		tip(addRenderableWidget(new IntSlider(left, y, w, "pvptricks.aim.strength", 1, 100, () -> cfg.aimStrength, v -> cfg.aimStrength = v)),
				"pvptricks.tip.aim.strength");
		y += ROW;
		onOff(left, y, w, "pvptricks.aim.needmouse", "pvptricks.tip.aim.needmouse", cfg.aimNeedMouse, v -> cfg.aimNeedMouse = v);

		y = top + HEADER;
		tip(addRenderableWidget(new IntSlider(right, y, w, "pvptricks.aim.range", 3, 8, () -> cfg.aimRange, v -> cfg.aimRange = v)),
				"pvptricks.tip.aim.range");
		y += ROW;
		tip(addRenderableWidget(new IntSlider(right, y, w, "pvptricks.aim.fov", 20, 180, () -> cfg.aimFov, v -> cfg.aimFov = v)),
				"pvptricks.tip.aim.fov");
		y += ROW;
		onOff(right, y, w, "pvptricks.aim.players", "pvptricks.tip.aim.players", cfg.aimPlayersOnly, v -> cfg.aimPlayersOnly = v);
		y += ROW;
		onOff(right, y, w, "pvptricks.aim.attacking", "pvptricks.tip.aim.attacking", cfg.aimOnlyAttacking, v -> cfg.aimOnlyAttacking = v);

		// ---------- HUD ----------
		y += ROW + GAP;
		headers.add(new Header(width / 2, y, Component.translatable("pvptricks.hud.header"), 0xFFFFFFFF));
		y += HEADER;
		onOff(left, y, w, "pvptricks.hud.panel.status", "pvptricks.tip.hud.status", cfg.hudShowStatus, v -> cfg.hudShowStatus = v);
		onOff(right, y, w, "pvptricks.hud.panel.binds", "pvptricks.tip.hud.binds", cfg.hudShowBinds, v -> cfg.hudShowBinds = v);
		y += ROW;
		tip(addRenderableWidget(Button.builder(Component.translatable("pvptricks.hudedit.open"), b -> {
			if (minecraft != null) minecraft.gui.setScreen(new HudEditScreen(this));
		}).bounds(left, y, right + w - left, 20).build()), "pvptricks.tip.hud.move");
	}

	/** ESP graczy i przyjaciele. */
	private void playersPage(int left, int right, int w, int top) {
		// ---------- lewa kolumna ----------
		int y = top;
		header(left, w, y, "pvptricks.name.esp", 0xFFFF5555);
		y += HEADER;
		onOff(left, y, w, "pvptricks.opt.enabled", "pvptricks.tip.esp", cfg.esp, v -> cfg.esp = v);
		y += ROW;
		int half = (w - 4) / 2;
		onOff(left, y, half, "pvptricks.esp.box", "pvptricks.tip.esp.box", cfg.espBox, v -> cfg.espBox = v);
		onOff(left + w - half, y, half, "pvptricks.esp.glow", "pvptricks.tip.esp.glow", cfg.espGlow, v -> cfg.espGlow = v);
		y += ROW;
		onOff(left, y, half, "pvptricks.esp.tracers", "pvptricks.tip.esp.tracers", cfg.espTracers, v -> cfg.espTracers = v);
		onOff(left + w - half, y, half, "pvptricks.esp.labels", "pvptricks.tip.esp.labels", cfg.espLabels, v -> cfg.espLabels = v);
		y += ROW;
		tip(addRenderableWidget(CycleButton.<Config.EspColor>builder(Config.EspColor::label, cfg.espColor)
				.withValues(Config.EspColor.values())
				.create(left, y, w, 20, Component.translatable("pvptricks.esp.color"), (button, value) -> cfg.espColor = value)),
				"pvptricks.tip.esp.color");
		y += ROW;
		tip(addRenderableWidget(new IntSlider(left, y, w, "pvptricks.esp.range", 8, 256, () -> cfg.espRange, v -> cfg.espRange = v)),
				"pvptricks.tip.esp.range");

		// ---------- prawa kolumna ----------
		y = top;
		header(right, w, y, "pvptricks.name.friends", 0xFF55FFFF);
		y += HEADER;
		onOff(right, y, w, "pvptricks.opt.enabled", "pvptricks.tip.friends", cfg.friendsOn, v -> cfg.friendsOn = v);
		y += ROW;
		onOff(right, y, w, "pvptricks.friends.block", "pvptricks.tip.friends.block", cfg.friendsBlockHits, v -> cfg.friendsBlockHits = v);
		y += ROW;
		onOff(right, y, w, "pvptricks.friends.tag", "pvptricks.tip.friends.tag", cfg.friendsTag, v -> cfg.friendsTag = v);
		y += ROW;
		tip(addRenderableWidget(Button.builder(Component.translatable("pvptricks.friends.open", cfg.friends.size()), b -> {
			if (minecraft != null) minecraft.gui.setScreen(new FriendsScreen(this));
		}).bounds(right, y, w, 20).build()), "pvptricks.tip.friends.open");
	}

	/** Jeden przełącznik "pokaż u mnie" na każdy tryb. */
	private void previewPage(int left, int right, int w, int top) {
		headers.add(new Header(width / 2, top, Component.translatable("pvptricks.show.header"), 0xFFFFFFFF));
		int y = top + HEADER;
		onOff(left, y, w, "pvptricks.name.kb", "pvptricks.tip.show.kb", cfg.kbShow, v -> cfg.kbShow = v);
		onOff(right, y, w, "pvptricks.name.ldir", "pvptricks.tip.show.ldir", cfg.ldirShow, v -> cfg.ldirShow = v);
		y += ROW;
		onOff(left, y, w, "pvptricks.name.swap", "pvptricks.tip.show.swap", cfg.swapShow, v -> cfg.swapShow = v);
		onOff(right, y, w, "pvptricks.name.lunge", "pvptricks.tip.show.lunge", cfg.lungeShow, v -> cfg.lungeShow = v);
		y += ROW;
		onOff(left, y, w, "pvptricks.name.axe", "pvptricks.tip.show.axe", cfg.axeShow, v -> cfg.axeShow = v);
		onOff(right, y, w, "pvptricks.name.stun", "pvptricks.tip.show.stun", cfg.stunShow, v -> cfg.stunShow = v);
		y += ROW;
		onOff(left, y, w, "pvptricks.name.tick", "pvptricks.tip.show.tick", cfg.tickShow, v -> cfg.tickShow = v);
		onOff(right, y, w, "pvptricks.name.shield", "pvptricks.tip.show.shield", cfg.shieldShow, v -> cfg.shieldShow = v);
		y += ROW;
		onOff(left, y, w, "pvptricks.name.crit", "pvptricks.tip.show.crit", cfg.critShow, v -> cfg.critShow = v);
		onOff(right, y, w, "pvptricks.name.cart", "pvptricks.tip.show.cart", cfg.cartShow, v -> cfg.cartShow = v);
		y += ROW;
		onOff(left, y, w, "pvptricks.name.wind", "pvptricks.tip.show.wind", cfg.windShow, v -> cfg.windShow = v);
		onOff(right, y, w, "pvptricks.name.pearl", "pvptricks.tip.show.pearl", cfg.pearlShow, v -> cfg.pearlShow = v);
		y += ROW;
		onOff(left, y, w, "pvptricks.name.mlg", "pvptricks.tip.show.mlg", cfg.mlgShow, v -> cfg.mlgShow = v);
		onOff(right, y, w, "pvptricks.name.escape", "pvptricks.tip.show.escape", cfg.escapeShow, v -> cfg.escapeShow = v);
	}

	private void header(int x, int w, int y, String key, int color) {
		headers.add(new Header(x + w / 2, y, Component.translatable(key), color));
	}

	private void onOff(int x, int y, int w, String key, String tooltip, boolean value, Consumer<Boolean> setter) {
		tip(addRenderableWidget(CycleButton.onOffBuilder(value)
				.create(x, y, w, 20, Component.translatable(key), (button, v) -> setter.accept(v))), tooltip);
	}

	private void slotButton(int x, int y, int w, String key, String tooltip, int value, Consumer<Integer> setter) {
		tip(addRenderableWidget(CycleButton.<Integer>builder(slot -> Component.literal(String.valueOf(slot + 1)), value)
				.withValues(SLOTS)
				.create(x, y, w, 20, Component.translatable(key), (button, v) -> setter.accept(v))), tooltip);
	}

	private static void tip(AbstractWidget widget, String key) {
		widget.setTooltip(Tooltip.create(Component.translatable(key)));
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor context, int mouseX, int mouseY, float delta) {
		super.extractRenderState(context, mouseX, mouseY, delta);
		context.centeredText(font, title, width / 2, top, 0xFFFFFFFF);
		for (Header header : headers) {
			context.centeredText(font, header.text(), header.centerX(), header.y(), header.color());
		}
		if (slot1Y >= 0 && minecraft != null && minecraft.player != null) {
			context.item(minecraft.player.getInventory().getItem(cfg.slot1), slotIconX, slot1Y + 2);
			context.item(minecraft.player.getInventory().getItem(cfg.slot2), slotIconX, slot2Y + 2);
		}
	}

	@Override
	public void onClose() {
		cfg.save();
		if (minecraft != null) minecraft.gui.setScreen(parent);
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	/** Suwak liczby całkowitej z zakresu min..max. */
	private static class IntSlider extends AbstractSliderButton {
		private final String labelKey;
		private final int min;
		private final int max;
		private final IntSupplier getter;
		private final IntConsumer setter;

		IntSlider(int x, int y, int w, String labelKey, int min, int max, IntSupplier getter, IntConsumer setter) {
			super(x, y, w, 20, Component.empty(), (getter.getAsInt() - min) / (double) (max - min));
			this.labelKey = labelKey;
			this.min = min;
			this.max = max;
			this.getter = getter;
			this.setter = setter;
			updateMessage();
		}

		@Override
		protected void updateMessage() {
			setMessage(Component.translatable(labelKey, getter.getAsInt()));
		}

		@Override
		protected void applyValue() {
			setter.accept((int) Math.round(min + value * (max - min)));
		}
	}

	/** Suwak kąta od -180° do 180°. */
	private static class AngleSlider extends IntSlider {
		AngleSlider(int x, int y, int w, String labelKey, IntSupplier getter, IntConsumer setter) {
			super(x, y, w, labelKey, -180, 180, getter, setter);
		}
	}
}
