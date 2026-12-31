package pl.vsake.pvptricks;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.util.ARGB;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraft.util.Util;
import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.platform.InputConstants;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.IntConsumer;
import java.util.function.IntSupplier;
import java.util.function.Supplier;

/**
 * Menu w stylu ClickGUI: panel na kategorię (przeciągany za nagłówek, PPM na nagłówku zwija), w nim
 * moduły. LPM na module włącza/wyłącza, PPM rozwija ustawienia, ŚPM ustawia bind. Pisanie z klawiatury
 * filtruje moduły, kółko przesuwa wszystkie panele, opis najechanego elementu jest na dole ekranu.
 */
public class ClickGuiScreen extends Screen {
	private static final int PANEL_W = 112;
	private static final int HEADER_H = 18;
	private static final int MODULE_H = 15;
	private static final int ROW_H = 13;
	private static final int SLIDER_H = 19;
	private static final int SPACING = 6;

	private static final int PANEL_BG = 0xE6111116;
	private static final int SETTINGS_BG = 0xF00B0B0F;
	private static final int TEXT = 0xFFEDEDF5;
	private static final int TEXT_OFF = 0xFFA9A9B8;
	private static final int DIM = 0xFF74747F;
	private static final int TRACK = 0xFF33333D;
	/** Klawisz zajęty też przez inny bind. */
	private static final int WARN = 0xFFFF5555;

	private final Screen parent;
	private final Config cfg = PvpTricksMod.config;
	private final List<Panel> panels = new ArrayList<>();
	private final List<Hit> hits = new ArrayList<>();
	private EditBox search;
	/** Tekst z pola i to samo po {@link Aliases#fold}. */
	private String typed = "";
	private String query = "";
	private boolean laidOut;

	private float openAnim;
	private long lastFrame = Util.getMillis();
	private Panel dragging;
	private double grabX;
	private double grabY;
	private Hit slider;
	/** Klawisz czekający na nowy bind (po ŚPM albo kliknięciu w "Bind"). */
	private KeyMapping listening;
	/** Wciśnięty klawisz jest już zajęty: drugie wciśnięcie tego samego ustawia go mimo to. */
	private InputConstants.Key takenCode;
	private KeyMapping takenBy;
	/** Wciśnięty klawisz poszedł na bind: jego litera nie może wpaść do wyszukiwarki. */
	private boolean bindKeyHeld;
	private Component hoverTip;

	public ClickGuiScreen(Screen parent) {
		super(Component.translatable("pvptricks.title"));
		this.parent = parent;
		buildPanels();
	}

	// ------------------------------------------------------------------ model

	private record Hit(int x, int y, int w, int h, Panel panel, Module module, Setting setting, boolean header) {
		boolean contains(double px, double py) {
			return px >= x && px < x + w && py >= y && py < y + h;
		}
	}

	private static final class Panel {
		final String id;
		final Component title;
		final String icon;
		final List<Module> modules;
		int x;
		int y;
		int h;
		boolean collapsed;
		float expand = 1f;

		Panel(String id, Component title, String icon, List<Module> modules) {
			this.id = id;
			this.title = title;
			this.icon = icon;
			this.modules = modules;
		}
	}

	private static final class Module {
		final String nameKey;
		final String tipKey;
		/** null: moduł tylko pod klawisz, bez stałego włączenia. */
		final BooleanSupplier on;
		final Consumer<Boolean> set;
		final List<Setting> settings = new ArrayList<>();
		final KeyMapping key;
		/** Moduł bez klawisza nic nie robi: włączenie od razu pyta o klawisz, a ustawienie klawisza włącza moduł. */
		boolean needsKey;
		boolean open;
		float openAnim;
		float onAnim;
		float hoverAnim;

		Module(String nameKey, String tipKey, BooleanSupplier on, Consumer<Boolean> set, Setting... settings) {
			this.nameKey = nameKey;
			this.tipKey = tipKey;
			this.on = on;
			this.set = set;
			this.settings.addAll(Arrays.asList(settings));
			this.key = HudPanels.keyFor(nameKey);
			if (key != null) this.settings.add(new BindSetting(key));
			this.onAnim = on != null && on.getAsBoolean() ? 1f : 0f;
		}

		boolean enabled() {
			return on != null && on.getAsBoolean();
		}

		Module needsKey() {
			needsKey = true;
			return this;
		}
	}

	abstract static class Setting {
		final String labelKey;
		final String tipKey;
		BooleanSupplier visible = () -> true;

		Setting(String labelKey, String tipKey) {
			this.labelKey = labelKey;
			this.tipKey = tipKey;
		}

		Setting when(BooleanSupplier visible) {
			this.visible = visible;
			return this;
		}

		int height() {
			return ROW_H;
		}

		Component label() {
			return Component.translatable(labelKey);
		}

		abstract void draw(ClickGuiScreen s, GuiGraphicsExtractor c, int x, int y, int w, boolean hover, float dt);

		void click(ClickGuiScreen s, int button, double mouseX, Hit hit) {
		}

		Component tip() {
			return Component.translatable(tipKey);
		}

		// Dalej: to samo ustawienie w komendzie ";set".

		/** Nazwa z menu bez wartości: "Zwykłe poniżej: 8 HP" to "Zwykłe poniżej". */
		String name() {
			String text = Component.translatable(labelKey, "\u0000").getString();
			int value = text.indexOf('\u0000');
			return (value < 0 ? text : text.substring(0, value)).replaceAll("[\\s:]+$", "").trim();
		}

		/** Nazwa, krótki identyfikator (ostatni człon klucza) i aliasy. */
		List<String> names() {
			List<String> names = Aliases.names(labelKey, name());
			names.add(labelKey.substring(labelKey.lastIndexOf('.') + 1));
			return names;
		}

		boolean exact(String folded) {
			return names().stream().anyMatch(n -> Aliases.fold(n).equals(folded));
		}

		boolean matches(String folded) {
			return names().stream().anyMatch(n -> Aliases.fold(n).contains(folded));
		}

		/** Wartości do podpowiedzi; puste: tego ustawienia nie da się zmienić komendą. */
		List<String> values() {
			return List.of();
		}

		boolean accepts(String value) {
			return false;
		}

		/** @return false: zła wartość, nic się nie zmieniło */
		boolean put(String value) {
			return false;
		}

		/** Nazwa z obecną wartością. */
		String shown() {
			return label().getString();
		}

		/** Dozwolone wartości, do pokazania graczowi. */
		String range() {
			return String.join(", ", values());
		}
	}

	private static final class BoolSetting extends Setting {
		final BooleanSupplier get;
		final Consumer<Boolean> set;
		float anim;

		BoolSetting(String labelKey, String tipKey, BooleanSupplier get, Consumer<Boolean> set) {
			super(labelKey, tipKey);
			this.get = get;
			this.set = set;
			this.anim = get.getAsBoolean() ? 1f : 0f;
		}

		@Override
		void draw(ClickGuiScreen s, GuiGraphicsExtractor c, int x, int y, int w, boolean hover, float dt) {
			boolean v = get.getAsBoolean();
			anim = approach(anim, v ? 1f : 0f, dt * 8f);
			s.label(c, label(), x, y + 2, w - 18, hover || v ? TEXT : TEXT_OFF);
			int sx = x + w - 15;
			int sy = y + 3;
			int track = ARGB.srgbLerp(anim, TRACK, s.accent(sx - x));
			round1(c, sx, sy, 15, 7, track);
			int kx = sx + 1 + Math.round(anim * 8);
			c.fill(kx, sy + 1, kx + 5, sy + 6, 0xFFFFFFFF);
		}

		@Override
		void click(ClickGuiScreen s, int button, double mouseX, Hit hit) {
			if (button == InputConstants.MOUSE_BUTTON_LEFT || button == InputConstants.MOUSE_BUTTON_RIGHT) set.accept(!get.getAsBoolean());
		}

		@Override
		List<String> values() {
			return Commands.polish() ? List.of("wł", "wył") : List.of("on", "off");
		}

		@Override
		boolean accepts(String value) {
			return Commands.isOn(value) || Commands.isOff(value);
		}

		@Override
		boolean put(String value) {
			if (!accepts(value)) return false;
			set.accept(Commands.isOn(value));
			return true;
		}

		@Override
		String shown() {
			return name() + ": " + Component.translatable(get.getAsBoolean() ? "pvptricks.proxy.on" : "pvptricks.proxy.off").getString();
		}
	}

	private static final class ChoiceSetting<E> extends Setting {
		final Supplier<E> get;
		final Consumer<E> set;
		final List<E> values;
		final Function<E, Component> name;

		ChoiceSetting(String labelKey, String tipKey, Supplier<E> get, Consumer<E> set, List<E> values, Function<E, Component> name) {
			super(labelKey, tipKey);
			this.get = get;
			this.set = set;
			this.values = values;
			this.name = name;
		}

		@Override
		void draw(ClickGuiScreen s, GuiGraphicsExtractor c, int x, int y, int w, boolean hover, float dt) {
			String value = s.font.plainSubstrByWidth(name.apply(get.get()).getString(), w * 3 / 5);
			int vw = s.font.width(value);
			s.label(c, label(), x, y + 2, w - vw - 4, hover ? TEXT : TEXT_OFF);
			c.text(s.font, value, x + w - vw, y + 2, s.accent(w));
		}

		@Override
		void click(ClickGuiScreen s, int button, double mouseX, Hit hit) {
			int i = values.indexOf(get.get());
			if (button == InputConstants.MOUSE_BUTTON_LEFT) set.accept(values.get((i + 1) % values.size()));
			else if (button == InputConstants.MOUSE_BUTTON_RIGHT) set.accept(values.get((i - 1 + values.size()) % values.size()));
		}

		/** Nazwa z menu (albo jej początek, gdy pasuje tylko jedna), a dla wyliczeń także angielska z kodu. */
		private E parse(String value) {
			String folded = Aliases.fold(value);
			for (E v : values) {
				if (Aliases.fold(name.apply(v).getString()).equals(folded) || value.equalsIgnoreCase(String.valueOf(v))) return v;
			}
			List<E> found = folded.isEmpty() ? List.of() : values.stream().filter(v -> Aliases.fold(name.apply(v).getString()).startsWith(folded)).toList();
			return found.size() == 1 ? found.getFirst() : null;
		}

		@Override
		List<String> values() {
			return values.stream().map(v -> name.apply(v).getString()).toList();
		}

		@Override
		boolean accepts(String value) {
			return parse(value) != null;
		}

		@Override
		boolean put(String value) {
			E v = parse(value);
			if (v != null) set.accept(v);
			return v != null;
		}

		@Override
		String shown() {
			return name() + ": " + name.apply(get.get()).getString();
		}
	}

	private static class SliderSetting extends Setting {
		final int min;
		final int max;
		final IntSupplier get;
		final IntConsumer set;
		float shown = -1;

