package pl.vsake.pvptricks;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.text.MutableText;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Identifier;
import org.lwjgl.glfw.GLFW;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.List;

public class PvpTricksMod implements ClientModInitializer {
	public static final Logger LOGGER = LoggerFactory.getLogger("pvptricks");
	public static Config config;

	/** Techniki uzbrojone na jedno następne uderzenie (tryb "na stałe" siedzi w configu). */
	public static boolean kbArmed;
	public static boolean swapArmed;
	public static boolean lungeArmed;
	public static boolean ldirArmed;

	private enum Technique { KB, SWAP, LUNGE, LDIR }

	private enum Toggle { TICK, SHIELD, CART, CRIT, AXE, STUN, MLG, DTAP, AIM, AUTOMACE, EDGE, JUMPCHECK, ESP,
		AUTOSPRINT, SCAFFOLD, STORAGEESP, ITEMESP, ANTIMISS, FULLBRIGHT, BLOCKESP, AUTOTOTEM, NORENDER }

	@Override
	public void onInitializeClient() {
		config = Config.load();
		Friends.reload();

		KeyBinding.Category category = KeyBinding.Category.create(Identifier.of("pvptricks", "main"));
		KeyBinding guiKey = key("gui", GLFW.GLFW_KEY_RIGHT_SHIFT, category);
		KeyBinding kbKey = key("kb_displacement", GLFW.GLFW_MOUSE_BUTTON_5, category);
		KeyBinding swapKey = key("attribute_swap", GLFW.GLFW_KEY_V, category);
		KeyBinding lungeKey = key("lunge_swap", GLFW.GLFW_KEY_R, category);
		KeyBinding tickKey = key("tick_sync", GLFW.GLFW_KEY_J, category);
		KeyBinding shieldKey = key("shield_timing", GLFW.GLFW_KEY_APOSTROPHE, category);
		KeyBinding cartKey = key("cart_bow", GLFW.GLFW_KEY_LEFT_BRACKET, category);
		KeyBinding ldirKey = key("lunge_displacement", GLFW.GLFW_KEY_Z, category);
		KeyBinding critKey = key("crit_timing", GLFW.GLFW_KEY_H, category);
		KeyBinding axeKey = key("axe_swap", GLFW.GLFW_KEY_U, category);
		KeyBinding stunKey = key("stun_slam", GLFW.GLFW_KEY_RIGHT_BRACKET, category);
		KeyBinding e360Key = key("easy_360", GLFW.GLFW_KEY_PERIOD, category);
		KeyBinding windKey = key("wind_jump", GLFW.GLFW_MOUSE_BUTTON_4, category);
		KeyBinding pearlKey = key("wind_pearl", GLFW.GLFW_KEY_O, category);
		KeyBinding elytraKey = key("elytra_swap", GLFW.GLFW_KEY_COMMA, category);
		KeyBinding mlgKey = key("mlg", GLFW.GLFW_KEY_BACKSLASH, category);
		KeyBinding escapeKey = key("elytra_escape", GLFW.GLFW_KEY_LEFT_ALT, category);
		KeyBinding spearMaceKey = key("spear_mace", GLFW.GLFW_KEY_GRAVE_ACCENT, category);
		KeyBinding backstabKey = key("elytra_backstab", GLFW.GLFW_KEY_RIGHT_ALT, category);
		KeyBinding doubleTapKey = key("double_tap", GLFW.GLFW_KEY_EQUAL, category);
		KeyBinding aimKey = key("aim_assist", GLFW.GLFW_KEY_RIGHT_CONTROL, category);
		KeyBinding autoMaceKey = key("auto_mace", GLFW.GLFW_KEY_0, category);
		KeyBinding edgeKey = key("edge_jump", GLFW.GLFW_KEY_F7, category);
		KeyBinding jumpCheckKey = key("jump_check", GLFW.GLFW_KEY_F8, category);
		KeyBinding bedPearlKey = key("bed_pearl", GLFW.GLFW_KEY_HOME, category);
		KeyBinding espKey = key("esp", GLFW.GLFW_KEY_KP_9, category);
		KeyBinding friendKey = key("friend", GLFW.GLFW_KEY_KP_5, category);
		// Nowe moduły bez domyślnego klawisza: bind ustawia się w ClickGUI (ŚPM), żeby nic nie kolidowało.
		KeyBinding autoSprintKey = key("auto_sprint", GLFW.GLFW_KEY_UNKNOWN, category);
		KeyBinding scaffoldKey = key("scaffold", GLFW.GLFW_KEY_UNKNOWN, category);
		KeyBinding freecamKey = key("freecam", GLFW.GLFW_KEY_UNKNOWN, category);
		KeyBinding storageEspKey = key("storage_esp", GLFW.GLFW_KEY_UNKNOWN, category);
		KeyBinding itemEspKey = key("item_esp", GLFW.GLFW_KEY_UNKNOWN, category);
		KeyBinding antiMissKey = key("anti_miss", GLFW.GLFW_KEY_UNKNOWN, category);
		KeyBinding fullbrightKey = key("fullbright", GLFW.GLFW_KEY_UNKNOWN, category);
		KeyBinding blockEspKey = key("block_esp", GLFW.GLFW_KEY_UNKNOWN, category);
		KeyBinding autoPearlKey = key("auto_pearl", GLFW.GLFW_KEY_UNKNOWN, category);
		KeyBinding autoTotemKey = key("auto_totem", GLFW.GLFW_KEY_UNKNOWN, category);
		KeyBinding noRenderKey = key("no_render", GLFW.GLFW_KEY_UNKNOWN, category);
		// Rejestracja elementów HUD (kolejność = kolejność rysowania).
		List.of(Watermark.INSTANCE, CoordsHud.INSTANCE, Keystrokes.INSTANCE, PotionHud.INSTANCE, InventoryHud.INSTANCE, ComboCounter.INSTANCE);

		HudPanels.bind(guiKey, "pvptricks.bind.gui", () -> false);
		HudPanels.bind(kbKey, "pvptricks.name.kb", () -> config.kbAlways || kbArmed);
		HudPanels.bind(swapKey, "pvptricks.name.swap", () -> config.swapAlways || swapArmed);
		HudPanels.bind(lungeKey, "pvptricks.name.lunge", () -> config.lungeAlways || lungeArmed);
		HudPanels.bind(ldirKey, "pvptricks.name.ldir", () -> config.ldirAlways || ldirArmed);
		HudPanels.bind(tickKey, "pvptricks.name.tick", () -> config.tickSync);
		HudPanels.bind(shieldKey, "pvptricks.name.shield", () -> config.shieldTiming);
		HudPanels.bind(critKey, "pvptricks.name.crit", () -> config.critTiming);
		HudPanels.bind(axeKey, "pvptricks.name.axe", () -> config.axeSwap);
		HudPanels.bind(stunKey, "pvptricks.name.stun", () -> config.stunSlam);
		HudPanels.bind(cartKey, "pvptricks.name.cart", () -> config.cartBow);
		HudPanels.bind(mlgKey, "pvptricks.name.mlg", () -> config.mlg);
		HudPanels.bind(doubleTapKey, "pvptricks.name.dtap", () -> config.doubleTap);
		HudPanels.bind(aimKey, "pvptricks.name.aim", () -> config.aimAssist);
		HudPanels.bind(autoMaceKey, "pvptricks.name.automace", () -> config.autoMace);
		HudPanels.bind(e360Key, "pvptricks.name.e360", Easy360::active);
		HudPanels.bind(edgeKey, "pvptricks.name.edge", () -> config.edgeJump);
		HudPanels.bind(jumpCheckKey, "pvptricks.name.jumpcheck", () -> config.jumpCheck);
		HudPanels.bind(bedPearlKey, "pvptricks.name.bedpearl", () -> false);
		HudPanels.bind(espKey, "pvptricks.name.esp", () -> config.esp);
		HudPanels.bind(friendKey, "pvptricks.bind.friend", () -> false);
		HudPanels.bind(autoSprintKey, "pvptricks.name.autosprint", () -> config.autoSprint);
		HudPanels.bind(scaffoldKey, "pvptricks.name.scaffold", () -> config.scaffold);
		HudPanels.bind(freecamKey, "pvptricks.name.freecam", Freecam::active);
		HudPanels.bind(storageEspKey, "pvptricks.name.storageesp", () -> config.storageEsp);
		HudPanels.bind(itemEspKey, "pvptricks.name.itemesp", () -> config.itemEsp);
		HudPanels.bind(antiMissKey, "pvptricks.name.antimiss", () -> config.antiMiss);
		HudPanels.bind(fullbrightKey, "pvptricks.name.fullbright", () -> config.fullbright);
		HudPanels.bind(blockEspKey, "pvptricks.name.blockesp", () -> config.blockEsp);
		HudPanels.bind(autoPearlKey, "pvptricks.name.autopearl", () -> config.autoPearl);
		HudPanels.bind(autoTotemKey, "pvptricks.name.autototem", () -> config.autoTotem);
		HudPanels.bind(noRenderKey, "pvptricks.name.norender", () -> config.noRender);
		HudPanels.bind(windKey, "pvptricks.name.wind", () -> false);
		HudPanels.bind(pearlKey, "pvptricks.name.pearl", () -> false);
		HudPanels.bind(elytraKey, "pvptricks.name.elytra", () -> false);
		HudPanels.bind(escapeKey, "pvptricks.name.escape", ElytraEscape::active);
		HudPanels.bind(spearMaceKey, "pvptricks.name.spearmace", AirStrike::spearActive);
		HudPanels.bind(backstabKey, "pvptricks.name.backstab", AirStrike::elytraActive);

		ClientTickEvents.START_CLIENT_TICK.register(client -> {
			Easy360.startTick(client);
			EdgeJump.startTick(client);
			Scaffold.startTick(client);
			Freecam.startTick(client);
		});

		ClientTickEvents.END_CLIENT_TICK.register(client -> {
			Visuals.tick();
			Feedback.tick();
			if (client.player == null) {
				kbArmed = swapArmed = lungeArmed = ldirArmed = false;
				AutoHit.reset();
				Visuals.reset();
				Feedback.reset();
				Tricks.reset();
				Mlg.reset();
				ElytraEscape.reset();
				AirStrike.reset();
				AutoMace.reset();
				AimAssist.reset();
				Easy360.stop(client);
				EdgeJump.reset();
				JumpCheck.reset();
				BedPearl.reset();
				PlayerEsp.reset();
				StorageEsp.reset();
				Scaffold.reset();
				Freecam.reset(client);
				BlockEsp.reset();
				HitFx.reset();
				ComboCounter.reset();
				AutoTotem.reset();
			} else {
				while (guiKey.wasPressed()) client.setScreen(new ClickGuiScreen(client.currentScreen));
				while (kbKey.wasPressed()) onTechniqueKey(client, Technique.KB);
				while (swapKey.wasPressed()) onTechniqueKey(client, Technique.SWAP);
				while (lungeKey.wasPressed()) onTechniqueKey(client, Technique.LUNGE);
				while (tickKey.wasPressed()) onToggleKey(client, Toggle.TICK);
				while (shieldKey.wasPressed()) onToggleKey(client, Toggle.SHIELD);
				while (cartKey.wasPressed()) onToggleKey(client, Toggle.CART);
				while (ldirKey.wasPressed()) onTechniqueKey(client, Technique.LDIR);
				while (critKey.wasPressed()) onToggleKey(client, Toggle.CRIT);
				while (axeKey.wasPressed()) onToggleKey(client, Toggle.AXE);
				while (stunKey.wasPressed()) onToggleKey(client, Toggle.STUN);
				while (mlgKey.wasPressed()) onToggleKey(client, Toggle.MLG);
				while (doubleTapKey.wasPressed()) onToggleKey(client, Toggle.DTAP);
				while (aimKey.wasPressed()) onToggleKey(client, Toggle.AIM);
				while (autoMaceKey.wasPressed()) onToggleKey(client, Toggle.AUTOMACE);
				while (edgeKey.wasPressed()) onToggleKey(client, Toggle.EDGE);
				while (jumpCheckKey.wasPressed()) onToggleKey(client, Toggle.JUMPCHECK);
				while (espKey.wasPressed()) onToggleKey(client, Toggle.ESP);
				while (friendKey.wasPressed()) Friends.key(client);
				while (autoSprintKey.wasPressed()) onToggleKey(client, Toggle.AUTOSPRINT);
				while (scaffoldKey.wasPressed()) onToggleKey(client, Toggle.SCAFFOLD);
				while (storageEspKey.wasPressed()) onToggleKey(client, Toggle.STORAGEESP);
				while (itemEspKey.wasPressed()) onToggleKey(client, Toggle.ITEMESP);
				while (freecamKey.wasPressed()) Freecam.toggle(client);
				while (antiMissKey.wasPressed()) onToggleKey(client, Toggle.ANTIMISS);
				while (fullbrightKey.wasPressed()) onToggleKey(client, Toggle.FULLBRIGHT);
				while (blockEspKey.wasPressed()) onToggleKey(client, Toggle.BLOCKESP);
				while (autoPearlKey.wasPressed()) AutoPearl.key(client);
				while (autoTotemKey.wasPressed()) onToggleKey(client, Toggle.AUTOTOTEM);
				while (noRenderKey.wasPressed()) onToggleKey(client, Toggle.NORENDER);
				BlockEsp.tick(client);
				HitFx.tick(client);
				ComboCounter.tick(client);
				AutoTotem.tick(client);
				AutoPearl.tick(client);
				Scaffold.endTick(client);
				AutoSprint.tick(client);
				Freecam.tick(client);
				StorageEsp.tick(client);
				Easy360.endTick(client);
				EdgeJump.endTick(client);
				Tricks.tick(client);
				ElytraEscape.tick(client);
				AirStrike.tick(client);
				AutoMace.tick(client);
				Mlg.tick(client);
				while (e360Key.wasPressed()) Easy360.start(client);
				while (windKey.wasPressed()) Tricks.windJump(client);
				while (pearlKey.wasPressed()) Tricks.windPearl(client);
				while (elytraKey.wasPressed()) Tricks.elytraSwap(client);
				while (escapeKey.wasPressed()) ElytraEscape.start(client);
				while (spearMaceKey.wasPressed()) AirStrike.startSpear(client);
				while (backstabKey.wasPressed()) AirStrike.startElytra(client);
				boolean bedTapped = false;
				while (bedPearlKey.wasPressed()) bedTapped = true;
				BedPearl.key(client, bedPearlKey.isPressed() && client.currentScreen == null, bedTapped);
				JumpCheck.tick(client);
				BedPearl.tick(client);
				PlayerEsp.tick(client);
			}
			AutoHit.tick(client);
		});

		HudElementRegistry.addLast(Identifier.of("pvptricks", "status"),
				(context, tickCounter) -> renderHud(context, MinecraftClient.getInstance()));
	}