		SliderSetting(String labelKey, String tipKey, int min, int max, IntSupplier get, IntConsumer set) {
			super(labelKey, tipKey);
			this.min = min;
			this.max = max;
			this.get = get;
			this.set = set;
		}

		@Override
		int height() {
			return SLIDER_H;
		}

		@Override
		Component label() {
			return Component.translatable(labelKey, get.getAsInt());
		}

		@Override
		void draw(ClickGuiScreen s, GuiGraphicsExtractor c, int x, int y, int w, boolean hover, float dt) {
			s.label(c, label(), x, y + 2, w, hover ? TEXT : TEXT_OFF);
			float target = (get.getAsInt() - min) / (float) (max - min);
			shown = shown < 0 ? target : approach(shown, target, dt * 10f);
			int by = y + 13;
			c.fill(x, by, x + w, by + 2, TRACK);
			int fx = x + Math.round(shown * w);
			s.hGradient(c, x, by, fx, by + 2, 0, 0xFF);
			c.fill(fx - 1, by - 2, fx + 2, by + 4, 0xFFFFFFFF);
		}

		@Override
		void click(ClickGuiScreen s, int button, double mouseX, Hit hit) {
			if (button != InputConstants.MOUSE_BUTTON_LEFT) return;
			s.slider = hit;
			drag(mouseX, hit);
		}

		void drag(double mouseX, Hit hit) {
			int inner = hit.w() - 10;
			double f = Mth.clamp((mouseX - hit.x() - 5) / inner, 0, 1);
			set.accept((int) Math.round(min + f * (max - min)));
		}

		@Override
		List<String> values() {
			// Długi zakres: kilkanaście wartości na przykład, wpisać można każdą.
			int step = Math.max(1, (max - min) / 10);
			if (max - min <= 20) step = 1;
			List<String> values = new ArrayList<>();
			for (int v = min; v <= max; v += step) values.add(String.valueOf(v));
			return values;
		}

		@Override
		boolean accepts(String value) {
			return value.matches("-?\\d{1,6}") && Integer.parseInt(value) >= min && Integer.parseInt(value) <= max;
		}

		@Override
		boolean put(String value) {
			if (!accepts(value)) return false;
			set.accept(Integer.parseInt(value));
			return true;
		}

		@Override
		String range() {
			return min + "-" + max;
		}
	}

	private static class ActionSetting extends Setting {
		final Consumer<ClickGuiScreen> action;

		ActionSetting(String labelKey, String tipKey, Consumer<ClickGuiScreen> action) {
			super(labelKey, tipKey);
			this.action = action;
		}

		@Override
		void draw(ClickGuiScreen s, GuiGraphicsExtractor c, int x, int y, int w, boolean hover, float dt) {
			if (hover) c.fill(x - 2, y, x + w + 2, y + ROW_H, 0x18FFFFFF);
			s.label(c, label(), x, y + 2, w - 8, hover ? TEXT : TEXT_OFF);
			c.text(s.font, ">", x + w - 5, y + 2, s.accent(w));
		}

		@Override
		void click(ClickGuiScreen s, int button, double mouseX, Hit hit) {
			if (button == InputConstants.MOUSE_BUTTON_LEFT) action.accept(s);
		}
	}

	private static final class BindSetting extends Setting {
		final KeyMapping key;

		BindSetting(KeyMapping key) {
			super("pvptricks.gui.bind", "pvptricks.tip.gui.bind");
			this.key = key;
		}

		@Override
		void draw(ClickGuiScreen s, GuiGraphicsExtractor c, int x, int y, int w, boolean hover, float dt) {
			Component value = s.listening == key ? Component.translatable("pvptricks.gui.bind.wait")
					: key.isUnbound() ? Component.translatable("pvptricks.gui.bind.none") : key.getTranslatedKeyMessage();
			String v = s.font.plainSubstrByWidth(value.getString(), w * 3 / 5);
			int vw = s.font.width(v);
			s.label(c, label(), x, y + 2, w - vw - 4, hover ? TEXT : TEXT_OFF);
			boolean blink = s.listening == key && (Util.getMillis() / 400) % 2 == 0;
			c.text(s.font, v, x + w - vw, y + 2, blink ? TEXT : s.listening == key ? s.accent(w) : KeyNames.takenBy(key) != null ? WARN : DIM);
		}

		@Override
		Component tip() {
			KeyMapping other = KeyNames.takenBy(key);
			return other == null ? super.tip() : Component.translatable("pvptricks.gui.bind.shared", Component.translatable(other.getName()));
		}

		@Override
		void click(ClickGuiScreen s, int button, double mouseX, Hit hit) {
			if (button == InputConstants.MOUSE_BUTTON_LEFT) s.listen(key);
			else if (button == InputConstants.MOUSE_BUTTON_RIGHT) s.rebind(key, InputConstants.UNKNOWN);
		}
	}

	// ------------------------------------------------------------------ moduły

	private static Setting bool(String labelKey, String tipKey, BooleanSupplier get, Consumer<Boolean> set) {
		return new BoolSetting(labelKey, tipKey, get, set);
	}

	private static Setting show(String tipKey, BooleanSupplier get, Consumer<Boolean> set) {
		return new BoolSetting("pvptricks.opt.show", tipKey, get, set);
	}

	private static <E extends Enum<E>> Setting choice(String labelKey, String tipKey, Supplier<E> get, Consumer<E> set,
			E[] values, Function<E, Component> name) {
		return new ChoiceSetting<>(labelKey, tipKey, get, set, List.of(values), name);
	}

	private static Setting slider(String labelKey, String tipKey, int min, int max, IntSupplier get, IntConsumer set) {
		return new SliderSetting(labelKey, tipKey, min, max, get, set);
	}

	private static Setting slot(String labelKey, String tipKey, IntSupplier get, IntConsumer set) {
		List<Integer> slots = List.of(0, 1, 2, 3, 4, 5, 6, 7, 8);
		return new ChoiceSetting<>(labelKey, tipKey, get::getAsInt, set::accept, slots, v -> Component.literal(String.valueOf(v + 1)));
	}

	private static Setting action(String labelKey, String tipKey, Consumer<ClickGuiScreen> action) {
		return new ActionSetting(labelKey, tipKey, action);
	}

	private static Module module(String id, String tipKey, BooleanSupplier on, Consumer<Boolean> set, Setting... settings) {
		return new Module("pvptricks.name." + id, tipKey, on, set, settings);
	}

	/** Moduł bez stałego włączenia: działa pod klawiszem. */
	private static Module keyModule(String id, String tipKey, Setting... settings) {
		return new Module("pvptricks.name." + id, tipKey, null, null, settings);
	}

	private void panel(String id, String titleKey, String icon, Module... modules) {
		panels.add(new Panel(id, Component.translatable(titleKey), icon, new ArrayList<>(List.of(modules))));
	}

	private void buildPanels() {
		Config c = cfg;
		panel("click", "pvptricks.page.0", "⚔",
				module("kb", "pvptricks.tip.kb.always", () -> c.kbAlways, v -> c.kbAlways = v,
						choice("pvptricks.kb.direction", "pvptricks.tip.kb.direction", () -> c.direction, v -> c.direction = v,
								Config.Direction.values(), Config.Direction::label),
						slider("pvptricks.kb.angle", "pvptricks.tip.kb.direction", -180, 180, () -> c.customAngle, v -> c.customAngle = v)
								.when(() -> c.direction == Config.Direction.CUSTOM),
						bool("pvptricks.kb.sprint", "pvptricks.tip.kb.sprint", () -> c.kbForceSprint, v -> c.kbForceSprint = v),
						show("pvptricks.tip.show.kb", () -> c.kbShow, v -> c.kbShow = v)),
				module("swap", "pvptricks.tip.swap.always", () -> c.swapAlways, v -> c.swapAlways = v,
						slot("pvptricks.swap.slot1", "pvptricks.tip.swap.slot1", () -> c.slot1, v -> c.slot1 = v),
						slot("pvptricks.swap.slot2", "pvptricks.tip.swap.slot2", () -> c.slot2, v -> c.slot2 = v),
						bool("pvptricks.swap.return", "pvptricks.tip.swap.return", () -> c.returnToSlot1, v -> c.returnToSlot1 = v),
						show("pvptricks.tip.show.swap", () -> c.swapShow, v -> c.swapShow = v)),
				module("lunge", "pvptricks.tip.lunge", () -> c.lungeAlways, v -> c.lungeAlways = v,
						show("pvptricks.tip.show.lunge", () -> c.lungeShow, v -> c.lungeShow = v)),
				module("ldir", "pvptricks.tip.ldir.always", () -> c.ldirAlways, v -> c.ldirAlways = v,
						choice("pvptricks.kb.direction", "pvptricks.tip.ldir.direction", () -> c.lungeDirection, v -> c.lungeDirection = v,
								Config.LungeDir.values(), Config.LungeDir::label),
						slider("pvptricks.kb.angle", "pvptricks.tip.ldir.direction", -180, 180, () -> c.lungeAngle, v -> c.lungeAngle = v)
								.when(() -> c.lungeDirection == Config.LungeDir.CUSTOM),
						show("pvptricks.tip.show.ldir", () -> c.ldirShow, v -> c.ldirShow = v)),
				keyModule("web", "pvptricks.tip.web",
						bool("pvptricks.web.auto", "pvptricks.tip.web.auto", () -> c.webAuto, v -> c.webAuto = v),
						slider("pvptricks.web.lead", "pvptricks.tip.web.lead", 0, 8, () -> c.webLead, v -> c.webLead = v),
						show("pvptricks.tip.show.web", () -> c.webShow, v -> c.webShow = v)),
				keyModule("anchor", "pvptricks.tip.anchor",
						slider("pvptricks.anchor.delay", "pvptricks.tip.anchor.delay", 0, 10, () -> c.anchorDelay, v -> c.anchorDelay = v),
						show("pvptricks.tip.show.anchor", () -> c.anchorShow, v -> c.anchorShow = v)));

		panel("auto", "pvptricks.page.1", "⚙",
				module("tick", "pvptricks.tip.tick", () -> c.tickSync, v -> c.tickSync = v,
						choice("pvptricks.tick.mode", "pvptricks.tip.tick.mode", () -> c.tickMode, v -> c.tickMode = v,
								Config.TickMode.values(), Config.TickMode::label),
						show("pvptricks.tip.show.tick", () -> c.tickShow, v -> c.tickShow = v)),
				module("crit", "pvptricks.tip.crit", () -> c.critTiming, v -> c.critTiming = v,
						bool("pvptricks.crit.sprint", "pvptricks.tip.crit.sprint", () -> c.critDropSprint, v -> c.critDropSprint = v),
						show("pvptricks.tip.show.crit", () -> c.critShow, v -> c.critShow = v)),
				module("shield", "pvptricks.tip.shield", () -> c.shieldTiming, v -> c.shieldTiming = v,
						show("pvptricks.tip.show.shield", () -> c.shieldShow, v -> c.shieldShow = v)),
				module("axe", "pvptricks.tip.axe", () -> c.axeSwap, v -> c.axeSwap = v,
						show("pvptricks.tip.show.axe", () -> c.axeShow, v -> c.axeShow = v)),
				module("stun", "pvptricks.tip.stun", () -> c.stunSlam, v -> c.stunSlam = v,
						show("pvptricks.tip.show.stun", () -> c.stunShow, v -> c.stunShow = v)),
				module("cart", "pvptricks.tip.cart", () -> c.cartBow, v -> c.cartBow = v,
						show("pvptricks.tip.show.cart", () -> c.cartShow, v -> c.cartShow = v)),
				module("mlg", "pvptricks.tip.mlg", () -> c.mlg, v -> c.mlg = v,
						show("pvptricks.tip.show.mlg", () -> c.mlgShow, v -> c.mlgShow = v)),
				module("clutch", "pvptricks.tip.clutch", () -> c.blockClutch, v -> c.blockClutch = v,
						bool("pvptricks.clutch.catch", "pvptricks.tip.clutch.catch", () -> c.clutchCatch, v -> c.clutchCatch = v),
						slider("pvptricks.clutch.minfall", "pvptricks.tip.clutch.minfall", 4, 30, () -> c.clutchMinFall, v -> c.clutchMinFall = v)
								.when(() -> c.clutchCatch),
						bool("pvptricks.clutch.soft", "pvptricks.tip.clutch.soft", () -> c.clutchSoft, v -> c.clutchSoft = v),
						bool("pvptricks.clutch.rotate", "pvptricks.tip.clutch.rotate", () -> c.clutchRotate, v -> c.clutchRotate = v),
						show("pvptricks.tip.show.clutch", () -> c.clutchShow, v -> c.clutchShow = v)),
				module("autototem", "pvptricks.tip.autototem", () -> c.autoTotem, v -> c.autoTotem = v,
						slider("pvptricks.autototem.health", "pvptricks.tip.autototem.health", 1, 20, () -> c.autoTotemHealth, v -> c.autoTotemHealth = v),
						slider("pvptricks.autototem.delay", "pvptricks.tip.autototem.delay", 0, 10, () -> c.autoTotemDelay, v -> c.autoTotemDelay = v)),
				module("antimiss", "pvptricks.tip.antimiss", () -> c.antiMiss, v -> c.antiMiss = v,
						bool("pvptricks.antimiss.weapon", "pvptricks.tip.antimiss.weapon", () -> c.antiMissWeaponOnly, v -> c.antiMissWeaponOnly = v)),
				module("dtap", "pvptricks.tip.dtap", () -> c.doubleTap, v -> c.doubleTap = v,
						show("pvptricks.tip.show.dtap", () -> c.doubleTapShow, v -> c.doubleTapShow = v)),
				module("autocrystal", "pvptricks.tip.autocrystal", () -> c.autoCrystal, v -> c.autoCrystal = v,
						bool("pvptricks.crystal.break", "pvptricks.tip.crystal.break", () -> c.crystalBreak, v -> c.crystalBreak = v),
						bool("pvptricks.crystal.place", "pvptricks.tip.crystal.place", () -> c.crystalPlace, v -> c.crystalPlace = v),
						bool("pvptricks.crystal.obsidian", "pvptricks.tip.crystal.obsidian", () -> c.crystalObsidian, v -> c.crystalObsidian = v),
						bool("pvptricks.crystal.mine", "pvptricks.tip.crystal.mine", () -> c.crystalOnlyMine, v -> c.crystalOnlyMine = v)
								.when(() -> c.crystalBreak),
						slider("pvptricks.crystal.breakdelay", "pvptricks.tip.crystal.breakdelay", 0, 10, () -> c.crystalBreakDelay, v -> c.crystalBreakDelay = v)
								.when(() -> c.crystalBreak),
						slider("pvptricks.crystal.placedelay", "pvptricks.tip.crystal.placedelay", 1, 20, () -> c.crystalPlaceDelay, v -> c.crystalPlaceDelay = v)
								.when(() -> c.crystalPlace || c.crystalObsidian),
						slider("pvptricks.crystal.mindamage", "pvptricks.tip.crystal.mindamage", 1, 20, () -> c.crystalMinDamage, v -> c.crystalMinDamage = v)
								.when(() -> c.crystalPlace || c.crystalObsidian),
						show("pvptricks.tip.show.crystal", () -> c.crystalShow, v -> c.crystalShow = v)
								.when(() -> c.crystalPlace || c.crystalObsidian)),
				module("antiweb", "pvptricks.tip.antiweb", () -> c.antiWeb, v -> c.antiWeb = v,
						slider("pvptricks.antiweb.delay", "pvptricks.tip.antiweb.delay", 0, 20, () -> c.antiWebDelay, v -> c.antiWebDelay = v),
						bool("pvptricks.antiweb.pickup", "pvptricks.tip.antiweb.pickup", () -> c.antiWebPickUp, v -> c.antiWebPickUp = v),
						show("pvptricks.tip.show.mlg", () -> c.antiWebShow, v -> c.antiWebShow = v)),
				module("autoshield", "pvptricks.tip.autoshield", () -> c.autoShield, v -> c.autoShield = v,
						bool("pvptricks.autoshield.mace", "pvptricks.tip.autoshield.mace", () -> c.autoShieldMace, v -> c.autoShieldMace = v),
						bool("pvptricks.autoshield.arrows", "pvptricks.tip.autoshield.arrows", () -> c.autoShieldArrows, v -> c.autoShieldArrows = v),
						bool("pvptricks.autoshield.turn", "pvptricks.tip.autoshield.turn", () -> c.autoShieldTurn, v -> c.autoShieldTurn = v)),
				module("autoarmor", "pvptricks.tip.autoarmor", () -> c.autoArmor, v -> c.autoArmor = v,
						slider("pvptricks.autoarmor.delay", "pvptricks.tip.autoarmor.delay", 0, 20, () -> c.autoArmorDelay, v -> c.autoArmorDelay = v),
						slider("pvptricks.autoarmor.durability", "pvptricks.tip.autoarmor.durability", 0, 50, () -> c.autoArmorDurability, v -> c.autoArmorDurability = v),
						bool("pvptricks.autoarmor.elytra", "pvptricks.tip.autoarmor.elytra", () -> c.autoArmorKeepElytra, v -> c.autoArmorKeepElytra = v)),
				module("refill", "pvptricks.tip.refill", () -> c.autoRefill, v -> c.autoRefill = v,
						slider("pvptricks.refill.threshold", "pvptricks.tip.refill.threshold", 0, 15, () -> c.refillThreshold, v -> c.refillThreshold = v),
						slider("pvptricks.refill.delay", "pvptricks.tip.refill.delay", 1, 20, () -> c.refillDelay, v -> c.refillDelay = v),
						bool("pvptricks.refill.pearls", "pvptricks.tip.refill", () -> c.refillPearls, v -> c.refillPearls = v),
						bool("pvptricks.refill.wind", "pvptricks.tip.refill", () -> c.refillWind, v -> c.refillWind = v),
						bool("pvptricks.refill.gapples", "pvptricks.tip.refill", () -> c.refillGapples, v -> c.refillGapples = v)),
				module("gapple", "pvptricks.tip.gapple", () -> c.autoGapple, v -> c.autoGapple = v,
						slider("pvptricks.gapple.health", "pvptricks.tip.gapple.health", 1, 19, () -> c.autoGappleHealth, v -> c.autoGappleHealth = v),
						slider("pvptricks.gapple.notch", "pvptricks.tip.gapple.notch", 0, 19, () -> c.autoGappleNotch, v -> c.autoGappleNotch = v)));

		panel("move", "pvptricks.page.2", "➹",
				module("autosprint", "pvptricks.tip.autosprint", () -> c.autoSprint, v -> c.autoSprint = v),
				module("autopearl", "pvptricks.tip.autopearl", () -> c.autoPearl, v -> c.autoPearl = v,
						slider("pvptricks.autopearl.health", "pvptricks.tip.autopearl.health", 1, 20, () -> c.autoPearlHealth, v -> c.autoPearlHealth = v),
						show("pvptricks.tip.show.autopearl", () -> c.autoPearlShow, v -> c.autoPearlShow = v)),
				module("bridgeassist", "pvptricks.tip.bridgeassist", () -> c.bridgeAssist, v -> c.bridgeAssist = v,
						slider("pvptricks.aim.strength", "pvptricks.tip.bridgeassist.strength", 1, 100, () -> c.bridgeAssistStrength, v -> c.bridgeAssistStrength = v)),
				module("scaffold", "pvptricks.tip.scaffold", () -> c.scaffold, v -> c.scaffold = v,
						choice("pvptricks.scaffold.mode", "pvptricks.tip.scaffold.mode", () -> c.scaffoldMode, v -> c.scaffoldMode = v,
								Config.ScaffoldMode.values(), Config.ScaffoldMode::label),
						bool("pvptricks.scaffold.blockonly", "pvptricks.tip.scaffold.blockonly", () -> c.scaffoldBlockOnly, v -> c.scaffoldBlockOnly = v)
								.when(() -> c.scaffoldMode == Config.ScaffoldMode.LEGIT),
						bool("pvptricks.scaffold.backonly", "pvptricks.tip.scaffold.backonly", () -> c.scaffoldBackOnly, v -> c.scaffoldBackOnly = v)
								.when(() -> c.scaffoldMode == Config.ScaffoldMode.LEGIT),
						slider("pvptricks.scaffold.sneak", "pvptricks.tip.scaffold.sneak", 1, 8, () -> c.scaffoldSneakTicks, v -> c.scaffoldSneakTicks = v)
								.when(() -> c.scaffoldMode == Config.ScaffoldMode.LEGIT),
						bool("pvptricks.scaffold.rotate", "pvptricks.tip.scaffold.rotate", () -> c.scaffoldRotate, v -> c.scaffoldRotate = v)
								.when(() -> c.scaffoldMode == Config.ScaffoldMode.PLACE)),
				keyModule("wind", "pvptricks.tip.wind.jump",
						bool("pvptricks.wind.jump", "pvptricks.tip.wind.jump", () -> c.windJump, v -> c.windJump = v),
						show("pvptricks.tip.show.wind", () -> c.windShow, v -> c.windShow = v)),
				keyModule("pearl", "pvptricks.tip.pearl.dir",
						new ChoiceSetting<>("pvptricks.kb.direction", "pvptricks.tip.pearl.dir", () -> c.pearlUp, v -> c.pearlUp = v,
								List.of(Boolean.TRUE, Boolean.FALSE),
								up -> Component.translatable(up ? "pvptricks.pearl.dir.up" : "pvptricks.pearl.dir.look")),
						slider("pvptricks.pearl.delay", "pvptricks.tip.pearl.delay", 0, 4, () -> c.pearlDelay, v -> c.pearlDelay = v),
						show("pvptricks.tip.show.pearl", () -> c.pearlShow, v -> c.pearlShow = v)),
				module("bowaim", "pvptricks.tip.bowaim", () -> c.bowAim, v -> c.bowAim = v,
						bool("pvptricks.bowaim.path", "pvptricks.tip.bowaim.path", () -> c.bowAimPath, v -> c.bowAimPath = v)),
				module("pearlpath", "pvptricks.tip.pearlpath", () -> c.pearlPath, v -> c.pearlPath = v),
				keyModule("pearlstrike", "pvptricks.tip.pearlstrike",
						choice("pvptricks.pearlstrike.mode", "pvptricks.tip.pearlstrike.mode", () -> c.pearlStrikeMode, v -> c.pearlStrikeMode = v,
								Config.StrikeMode.values(), Config.StrikeMode::label),
						slider("pvptricks.pearlstrike.lead", "pvptricks.tip.pearlstrike.lead", 0, 6, () -> c.pearlStrikeLead, v -> c.pearlStrikeLead = v)
								.when(() -> c.pearlStrikeMode != Config.StrikeMode.AT),
						show("pvptricks.tip.show.autopearl", () -> c.pearlStrikeShow, v -> c.pearlStrikeShow = v)),
				module("pearlfollow", "pvptricks.tip.pearlfollow", () -> c.pearlFollow, v -> c.pearlFollow = v,
						slider("pvptricks.pearlfollow.range", "pvptricks.tip.pearlfollow.range", 8, 80, () -> c.pearlFollowRange, v -> c.pearlFollowRange = v),
						slider("pvptricks.pearlfollow.error", "pvptricks.tip.pearlfollow.error", 1, 8, () -> c.pearlFollowError, v -> c.pearlFollowError = v),
						slider("pvptricks.pearlfollow.delay", "pvptricks.tip.pearlfollow.delay", 0, 10, () -> c.pearlFollowDelay, v -> c.pearlFollowDelay = v),
						show("pvptricks.tip.show.autopearl", () -> c.pearlFollowShow, v -> c.pearlFollowShow = v)),
				keyModule("elytra", "pvptricks.tip.show.elytra",
						show("pvptricks.tip.show.elytra", () -> c.elytraShow, v -> c.elytraShow = v)),
				keyModule("escape", "pvptricks.tip.escape.delay",
						slider("pvptricks.escape.delay", "pvptricks.tip.escape.delay", 2, 12, () -> c.escapeOpenDelay, v -> c.escapeOpenDelay = v),
						show("pvptricks.tip.show.escape", () -> c.escapeShow, v -> c.escapeShow = v)),
				keyModule("spearmace", "pvptricks.tip.spearmace",
						show("pvptricks.tip.spearmace", () -> c.spearMaceShow, v -> c.spearMaceShow = v)),
				keyModule("backstab", "pvptricks.tip.backstab",
						bool("pvptricks.backstab.reopen", "pvptricks.tip.backstab", () -> c.backstabReopen, v -> c.backstabReopen = v),
						show("pvptricks.tip.show.backstab", () -> c.backstabShow, v -> c.backstabShow = v)));

		panel("render", "pvptricks.cat.render", "◈",
				module("storageesp", "pvptricks.tip.storageesp", () -> c.storageEsp, v -> c.storageEsp = v,
						bool("pvptricks.storageesp.chests", "pvptricks.tip.storageesp", () -> c.storageEspChests, v -> c.storageEspChests = v),
						bool("pvptricks.storageesp.ender", "pvptricks.tip.storageesp", () -> c.storageEspEnder, v -> c.storageEspEnder = v),
						bool("pvptricks.storageesp.shulkers", "pvptricks.tip.storageesp", () -> c.storageEspShulkers, v -> c.storageEspShulkers = v),
						bool("pvptricks.storageesp.barrels", "pvptricks.tip.storageesp", () -> c.storageEspBarrels, v -> c.storageEspBarrels = v),
						bool("pvptricks.storageesp.other", "pvptricks.tip.storageesp.other", () -> c.storageEspOther, v -> c.storageEspOther = v),
						bool("pvptricks.storageesp.fill", "pvptricks.tip.storageesp", () -> c.storageEspFill, v -> c.storageEspFill = v),
						bool("pvptricks.esp.tracers", "pvptricks.tip.esp.tracers", () -> c.storageEspTracers, v -> c.storageEspTracers = v),
						slider("pvptricks.esp.range", "pvptricks.tip.storageesp", 16, 160, () -> c.storageEspRange, v -> c.storageEspRange = v)),
				module("itemesp", "pvptricks.tip.itemesp", () -> c.itemEsp, v -> c.itemEsp = v,
						bool("pvptricks.esp.box", "pvptricks.tip.itemesp", () -> c.itemEspBox, v -> c.itemEspBox = v),
						bool("pvptricks.esp.labels", "pvptricks.tip.itemesp", () -> c.itemEspLabels, v -> c.itemEspLabels = v),
						slider("pvptricks.esp.range", "pvptricks.tip.itemesp", 8, 96, () -> c.itemEspRange, v -> c.itemEspRange = v)),
				module("blockesp", "pvptricks.tip.blockesp", () -> c.blockEsp, v -> c.blockEsp = v,
						bool("pvptricks.blockesp.beds", "pvptricks.tip.blockesp", () -> c.blockEspBeds, v -> c.blockEspBeds = v),
						bool("pvptricks.blockesp.spawners", "pvptricks.tip.blockesp", () -> c.blockEspSpawners, v -> c.blockEspSpawners = v),
						bool("pvptricks.blockesp.debris", "pvptricks.tip.blockesp", () -> c.blockEspDebris, v -> c.blockEspDebris = v),
						bool("pvptricks.blockesp.diamonds", "pvptricks.tip.blockesp", () -> c.blockEspDiamonds, v -> c.blockEspDiamonds = v),
						bool("pvptricks.blockesp.emeralds", "pvptricks.tip.blockesp", () -> c.blockEspEmeralds, v -> c.blockEspEmeralds = v),
						bool("pvptricks.storageesp.fill", "pvptricks.tip.blockesp", () -> c.blockEspFill, v -> c.blockEspFill = v),
						bool("pvptricks.esp.tracers", "pvptricks.tip.esp.tracers", () -> c.blockEspTracers, v -> c.blockEspTracers = v),
						slider("pvptricks.blockesp.range", "pvptricks.tip.blockesp.range", 1, 8, () -> c.blockEspRange, v -> c.blockEspRange = v)),
				module("cosmicsky", "pvptricks.tip.cosmicsky", () -> c.cosmicSky, v -> c.cosmicSky = v,
						slider("pvptricks.fullbright.strength", "pvptricks.tip.cosmicsky", 10, 100, () -> c.cosmicStrength, v -> c.cosmicStrength = v),
						bool("pvptricks.cosmicsky.color", "pvptricks.tip.cosmicsky.color", () -> c.cosmicSkyColor, v -> c.cosmicSkyColor = v),
						bool("pvptricks.cosmicsky.meteors", "pvptricks.tip.cosmicsky.meteors", () -> c.cosmicMeteors, v -> c.cosmicMeteors = v),
						bool("pvptricks.cosmicsky.twinkle", "pvptricks.tip.cosmicsky.twinkle", () -> c.cosmicTwinkle, v -> c.cosmicTwinkle = v),
						bool("pvptricks.cosmicsky.nebulae", "pvptricks.tip.cosmicsky.nebulae", () -> c.cosmicNebulae, v -> c.cosmicNebulae = v),
						bool("pvptricks.cosmicsky.planet", "pvptricks.tip.cosmicsky.planet", () -> c.cosmicPlanet, v -> c.cosmicPlanet = v),
						bool("pvptricks.cosmicsky.aurora", "pvptricks.tip.cosmicsky.aurora", () -> c.cosmicAurora, v -> c.cosmicAurora = v),
						bool("pvptricks.cosmicsky.moon", "pvptricks.tip.cosmicsky.moon", () -> c.cosmicMoon, v -> c.cosmicMoon = v),
						bool("pvptricks.cosmicsky.endhole", "pvptricks.tip.cosmicsky.endhole", () -> c.cosmicEndHole, v -> c.cosmicEndHole = v),
						bool("pvptricks.cosmicsky.hidestars", "pvptricks.tip.cosmicsky.hidestars", () -> c.cosmicHideStars, v -> c.cosmicHideStars = v),
						bool("pvptricks.cosmicsky.day", "pvptricks.tip.cosmicsky.day", () -> c.cosmicDay, v -> c.cosmicDay = v)),
				module("norender", "pvptricks.tip.norender", () -> c.noRender, v -> c.noRender = v,
						bool("pvptricks.norender.fire", "pvptricks.tip.norender", () -> c.noRenderFire, v -> c.noRenderFire = v),
						bool("pvptricks.norender.water", "pvptricks.tip.norender", () -> c.noRenderWater, v -> c.noRenderWater = v),
						bool("pvptricks.norender.pumpkin", "pvptricks.tip.norender", () -> c.noRenderPumpkin, v -> c.noRenderPumpkin = v),
						bool("pvptricks.norender.hurtcam", "pvptricks.tip.norender.hurtcam", () -> c.noRenderHurtcam, v -> c.noRenderHurtcam = v),
						bool("pvptricks.norender.explosions", "pvptricks.tip.norender", () -> c.noRenderExplosions, v -> c.noRenderExplosions = v),
						bool("pvptricks.norender.totem", "pvptricks.tip.norender.totem", () -> c.noRenderTotem, v -> c.noRenderTotem = v)),
				module("fullbright", "pvptricks.tip.fullbright", () -> c.fullbright, v -> c.fullbright = v,
						slider("pvptricks.fullbright.strength", "pvptricks.tip.fullbright", 10, 100, () -> c.fullbrightStrength, v -> c.fullbrightStrength = v)),
				module("hitfx", "pvptricks.tip.hitfx", () -> c.hitFx, v -> c.hitFx = v,
						bool("pvptricks.hitfx.flash", "pvptricks.tip.hitfx.flash", () -> c.hitFxFlash, v -> c.hitFxFlash = v),
						bool("pvptricks.hitfx.numbers", "pvptricks.tip.hitfx.numbers", () -> c.hitFxNumbers, v -> c.hitFxNumbers = v)),
				module("killfx", "pvptricks.tip.killfx", () -> c.killFx, v -> c.killFx = v,
						choice("pvptricks.killfx.style", "pvptricks.tip.killfx.style", () -> c.killFxStyle, v -> c.killFxStyle = v,
								Config.KillStyle.values(), Config.KillStyle::label),
						choice("pvptricks.killfx.text", "pvptricks.tip.killfx.text", () -> c.killFxText, v -> c.killFxText = v,
								Config.KillText.values(), Config.KillText::label),
						slider("pvptricks.killfx.petals", "pvptricks.tip.killfx.petals", 10, 300, () -> c.killFxPetals, v -> c.killFxPetals = v),
						bool("pvptricks.killfx.sound", "pvptricks.tip.killfx.sound", () -> c.killFxSound, v -> c.killFxSound = v),
						action("pvptricks.killfx.preview", "pvptricks.tip.killfx.preview", s -> {
							s.open(null);
							KillFx.preview(net.minecraft.client.Minecraft.getInstance());
						})),
				module("crosshair", "pvptricks.tip.crosshair", () -> c.crosshair, v -> c.crosshair = v,
						slider("pvptricks.crosshair.length", "pvptricks.tip.crosshair", 1, 10, () -> c.crosshairLength, v -> c.crosshairLength = v),
						slider("pvptricks.crosshair.gap", "pvptricks.tip.crosshair", 0, 8, () -> c.crosshairGap, v -> c.crosshairGap = v),
						slider("pvptricks.crosshair.thickness", "pvptricks.tip.crosshair", 1, 3, () -> c.crosshairThickness, v -> c.crosshairThickness = v),
						bool("pvptricks.crosshair.dot", "pvptricks.tip.crosshair", () -> c.crosshairDot, v -> c.crosshairDot = v),
						bool("pvptricks.crosshair.outline", "pvptricks.tip.crosshair", () -> c.crosshairOutline, v -> c.crosshairOutline = v),
						bool("pvptricks.crosshair.cooldown", "pvptricks.tip.crosshair.cooldown", () -> c.crosshairCooldown, v -> c.crosshairCooldown = v)),
				module("zoom", "pvptricks.tip.zoom", () -> c.zoom, v -> c.zoom = v,
						slider("pvptricks.zoom.factor", "pvptricks.tip.zoom.factor", 2, 30, () -> c.zoomFactor, v -> c.zoomFactor = v),
						new ChoiceSetting<>("pvptricks.zoom.key", "pvptricks.tip.zoom.key", () -> c.zoomToggle, v -> c.zoomToggle = v,
								List.of(Boolean.FALSE, Boolean.TRUE),
								t -> Component.translatable(t ? "pvptricks.zoom.key.toggle" : "pvptricks.zoom.key.hold")),
						bool("pvptricks.zoom.anim", "pvptricks.tip.zoom.anim", () -> c.zoomAnim, v -> c.zoomAnim = v),
						new SliderSetting("pvptricks.zoom.animms", "pvptricks.tip.zoom.animms", 0, 1000, () -> c.zoomAnimMs,
								v -> c.zoomAnimMs = Math.round(v / 10f) * 10).when(() -> c.zoomAnim),
						bool("pvptricks.zoom.scroll", "pvptricks.tip.zoom.scroll", () -> c.zoomScroll, v -> c.zoomScroll = v),
						bool("pvptricks.zoom.keep", "pvptricks.tip.zoom.keep", () -> c.zoomKeepScroll, v -> c.zoomKeepScroll = v)
								.when(() -> c.zoomScroll),
						bool("pvptricks.zoom.mouse", "pvptricks.tip.zoom.mouse", () -> c.zoomSlowMouse, v -> c.zoomSlowMouse = v)).needsKey(),
				keyModule("freelook", "pvptricks.tip.freelook",
						choice("pvptricks.freelook.key", "pvptricks.tip.freelook.key", () -> c.freelookKey, v -> c.freelookKey = v,
								Config.LookKey.values(), Config.LookKey::label)),
				keyModule("freecam", "pvptricks.tip.freecam",
						slider("pvptricks.freecam.speed", "pvptricks.tip.freecam", 1, 30, () -> c.freecamSpeed, v -> c.freecamSpeed = v)));

		panel("hud", "pvptricks.hud.header", "▣",
				module("keystrokes", "pvptricks.tip.keystrokes", () -> c.keystrokes, v -> c.keystrokes = v, action("pvptricks.hudedit.open", "pvptricks.tip.hud.move", s -> s.open(new HudEditScreen(s)))),
				module("armorhud", "pvptricks.tip.armorhud", () -> c.armorHud, v -> c.armorHud = v,
						choice("pvptricks.armorhud.mode", "pvptricks.tip.armorhud.mode", () -> c.armorHudMode, v -> c.armorHudMode = v,
								Config.ArmorHudMode.values(), Config.ArmorHudMode::label),
						bool("pvptricks.armorhud.flat", "pvptricks.tip.armorhud.flat", () -> c.armorHudFlat, v -> c.armorHudFlat = v),
						bool("pvptricks.armorhud.hands", "pvptricks.tip.armorhud.hands", () -> c.armorHudHands, v -> c.armorHudHands = v),
						slider("pvptricks.armorhud.warn", "pvptricks.tip.armorhud.warn", 0, 50, () -> c.armorHudWarn, v -> c.armorHudWarn = v),
						action("pvptricks.hudedit.open", "pvptricks.tip.hud.move", s -> s.open(new HudEditScreen(s)))),
				module("targethud", "pvptricks.tip.targethud", () -> c.targetHud, v -> c.targetHud = v,
						action("pvptricks.hudedit.open", "pvptricks.tip.hud.move", s -> s.open(new HudEditScreen(s)))),
				module("cooldowns", "pvptricks.tip.cooldowns", () -> c.cooldownHud, v -> c.cooldownHud = v,
						action("pvptricks.hudedit.open", "pvptricks.tip.hud.move", s -> s.open(new HudEditScreen(s)))),
				module("potions", "pvptricks.tip.potions", () -> c.potionHud, v -> c.potionHud = v,
						bool("pvptricks.potions.hidevanilla", "pvptricks.tip.potions.hidevanilla", () -> c.potionHudHideVanilla, v -> c.potionHudHideVanilla = v),
						action("pvptricks.hudedit.open", "pvptricks.tip.hud.move", s -> s.open(new HudEditScreen(s)))),
				module("inventory", "pvptricks.tip.inventory", () -> c.inventoryHud, v -> c.inventoryHud = v,
						bool("pvptricks.inventory.grid", "pvptricks.tip.inventory", () -> c.inventoryHudGrid, v -> c.inventoryHudGrid = v),
						bool("pvptricks.inventory.summary", "pvptricks.tip.inventory.summary", () -> c.inventoryHudSummary, v -> c.inventoryHudSummary = v),
						action("pvptricks.hudedit.open", "pvptricks.tip.hud.move", s -> s.open(new HudEditScreen(s)))),
				module("coords", "pvptricks.tip.coords", () -> c.coordsHud, v -> c.coordsHud = v,
						bool("pvptricks.coords.nether", "pvptricks.tip.coords", () -> c.coordsHudNether, v -> c.coordsHudNether = v),
						action("pvptricks.hudedit.open", "pvptricks.tip.hud.move", s -> s.open(new HudEditScreen(s)))),
				module("combo", "pvptricks.tip.combo", () -> c.combo, v -> c.combo = v, action("pvptricks.hudedit.open", "pvptricks.tip.hud.move", s -> s.open(new HudEditScreen(s)))));

		panel("parkour", "pvptricks.page.6", "⬈",
				keyModule("e360", "pvptricks.tip.e360.side",
						choice("pvptricks.e360.side", "pvptricks.tip.e360.side", () -> c.e360Side, v -> c.e360Side = v,
								Config.Side.values(), Config.Side::label)),
				module("edge", "pvptricks.tip.edge", () -> c.edgeJump, v -> c.edgeJump = v,
						bool("pvptricks.edge.sprint", "pvptricks.tip.edge.sprint", () -> c.edgeJumpSprintOnly, v -> c.edgeJumpSprintOnly = v)),
				module("jumpcheck", "pvptricks.tip.jumpcheck", () -> c.jumpCheck, v -> c.jumpCheck = v,
						bool("pvptricks.jumpcheck.path", "pvptricks.tip.jumpcheck.path", () -> c.jumpCheckPath, v -> c.jumpCheckPath = v)),
				keyModule("bedpearl", "pvptricks.tip.bedpearl.target",
						choice("pvptricks.bedpearl.target", "pvptricks.tip.bedpearl.target", () -> c.bedPearlTarget, v -> c.bedPearlTarget = v,
								Config.BedTarget.values(), Config.BedTarget::label),
						choice("pvptricks.bedpearl.arc", "pvptricks.tip.bedpearl.arc", () -> c.bedPearlArc, v -> c.bedPearlArc = v,
								Config.PearlArc.values(), Config.PearlArc::label),
						choice("pvptricks.bedpearl.physics", "pvptricks.tip.bedpearl.physics", () -> c.bedPearlPhysics, v -> c.bedPearlPhysics = v,
								Config.PearlPhysics.values(), Config.PearlPhysics::label),
						show("pvptricks.tip.show.bedpearl", () -> c.bedPearlShow, v -> c.bedPearlShow = v)));

		panel("mace", "pvptricks.page.3", "⚒",
				module("automace", "pvptricks.tip.automace", () -> c.autoMace, v -> c.autoMace = v,
						bool("pvptricks.automace.wind", "pvptricks.tip.automace.wind", () -> c.autoMaceWind, v -> c.autoMaceWind = v),
						bool("pvptricks.aim.players", "pvptricks.tip.automace.players", () -> c.autoMacePlayersOnly, v -> c.autoMacePlayersOnly = v),
						show("pvptricks.tip.show.automace", () -> c.autoMaceShow, v -> c.autoMaceShow = v)),
				module("macechest", "pvptricks.tip.macechest", () -> c.maceChest, v -> c.maceChest = v),
				module("macealarm", "pvptricks.tip.macealarm", () -> c.maceAlarm, v -> c.maceAlarm = v,
						bool("pvptricks.macealarm.sound", "pvptricks.tip.macealarm.sound", () -> c.maceAlarmSound, v -> c.maceAlarmSound = v),
						bool("pvptricks.macealarm.any", "pvptricks.tip.macealarm.any", () -> c.maceAlarmAny, v -> c.maceAlarmAny = v)));

		panel("aim", "pvptricks.cat.aim", "◎",
				module("aim", "pvptricks.tip.aim", () -> c.aimAssist, v -> c.aimAssist = v,
						choice("pvptricks.aim.mode", "pvptricks.tip.aim.mode", () -> c.aimMode, v -> c.aimMode = v,
								Config.AimMode.values(), Config.AimMode::label),
						slider("pvptricks.aim.strength", "pvptricks.tip.aim.strength", 1, 100, () -> c.aimStrength, v -> c.aimStrength = v),
						slider("pvptricks.aim.range", "pvptricks.tip.aim.range", 3, 8, () -> c.aimRange, v -> c.aimRange = v),
						slider("pvptricks.aim.fov", "pvptricks.tip.aim.fov", 20, 180, () -> c.aimFov, v -> c.aimFov = v),
						bool("pvptricks.aim.needmouse", "pvptricks.tip.aim.needmouse", () -> c.aimNeedMouse, v -> c.aimNeedMouse = v),
						bool("pvptricks.aim.players", "pvptricks.tip.aim.players", () -> c.aimPlayersOnly, v -> c.aimPlayersOnly = v),
						bool("pvptricks.aim.attacking", "pvptricks.tip.aim.attacking", () -> c.aimOnlyAttacking, v -> c.aimOnlyAttacking = v)),
				module("trigger", "pvptricks.tip.trigger", () -> c.triggerBot, v -> c.triggerBot = v,
						choice("pvptricks.trigger.mode", "pvptricks.tip.trigger.mode", () -> c.triggerMode, v -> c.triggerMode = v,
								Config.TriggerMode.values(), Config.TriggerMode::label),
						slider("pvptricks.trigger.cps", "pvptricks.tip.trigger.cps", 1, 20, () -> c.triggerCps, v -> c.triggerCps = v)
								.when(() -> c.triggerMode == Config.TriggerMode.SPAM),
						new SliderSetting("pvptricks.trigger.spread", "pvptricks.tip.trigger.spread", 0, 50, () -> c.triggerSpread, v -> c.triggerSpread = v) {
							@Override
							Component tip() {
								return Component.translatable(tipKey, Math.round(TriggerBot.interval(c, -1)), Math.round(TriggerBot.interval(c, 1)));
							}
						}.when(() -> c.triggerMode == Config.TriggerMode.SPAM),
						slider("pvptricks.trigger.charge", "pvptricks.tip.trigger.charge", 50, 100, () -> c.triggerCharge, v -> c.triggerCharge = v)
								.when(() -> c.triggerMode == Config.TriggerMode.CHARGED),
						slider("pvptricks.trigger.delay", "pvptricks.tip.trigger.delay", 0, 6, () -> c.triggerDelay, v -> c.triggerDelay = v)
								.when(() -> c.triggerMode == Config.TriggerMode.CHARGED),
						bool("pvptricks.trigger.hold", "pvptricks.tip.trigger.hold", () -> c.triggerHold, v -> c.triggerHold = v),
						bool("pvptricks.aim.players", "pvptricks.tip.trigger.players", () -> c.triggerPlayersOnly, v -> c.triggerPlayersOnly = v),
						bool("pvptricks.antimiss.weapon", "pvptricks.tip.trigger.weapon", () -> c.triggerWeaponOnly, v -> c.triggerWeaponOnly = v)));

		Module friends = new Module("pvptricks.name.friends", "pvptricks.tip.friends", () -> c.friendsOn, v -> c.friendsOn = v,
				bool("pvptricks.friends.block", "pvptricks.tip.friends.block", () -> c.friendsBlockHits, v -> c.friendsBlockHits = v),
				bool("pvptricks.friends.tag", "pvptricks.tip.friends.tag", () -> c.friendsTag, v -> c.friendsTag = v),
				new ActionSetting("pvptricks.friends.open", "pvptricks.tip.friends.open", s -> s.open(new FriendsScreen(s))) {
					@Override
					Component label() {
						return Component.translatable(labelKey, PvpTricksMod.config.friends.size());
					}
				});
		KeyMapping friendKey = HudPanels.keyFor("pvptricks.bind.friend");
		if (friendKey != null) friends.settings.add(new BindSetting(friendKey));
		panel("players", "pvptricks.page.7", "☺",
				module("esp", "pvptricks.tip.esp", () -> c.esp, v -> c.esp = v,
						bool("pvptricks.esp.box", "pvptricks.tip.esp.box", () -> c.espBox, v -> c.espBox = v),
						bool("pvptricks.esp.glow", "pvptricks.tip.esp.glow", () -> c.espGlow, v -> c.espGlow = v),
						bool("pvptricks.esp.tracers", "pvptricks.tip.esp.tracers", () -> c.espTracers, v -> c.espTracers = v),
						bool("pvptricks.esp.labels", "pvptricks.tip.esp.labels", () -> c.espLabels, v -> c.espLabels = v),
						choice("pvptricks.esp.color", "pvptricks.tip.esp.color", () -> c.espColor, v -> c.espColor = v,
								Config.EspColor.values(), Config.EspColor::label),
						slider("pvptricks.esp.range", "pvptricks.tip.esp.range", 8, 256, () -> c.espRange, v -> c.espRange = v)),
				friends,
				module("health", "pvptricks.tip.health", () -> c.healthTags, v -> c.healthTags = v));

		Module gui = new Module("pvptricks.gui.module", "pvptricks.tip.gui.module", null, null,
				choice("pvptricks.gui.accent", "pvptricks.tip.gui.accent", () -> c.guiAccent, v -> c.guiAccent = v,
						Config.GuiAccent.values(), Config.GuiAccent::label),
				bool("pvptricks.gui.cosmic", "pvptricks.tip.gui.cosmic", () -> c.guiCosmicBackground, v -> c.guiCosmicBackground = v),
				bool("pvptricks.gui.blur", "pvptricks.tip.gui.blur", () -> c.guiBlur, v -> c.guiBlur = v),
				bool("pvptricks.gui.menucosmic", "pvptricks.tip.gui.menucosmic", () -> c.menuCosmic, v -> c.menuCosmic = v),
				new SliderSetting("pvptricks.gui.scale", "pvptricks.tip.gui.scale", 50, 150, () -> c.guiScale,
						v -> c.guiScale = Math.round(v / 10f) * 10),
				action("pvptricks.gui.reset", "pvptricks.tip.gui.reset", ClickGuiScreen::resetLayout),
				action("pvptricks.gui.classic", "pvptricks.tip.gui.classic", s -> s.open(new SettingsScreen(s))));
		KeyMapping guiKey = HudPanels.keyFor("pvptricks.bind.gui");
		if (guiKey != null) gui.settings.add(new BindSetting(guiKey));
		Module hud = new Module("pvptricks.hud.header", "pvptricks.tip.hud.status", null, null,
				bool("pvptricks.hud.panel.status", "pvptricks.tip.hud.status", () -> c.hudShowStatus, v -> c.hudShowStatus = v),
				bool("pvptricks.hud.panel.binds", "pvptricks.tip.hud.binds", () -> c.hudShowBinds, v -> c.hudShowBinds = v),
				action("pvptricks.hudedit.open", "pvptricks.tip.hud.move", s -> s.open(new HudEditScreen(s))));
		Module watermark = new Module("pvptricks.gui.watermark", "pvptricks.tip.gui.watermark", () -> c.watermark, v -> c.watermark = v,
				bool("pvptricks.gui.watermark.version", "pvptricks.tip.gui.watermark", () -> c.watermarkVersion, v -> c.watermarkVersion = v),
				bool("pvptricks.gui.watermark.fps", "pvptricks.tip.gui.watermark", () -> c.watermarkFps, v -> c.watermarkFps = v),
				bool("pvptricks.gui.watermark.ping", "pvptricks.tip.gui.watermark", () -> c.watermarkPing, v -> c.watermarkPing = v),
				bool("pvptricks.gui.watermark.server", "pvptricks.tip.gui.watermark", () -> c.watermarkServer, v -> c.watermarkServer = v),
				action("pvptricks.hudedit.open", "pvptricks.tip.hud.move", s -> s.open(new HudEditScreen(s))));
		// Bez włącznika tutaj: włączyć można dopiero z wpisanym adresem, a tego pilnuje ekran proxy.
		Module proxy = new Module("pvptricks.name.proxy", "pvptricks.tip.proxy", null, null,
				action("pvptricks.proxy.open", "pvptricks.tip.proxy", s -> s.open(new ProxyScreen(s))));
		Module chatLog = module("chatlog", "pvptricks.tip.chatlog", () -> c.chatLog, v -> c.chatLog = v,
				new ActionSetting("pvptricks.chatlog.folder", "pvptricks.tip.chatlog.folder", s -> s.open(new ChatLogScreen(s))) {
					@Override
					Component label() {
						return Component.translatable(labelKey, PvpTricksMod.config.chatLogFolder.isEmpty() ? "chat" : PvpTricksMod.config.chatLogFolder);
					}
				});
		if (!Flavor.COSMIC) {
			for (Panel p : panels) p.modules.removeIf(m -> m.nameKey.equals("pvptricks.name.cosmicsky"));
			gui.settings.removeIf(s -> s.labelKey.equals("pvptricks.gui.cosmic") || s.labelKey.equals("pvptricks.gui.menucosmic"));
		}
		panels.add(new Panel("client", Component.translatable("pvptricks.cat.client"), "✦", new ArrayList<>(List.of(gui, watermark, hud, proxy, chatLog))));
	}