	private static KeyBinding key(String id, int code, KeyBinding.Category category) {
		// Kody przycisków myszy (0-7) nie pokrywają się z kodami klawiszy (od 32); -1 to brak klawisza.
		InputUtil.Type type = code >= 0 && code <= GLFW.GLFW_MOUSE_BUTTON_LAST ? InputUtil.Type.MOUSE : InputUtil.Type.KEYSYM;
		return KeyBindingHelper.registerKeyBinding(new KeyBinding("key.pvptricks." + id, type, code, category));
	}

	/** Zwykłe wciśnięcie: uzbrój/rozbrój na jeden hit. Z Shiftem: włącz na stałe. Gdy włączone na stałe: wyłącz. */
	private static void onTechniqueKey(MinecraftClient client, Technique technique) {
		Text name = Text.translatable("pvptricks.name." + technique.name().toLowerCase(java.util.Locale.ROOT));
		boolean always = switch (technique) {
			case KB -> config.kbAlways;
			case SWAP -> config.swapAlways;
			case LUNGE -> config.lungeAlways;
			case LDIR -> config.ldirAlways;
		};

		if (always || client.isShiftPressed()) {
			boolean enable = !always;
			switch (technique) {
				case KB -> { config.kbAlways = enable; kbArmed = false; }
				case SWAP -> { config.swapAlways = enable; swapArmed = false; }
				case LUNGE -> { config.lungeAlways = enable; lungeArmed = false; }
				case LDIR -> { config.ldirAlways = enable; ldirArmed = false; }
			}
			config.save();
			actionBar(client, enable
					? Text.translatable("pvptricks.msg.always", name).formatted(Formatting.GREEN)
					: Text.translatable("pvptricks.msg.off", name).formatted(Formatting.GRAY));
			return;
		}

		boolean armed = switch (technique) {
			case KB -> kbArmed = !kbArmed;
			case SWAP -> {
				if (!swapArmed && config.slot1 == config.slot2) {
					actionBar(client, Text.translatable("pvptricks.msg.swap.same").formatted(Formatting.YELLOW));
					yield false;
				}
				swapArmed = !swapArmed;
				// Broń 1 musi być w ręce co najmniej tick przed hitem, żeby serwer przeliczył jej atrybuty.
				if (swapArmed) client.player.getInventory().setSelectedSlot(config.slot1);
				yield swapArmed;
			}
			case LUNGE -> lungeArmed = !lungeArmed;
			case LDIR -> ldirArmed = !ldirArmed;
		};
		if (technique == Technique.SWAP && !armed && config.slot1 == config.slot2) return;
		actionBar(client, armed
				? Text.translatable("pvptricks.msg.armed", name).formatted(Formatting.GOLD)
				: Text.translatable("pvptricks.msg.off", name).formatted(Formatting.GRAY));
	}