	// ------------------------------------------------------------------ układ

	private float scale() {
		return cfg.guiScale / 100f;
	}

	private int virtualWidth() {
		return Math.round(width / scale());
	}

	private int virtualHeight() {
		return Math.round(height / scale());
	}

	@Override
	protected void init() {
		int w = 170;
		search = new EditBox(font, width / 2 - w / 2 + 6, height - 19, w - 12, 10, Component.translatable("pvptricks.gui.search"));
		search.setBordered(false);
		search.setMaxLength(32);
		search.setHint(Component.translatable("pvptricks.gui.search").withColor(DIM));
		search.setValue(typed);
		search.setResponder(text -> {
			typed = text;
			query = Aliases.fold(text);
		});
		addWidget(search);
		setInitialFocus(search);
		if (!laidOut) {
			layout();
			laidOut = true;
		}
		clampPanels();
	}

	/** Domyślny układ: kolumny, w każdej panele jeden pod drugim (tak, żeby żaden na siebie nie nachodził). */
	private static final String[][] DEFAULT_COLUMNS = {
			{"click", "players"}, {"auto"}, {"move"}, {"parkour", "client", "aim"}, {"mace", "hud"}, {"render"}};
	private static final int GAP = 2;

	private static int closedHeight(Panel p) {
		return HEADER_H + (p.collapsed ? 0 : p.modules.size() * MODULE_H + 3);
	}

	/**
	 * Panele z zapisanym miejscem tam, reszta według domyślnych kolumn, a gdy ekran jest za wąski,
	 * zawsze do najkrótszej kolumny. Na końcu panel nachodzący na inny zjeżdża pod niego.
	 */
	private void layout() {
		int cols = Math.max(1, (virtualWidth() + GAP) / (PANEL_W + GAP));
		boolean useDefault = cols >= DEFAULT_COLUMNS.length;
		int[] bottom = new int[cols];
		List<Panel> placed = new ArrayList<>();
		List<Panel> fresh = new ArrayList<>();
		for (Panel p : panels) {
			Config.PanelPos pos = cfg.guiPanels.get(p.id);
			if (pos == null) {
				fresh.add(p);
				continue;
			}
			p.x = pos.x;
			p.y = pos.y;
			p.collapsed = pos.collapsed;
			p.expand = p.collapsed ? 0f : 1f;
			placed.add(p);
		}
		for (Panel p : placed) {
			int col = Math.min(cols - 1, Math.max(0, p.x / (PANEL_W + GAP)));
			bottom[col] = Math.max(bottom[col], p.y + closedHeight(p) + GAP);
		}
		for (Panel p : fresh) {
			int col = -1;
			if (useDefault) {
				for (int i = 0; i < DEFAULT_COLUMNS.length && col < 0; i++) {
					if (List.of(DEFAULT_COLUMNS[i]).contains(p.id)) col = i;
				}
			}
			if (col < 0) {
				col = 0;
				for (int i = 1; i < cols; i++) if (bottom[i] < bottom[col]) col = i;
			}
			p.x = col * (PANEL_W + GAP);
			p.y = bottom[col];
			bottom[col] += closedHeight(p) + GAP;
			placed.add(p);
		}
		resolveOverlaps();
	}