	private static void onToggleKey(MinecraftClient client, Toggle toggle) {
		Text name = Text.translatable("pvptricks.name." + toggle.name().toLowerCase(java.util.Locale.ROOT));
		boolean enabled = switch (toggle) {
			case TICK -> config.tickSync = !config.tickSync;
			case SHIELD -> config.shieldTiming = !config.shieldTiming;
			case CART -> config.cartBow = !config.cartBow;
			case CRIT -> config.critTiming = !config.critTiming;
			case AXE -> config.axeSwap = !config.axeSwap;
			case STUN -> config.stunSlam = !config.stunSlam;
			case MLG -> config.mlg = !config.mlg;
			case DTAP -> config.doubleTap = !config.doubleTap;
			case AIM -> config.aimAssist = !config.aimAssist;
			case AUTOMACE -> config.autoMace = !config.autoMace;
			case EDGE -> config.edgeJump = !config.edgeJump;
			case JUMPCHECK -> config.jumpCheck = !config.jumpCheck;
			case ESP -> config.esp = !config.esp;
			case AUTOSPRINT -> config.autoSprint = !config.autoSprint;
			case SCAFFOLD -> config.scaffold = !config.scaffold;
			case STORAGEESP -> config.storageEsp = !config.storageEsp;
			case ITEMESP -> config.itemEsp = !config.itemEsp;
			case ANTIMISS -> config.antiMiss = !config.antiMiss;
			case FULLBRIGHT -> config.fullbright = !config.fullbright;
			case BLOCKESP -> config.blockEsp = !config.blockEsp;
			case AUTOTOTEM -> config.autoTotem = !config.autoTotem;
			case NORENDER -> config.noRender = !config.noRender;
		};
		config.save();
		actionBar(client, enabled
				? Text.translatable("pvptricks.msg.on", name).formatted(Formatting.GREEN)
				: Text.translatable("pvptricks.msg.off", name).formatted(Formatting.GRAY));
	}