	/** Panel, który zachodzi na inny (np. bo przybyło w nim modułów), zjeżdża pod niego. */
	private void resolveOverlaps() {
		List<Panel> sorted = new ArrayList<>(panels);
		sorted.sort(java.util.Comparator.comparingInt((Panel p) -> p.y).thenComparingInt(p -> p.x));
		for (int i = 0; i < sorted.size(); i++) {
			Panel p = sorted.get(i);
			boolean moved = true;
			while (moved) {
				moved = false;
				for (int j = 0; j < i; j++) {
					Panel q = sorted.get(j);
					boolean xs = p.x < q.x + PANEL_W && q.x < p.x + PANEL_W;
					boolean ys = p.y < q.y + closedHeight(q) && q.y < p.y + closedHeight(p);
					if (xs && ys) {
						p.y = q.y + closedHeight(q) + GAP;
						moved = true;
					}
				}
			}
		}
	}

	private void resetLayout() {
		cfg.guiPanels.clear();
		for (Panel p : panels) {
			p.collapsed = false;
			p.expand = 1f;
		}
		layout();
	}

	private void clampPanels() {
		for (Panel p : panels) {
			p.x = Mth.clamp(p.x, 0, Math.max(0, virtualWidth() - PANEL_W));
			p.y = Mth.clamp(p.y, 0, Math.max(0, virtualHeight() - HEADER_H));
		}
	}

	private void savePositions() {
		for (Panel p : panels) {
			Config.PanelPos pos = new Config.PanelPos();
			pos.x = p.x;
			pos.y = p.y;
			pos.collapsed = p.collapsed;
			cfg.guiPanels.put(p.id, pos);
		}
	}

	private boolean matches(Module m) {
		if (query.isEmpty()) return true;
		if (Aliases.matches(m.nameKey, Component.translatable(m.nameKey).getString(), query)) return true;
		for (Setting s : m.settings) {
			if (Aliases.fold(s.label().getString()).contains(query)) return true;
		}
		return false;
	}

	/** Moduł widziany z komend: przełącznik (null, gdy działa tylko pod klawiszem) i to, czy klawisz go włącza. */
	public record Entry(String nameKey, BooleanSupplier on, Consumer<Boolean> set, boolean needsKey, List<Setting> settings) {
	}

	private static List<Entry> entries;

	/** Te same moduły co w menu, bez otwierania go. */
	public static List<Entry> entries() {
		if (entries == null) {
			List<Entry> list = new ArrayList<>();
			for (Panel p : new ClickGuiScreen(null).panels) {
				for (Module m : p.modules) {
					list.add(new Entry(m.nameKey, m.on, m.set, m.needsKey, m.settings.stream().filter(s -> !s.values().isEmpty()).toList()));
				}
			}
			entries = List.copyOf(list);
		}
		return entries;
	}

	private static int settingsHeight(Module m) {
		int h = 4;
		for (Setting s : m.settings) {
			if (s.visible.getAsBoolean()) h += s.height();
		}
		return h;
	}

	// ------------------------------------------------------------------ rysowanie

	@Override
	public void extractBackground(GuiGraphicsExtractor context, int mouseX, int mouseY, float delta) {
		if (Flavor.guiBackdrop(context, width, height)) return;
		if (cfg.guiBlur) {
			super.extractBackground(context, mouseX, mouseY, delta);
		} else {
			context.fill(0, 0, width, height, 0x70000000);
		}
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor context, int mouseX, int mouseY, float delta) {
		long now = Util.getMillis();
		float dt = Mth.clamp((now - lastFrame) / 1000f, 0f, 0.1f);
		lastFrame = now;
		openAnim = approach(openAnim, 1f, dt * 4.5f);

		super.extractRenderState(context, mouseX, mouseY, delta);

		float s = scale();
		double vx = mouseX / s;
		double vy = mouseY / s;
		Panel hot = null;
		for (Panel p : panels) {
			if (vx >= p.x && vx < p.x + PANEL_W && vy >= p.y && vy < p.y + p.h) hot = p;
		}
		if (dragging != null) hot = dragging;

		hits.clear();
		hoverTip = null;
		int slide = Math.round((1f - easeOut(openAnim)) * -30f);
		context.pose().pushMatrix();
		context.pose().scale(s, s);
		for (Panel p : panels) drawPanel(context, p, p == hot, vx, vy, slide, dt);
		context.pose().popMatrix();

		drawFooter(context, mouseX, mouseY, delta);
	}

	private void drawPanel(GuiGraphicsExtractor c, Panel p, boolean hot, double mx, double my, int slide, float dt) {
		p.expand = approach(p.expand, p.collapsed ? 0f : 1f, dt * 7f);
		float expand = easeInOut(p.expand);
		int x = p.x;
		int y = p.y + slide;

		List<Module> mods = new ArrayList<>();
		int content = 0;
		for (Module m : p.modules) {
			m.openAnim = approach(m.openAnim, m.open ? 1f : 0f, dt * 7f);
			if (!matches(m)) continue;
			mods.add(m);
			content += MODULE_H + Math.round(settingsHeight(m) * easeInOut(m.openAnim));
		}
		int body = Math.round(content * expand);
		int total = HEADER_H + body + (body > 0 ? 3 : 0);
		p.h = total;

		// cień i tło
		round2(c, x - 1, y - 1, PANEL_W + 2, total + 2, 0x50000000);
		round2(c, x, y, PANEL_W, total, PANEL_BG);
		hits.add(new Hit(x, y, PANEL_W, total, p, null, null, false));

		// nagłówek: gradient akcentu
		int a1 = accent(0);
		int a2 = accent(PANEL_W);
		hGradient(c, x + 2, y, x + PANEL_W - 2, y + HEADER_H, 0, 0xFF);
		c.fill(x + 1, y + 1, x + 2, y + HEADER_H, a1);
		c.fill(x, y + 2, x + 1, y + HEADER_H, a1);
		c.fill(x + PANEL_W - 2, y + 1, x + PANEL_W - 1, y + HEADER_H, a2);
		c.fill(x + PANEL_W - 1, y + 2, x + PANEL_W, y + HEADER_H, a2);
		c.fillGradient(x, y + HEADER_H / 2, x + PANEL_W, y + HEADER_H, 0x00000000, 0x30000000);
		c.text(font, p.icon, x + 5, y + 5, 0xFFFFFFFF);
		int tw = font.width(p.title);
		c.text(font, p.title, x + (PANEL_W - tw) / 2, y + 5, 0xFFFFFFFF);
		long on = p.modules.stream().filter(Module::enabled).count();
		String count = on > 0 ? String.valueOf(on) : (p.collapsed ? "+" : "");
		c.text(font, count, x + PANEL_W - 5 - font.width(count), y + 5, 0xDDFFFFFF);
		hits.add(new Hit(x, y, PANEL_W, HEADER_H, p, null, null, true));
		if (hot && my >= y && my < y + HEADER_H) hoverTip = Component.translatable("pvptricks.tip.gui.panel");

		int limit = y + HEADER_H + body;
		int cy = y + HEADER_H + 1;
		for (Module m : mods) {
			if (cy + MODULE_H > limit + 1) break;
			boolean hover = hot && dragging == null && mx >= x && mx < x + PANEL_W && my >= cy && my < cy + MODULE_H;
			drawModule(c, m, x, cy, hover, dt);
			hits.add(new Hit(x, cy, PANEL_W, MODULE_H, p, m, null, false));
			if (hover) hoverTip = Component.translatable(m.tipKey);
			cy += MODULE_H;

			int sh = Math.round(settingsHeight(m) * easeInOut(m.openAnim));
			if (sh <= 0) continue;
			int bottom = Math.min(cy + sh, limit);
			c.fill(x + 2, cy, x + PANEL_W - 2, bottom, SETTINGS_BG);
			if (bottom > cy) hGradient(c, x + 2, cy, x + 3, bottom, 0, 0xFF);
			int sy = cy + 2;
			for (Setting s : m.settings) {
				if (!s.visible.getAsBoolean()) continue;
				if (sy + s.height() > cy + sh || sy + s.height() > limit) break;
				int sx = x + 7;
				int sw = PANEL_W - 12;
				boolean sHover = hot && dragging == null && mx >= x + 2 && mx < x + PANEL_W - 2 && my >= sy && my < sy + s.height();
				s.draw(this, c, sx, sy, sw, sHover || slider != null && slider.setting() == s, dt);
				hits.add(new Hit(x + 2, sy, PANEL_W - 4, s.height(), p, m, s, false));
				if (sHover) hoverTip = s.tip();
				sy += s.height();
			}
			cy += sh;
		}
	}

	private void drawModule(GuiGraphicsExtractor c, Module m, int x, int y, boolean hover, float dt) {
		m.onAnim = approach(m.onAnim, m.enabled() ? 1f : 0f, dt * 8f);
		m.hoverAnim = approach(m.hoverAnim, hover ? 1f : 0f, dt * 10f);
		int rx = x + 2;
		int rw = PANEL_W - 4;
		if (m.onAnim > 0.01f) hGradient(c, rx, y, rx + rw, y + MODULE_H - 1, 0, Math.round(0xD0 * m.onAnim));
		if (m.hoverAnim > 0.01f) c.fill(rx, y, rx + rw, y + MODULE_H - 1, ARGB.color(Math.round(0x22 * m.hoverAnim), 0xFFFFFF));

		int color = ARGB.srgbLerp(m.onAnim, m.on == null ? TEXT : TEXT_OFF, 0xFFFFFFFF);
		int nx = rx + 4 + Math.round(m.hoverAnim * 2);
		String right = "";
		if (listening != null && listening == m.key) {
			right = "...";
		} else if (m.key != null && !m.key.isUnbound() && (hover || m.on == null)) {
			right = m.key.getTranslatedKeyMessage().getString();
		}
		right = font.plainSubstrByWidth(right, 40);
		int rwText = font.width(right);
		label(c, Component.translatable(m.nameKey), nx, y + 3, rw - (nx - rx) - rwText - 8, color);
		if (!right.isEmpty()) {
			c.text(font, right, rx + rw - 4 - rwText, y + 3, m.onAnim > 0.5f ? 0xCCFFFFFF : DIM);
		}
		// kropki: ma ustawienia, obracają się w kreskę po rozwinięciu
		if (m.settings.size() > 0 && rwText == 0) {
			int dx = rx + rw - 6;
			int dy = y + MODULE_H / 2 - 1;
			int dot = m.onAnim > 0.5f ? 0xCCFFFFFF : DIM;
			if (m.openAnim > 0.5f) {
				c.fill(dx - 3, dy, dx + 2, dy + 1, dot);
			} else {
				c.fill(dx - 3, dy, dx - 2, dy + 1, dot);
				c.fill(dx - 1, dy, dx, dy + 1, dot);
				c.fill(dx + 1, dy, dx + 2, dy + 1, dot);
			}
		}
	}