	private static void actionBar(MinecraftClient client, Text text) {
		if (client.player != null) client.player.sendMessage(text, true);
	}

	private static void renderHud(DrawContext context, MinecraftClient client) {
		if (client.options.hudHidden || client.player == null) return;
		Feedback.render(context, client);
		PearlPath.render(context, client);
		JumpCheck.render(context, client);
		BedPearl.render(context, client);
		HudElement.renderAll(context, client);
		// Na ekranie przesuwania HUD panele rysuje sam ekran.
		if (client.currentScreen instanceof HudEditScreen) return;
		HudPanels.render(context, client, statusLines());
	}

	/** Linie panelu "co mam włączone". */
	public static List<HudPanels.Line> statusLines() {
		List<HudPanels.Line> lines = new ArrayList<>();
		if (config.kbAlways || kbArmed) {
			Object direction = config.direction == Config.Direction.CUSTOM ? config.customAngle + "°" : config.direction.label();
			hudLine(lines, Text.translatable("pvptricks.hud.kb", direction), config.kbAlways, 0xFFFF5555);
		}
		if (config.swapAlways || swapArmed) {
			hudLine(lines, Text.translatable("pvptricks.hud.swap", config.slot1 + 1, config.slot2 + 1), config.swapAlways, 0xFF55FFFF);
		}
		if (config.lungeAlways || lungeArmed) {
			hudLine(lines, Text.translatable("pvptricks.hud.lunge"), config.lungeAlways, 0xFFFFAA00);
		}
		if (config.ldirAlways || ldirArmed) {
			Object direction = config.lungeDirection == Config.LungeDir.CUSTOM ? config.lungeAngle + "°" : config.lungeDirection.label();
			hudLine(lines, Text.translatable("pvptricks.hud.ldir", direction), config.ldirAlways, 0xFFFFD700);
		}
		if (config.tickSync) hudLine(lines, Text.translatable("pvptricks.hud.tick", config.tickMode.label()), null, 0xFFFF55FF);
		if (config.shieldTiming) hudLine(lines, Text.translatable("pvptricks.hud.shield"), null, 0xFF5555FF);
		if (config.critTiming) hudLine(lines, Text.translatable("pvptricks.hud.crit"), null, 0xFFFFFF55);
		if (config.axeSwap) hudLine(lines, Text.translatable("pvptricks.hud.axe"), null, 0xFFAAAAAA);
		if (config.stunSlam) hudLine(lines, Text.translatable("pvptricks.hud.stun"), null, 0xFFAA55FF);
		if (config.cartBow) hudLine(lines, Text.translatable("pvptricks.hud.cart"), null, 0xFF55FF55);
		if (config.mlg) hudLine(lines, Text.translatable("pvptricks.hud.mlg"), null, 0xFF3F76E4);
		if (config.aimAssist) hudLine(lines, Text.translatable("pvptricks.hud.aim", config.aimMode.label(), config.aimStrength), null, 0xFF55FF55);
		if (config.autoMace) hudLine(lines, Text.translatable("pvptricks.hud.automace"), null, 0xFFFF7F3F);
		if (config.doubleTap) hudLine(lines, Text.translatable("pvptricks.hud.dtap"), null, 0xFFFFD700);
		if (AirStrike.spearActive()) hudLine(lines, Text.translatable("pvptricks.hud.spearmace"), null, 0xFFFFAA00);
		if (AirStrike.elytraActive()) hudLine(lines, Text.translatable("pvptricks.hud.backstab"), null, 0xFFFF5555);
		if (ElytraEscape.active()) hudLine(lines, Text.translatable("pvptricks.hud.escape"), null, 0xFFCC99FF);
		if (config.edgeJump) hudLine(lines, Text.translatable("pvptricks.hud.edge"), null, 0xFF77DDFF);
		if (config.jumpCheck) hudLine(lines, Text.translatable("pvptricks.hud.jumpcheck"), null, 0xFF55FF55);
		if (config.esp) hudLine(lines, Text.translatable("pvptricks.hud.esp"), null, 0xFFFF5555);
		if (Easy360.active()) hudLine(lines, Text.translatable("pvptricks.hud.e360"), null, 0xFFFFFFFF);
		if (config.autoSprint) hudLine(lines, Text.translatable("pvptricks.name.autosprint"), null, 0xFF77DDFF);
		if (config.scaffold) hudLine(lines, Text.translatable("pvptricks.hud.scaffold", config.scaffoldMode.label()), null, 0xFFFFAA00);
		if (Freecam.active()) hudLine(lines, Text.translatable("pvptricks.name.freecam"), null, 0xFFCC99FF);
		if (config.storageEsp) hudLine(lines, Text.translatable("pvptricks.hud.storageesp", StorageEsp.count()), null, 0xFFFFAA00);
		if (config.itemEsp) hudLine(lines, Text.translatable("pvptricks.name.itemesp"), null, 0xFF55FFFF);
		if (config.antiMiss) hudLine(lines, Text.translatable("pvptricks.name.antimiss"), null, 0xFFFF5555);
		if (config.fullbright) hudLine(lines, Text.translatable("pvptricks.name.fullbright"), null, 0xFFFFFF55);
		if (config.autoTotem) hudLine(lines, Text.translatable("pvptricks.name.autototem"), null, 0xFFFFD700);
		if (config.autoPearl) hudLine(lines, Text.translatable("pvptricks.name.autopearl"), null, 0xFF55DDAA);
		if (config.bridgeAssist) hudLine(lines, Text.translatable("pvptricks.name.bridgeassist"), null, 0xFFFFAA00);
		if (config.blockEsp) hudLine(lines, Text.translatable("pvptricks.hud.blockesp", BlockEsp.count()), null, 0xFF4BE3FF);

		return lines;
	}

	/** @param always null dla zwykłych przełączników, inaczej: na stałe (true) albo na jeden hit (false). */
	private static void hudLine(List<HudPanels.Line> lines, MutableText text, Boolean always, int color) {
		if (always != null) {
			text = text.append(" ").append(Text.translatable(always ? "pvptricks.hud.always" : "pvptricks.hud.once"));
		}
		lines.add(new HudPanels.Line(text, color));
	}
}