	private void drawFooter(GuiGraphicsExtractor c, int mouseX, int mouseY, float delta) {
		drawLogo(c);
		int w = 170;
		int bx = width / 2 - w / 2;
		int by = height - 23;
		round2(c, bx - 1, by - 1, w + 2, 18, ARGB.color(0xFF, accent(0)));
		round2(c, bx, by, w, 16, 0xF0111116);
		search.extractRenderState(c, mouseX, mouseY, delta);

		Component tip = listening != null && takenBy != null
				? Component.translatable("pvptricks.gui.bind.taken", takenCode.getDisplayName(), Component.translatable(takenBy.getName()))
				: listening != null ? Component.translatable("pvptricks.gui.bind.hint") : hoverTip != null ? hoverTip : Component.translatable("pvptricks.gui.hint");
		int maxW = Math.min(width - 20, 400);
		List<FormattedCharSequence> lines = font.split(tip, maxW);
		if (lines.size() > 5) lines = lines.subList(0, 5);
		int lw = 0;
		for (FormattedCharSequence line : lines) lw = Math.max(lw, font.width(line));
		int h = lines.size() * 10 + 6;
		int tx = width / 2 - lw / 2;
		int ty = by - 5 - h;
		round2(c, tx - 5, ty, lw + 10, h, 0xD0111116);
		for (int i = 0; i < lines.size(); i++) {
			c.text(font, lines.get(i), tx, ty + 4 + i * 10, listening != null && takenBy != null ? WARN : hoverTip != null || listening != null ? TEXT : TEXT_OFF);
		}
	}

	/** Logo w lewym dolnym rogu: drgające S, "Shake" w dwukrotnej wielkości i "Client" z wersją pod spodem. */
	private void drawLogo(GuiGraphicsExtractor c) {
		int x = 8;
		int y = height - 31;
		Theme.logo(c, x, y + 4, 3, true);
		int tx = x + Theme.LOGO_W * 3 + 7;
		c.pose().pushMatrix();
		c.pose().translate(tx, y);
		c.pose().scale(2f, 2f);
		Theme.gradientText(c, font, Theme.NAME, 0, 0, 0);
		c.pose().popMatrix();
		c.text(font, Theme.SUFFIX, tx + 1, y + 19, TEXT);
		c.text(font, "v" + Theme.VERSION, tx + 3 + font.width(Theme.SUFFIX), y + 19, DIM);
	}

	private void label(GuiGraphicsExtractor c, Component text, int x, int y, int maxW, int color) {
		String s = text.getString();
		if (font.width(s) > maxW) s = font.plainSubstrByWidth(s, Math.max(0, maxW - font.width("..."))) + "...";
		c.text(font, s, x, y, color);
	}

	private int accent(int offset) {
		return Theme.accent(offset);
	}

	private void hGradient(GuiGraphicsExtractor c, int x1, int y1, int x2, int y2, int offset, int alpha) {
		Theme.hGradient(c, x1, y1, x2, y2, offset, alpha);
	}

	private static void round2(GuiGraphicsExtractor c, int x, int y, int w, int h, int color) {
		Theme.round2(c, x, y, w, h, color);
	}

	private static void round1(GuiGraphicsExtractor c, int x, int y, int w, int h, int color) {
		Theme.round1(c, x, y, w, h, color);
	}

	private static float approach(float value, float target, float step) {
		return value < target ? Math.min(target, value + step) : Math.max(target, value - step);
	}

	private static float easeOut(float t) {
		float u = 1f - t;
		return 1f - u * u * u;
	}

	private static float easeInOut(float t) {
		return t < 0.5f ? 4f * t * t * t : 1f - (float) Math.pow(-2f * t + 2f, 3) / 2f;
	}

	// ------------------------------------------------------------------ wejście

	@Override
	public boolean mouseClicked(MouseButtonEvent click, boolean doubled) {
		int button = click.button();
		if (listening != null) {
			if (button != InputConstants.MOUSE_BUTTON_LEFT && button != InputConstants.MOUSE_BUTTON_RIGHT) tryBind(InputConstants.Type.MOUSE.getOrCreate(button));
			else listening = null;
			return true;
		}
		if (search.isMouseOver(click.x(), click.y()) || click.y() >= height - 24 && Math.abs(click.x() - width / 2.0) < 85) {
			return super.mouseClicked(click, doubled);
		}
		double vx = click.x() / scale();
		double vy = click.y() / scale();
		for (int i = hits.size() - 1; i >= 0; i--) {
			Hit hit = hits.get(i);
			if (!hit.contains(vx, vy)) continue;
			toFront(hit.panel());
			if (hit.header()) {
				if (button == InputConstants.MOUSE_BUTTON_LEFT) {
					dragging = hit.panel();
					grabX = vx - hit.panel().x;
					grabY = vy - hit.panel().y;
				} else if (button == InputConstants.MOUSE_BUTTON_RIGHT) {
					hit.panel().collapsed = !hit.panel().collapsed;
				}
			} else if (hit.setting() != null) {
				hit.setting().click(this, button, vx, hit);
			} else if (hit.module() != null) {
				moduleClick(hit.module(), button);
			}
			return true;
		}
		boolean handled = super.mouseClicked(click, doubled);
		setFocused(search);
		return handled;
	}

	private void moduleClick(Module m, int button) {
		if (button == InputConstants.MOUSE_BUTTON_LEFT) {
			if (m.on != null) {
				m.set.accept(!m.enabled());
				if (m.needsKey && m.enabled() && m.key != null && m.key.isUnbound()) listen(m.key);
			} else {
				m.open = !m.open;
			}
		} else if (button == InputConstants.MOUSE_BUTTON_RIGHT) {
			if (!m.settings.isEmpty()) m.open = !m.open;
		} else if (button == InputConstants.MOUSE_BUTTON_MIDDLE && m.key != null) {
			listen(m.key);
		}
	}

	private void toFront(Panel p) {
		if (panels.getLast() != p) {
			panels.remove(p);
			panels.add(p);
		}
	}

	@Override
	public boolean mouseDragged(MouseButtonEvent click, double offsetX, double offsetY) {
		double vx = click.x() / scale();
		double vy = click.y() / scale();
		if (dragging != null) {
			dragging.x = (int) Math.round(vx - grabX);
			dragging.y = (int) Math.round(vy - grabY);
			// przyciąganie do krawędzi ekranu
			if (Math.abs(dragging.x) < 4) dragging.x = 0;
			if (Math.abs(dragging.x + PANEL_W - virtualWidth()) < 4) dragging.x = virtualWidth() - PANEL_W;
			if (Math.abs(dragging.y) < 4) dragging.y = 0;
			return true;
		}
		if (slider != null && slider.setting() instanceof SliderSetting s) {
			s.drag(vx, slider);
			return true;
		}
		return super.mouseDragged(click, offsetX, offsetY);
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent click) {
		if (dragging != null || slider != null) {
			dragging = null;
			slider = null;
			clampPanels();
			return true;
		}
		return super.mouseReleased(click);
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
		if (verticalAmount == 0) return false;
		int dy = (int) Math.round(verticalAmount * 16);
		for (Panel p : panels) p.y += dy;
		return true;
	}

	@Override
	public boolean keyPressed(KeyEvent input) {
		if (listening != null) {
			// Przytrzymany klawisz powtarza się sam i potwierdziłby zajęty bind bez pytania.
			if (bindKeyHeld) return true;
			bindKeyHeld = true;
			int key = input.key();
			if (key == InputConstants.KEY_ESCAPE) {
				listening = null;
			} else if (key == InputConstants.KEY_BACKSPACE || key == InputConstants.KEY_DELETE) {
				rebind(listening, InputConstants.UNKNOWN);
			} else {
				tryBind(InputConstants.getKey(input));
			}
			return true;
		}
		if (input.key() == InputConstants.KEY_ESCAPE && !typed.isEmpty()) {
			search.setValue("");
			return true;
		}
		return super.keyPressed(input);
	}

	@Override
	public boolean keyReleased(KeyEvent input) {
		bindKeyHeld = false;
		return super.keyReleased(input);
	}

	@Override
	public boolean charTyped(CharacterEvent input) {
		return bindKeyHeld || super.charTyped(input);
	}

	private void listen(KeyMapping key) {
		listening = key;
		takenCode = null;
		takenBy = null;
	}

	/** Zajęty klawisz tylko pokazuje, czyj jest; ustawia go dopiero drugie wciśnięcie. */
	private void tryBind(InputConstants.Key code) {
		KeyMapping other = KeyNames.takenBy(listening, code);
		if (other == null || code.equals(takenCode)) {
			rebind(listening, code);
			return;
		}
		takenCode = code;
		takenBy = other;
	}

	private void rebind(KeyMapping key, InputConstants.Key code) {
		key.setKey(code);
		KeyMapping.resetMapping();
		if (minecraft != null) minecraft.options.save();
		if (!key.isUnbound()) {
			for (Panel p : panels) {
				for (Module m : p.modules) {
					if (m.needsKey && m.key == key) m.set.accept(true);
				}
			}
		}
		listening = null;
	}

	private void open(Screen screen) {
		savePositions();
		cfg.save();
		if (minecraft != null) minecraft.gui.setScreen(screen);
	}

	@Override
	public void onClose() {
		savePositions();
		cfg.save();
		if (minecraft != null) minecraft.gui.setScreen(parent);
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	/** Dla testu: środek wiersza modułu w pikselach GUI (po ostatniej klatce) albo null. */
	public double[] moduleCenter(String nameKey) {
		for (Hit hit : hits) {
			if (hit.module() != null && hit.setting() == null && hit.module().nameKey.equals(nameKey)) {
				return new double[] {(hit.x() + hit.w() / 2.0) * scale(), (hit.y() + hit.h() / 2.0) * scale()};
			}
		}
		return null;
	}
}
