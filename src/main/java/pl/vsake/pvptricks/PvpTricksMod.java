package pl.vsake.pvptricks;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.ChatFormatting;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.Identifier;
import com.mojang.blaze3d.platform.InputConstants;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import com.mojang.blaze3d.platform.InputConstants;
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
		AUTOSPRINT, SCAFFOLD, STORAGEESP, ITEMESP, ANTIMISS, FULLBRIGHT, BLOCKESP, AUTOTOTEM, NORENDER,
		TRIGGERBOT, PEARLFOLLOW, AUTOCRYSTAL, ANTIWEB, AUTOSHIELD, REFILL, GAPPLE, MACEALARM, KILLFX, CHATLOG,
		AUTOARMOR, CLUTCH, BOWAIM }

	@Override
	public void onInitializeClient() {
		config = Config.load();
		Friends.reload();
		ProxyScreen.register();
		Commands.init();
		ChatLog.init();

		KeyMapping.Category category = KeyMapping.Category.register(Identifier.fromNamespaceAndPath("pvptricks", "main"));
		KeyMapping guiKey = key("gui", InputConstants.KEY_RSHIFT, category);
		KeyMapping kbKey = mouse("kb_displacement", InputConstants.MOUSE_BUTTON_5, category);
		KeyMapping swapKey = key("attribute_swap", InputConstants.KEY_V, category);
		KeyMapping lungeKey = key("lunge_swap", InputConstants.KEY_R, category);
		KeyMapping tickKey = key("tick_sync", InputConstants.KEY_J, category);
		KeyMapping shieldKey = key("shield_timing", InputConstants.KEY_APOSTROPHE, category);
		KeyMapping cartKey = key("cart_bow", InputConstants.KEY_LBRACKET, category);
		KeyMapping ldirKey = key("lunge_displacement", InputConstants.KEY_Z, category);
		KeyMapping critKey = key("crit_timing", InputConstants.KEY_H, category);
		KeyMapping axeKey = key("axe_swap", InputConstants.KEY_U, category);
		KeyMapping stunKey = key("stun_slam", InputConstants.KEY_RBRACKET, category);
		KeyMapping e360Key = key("easy_360", InputConstants.KEY_PERIOD, category);
		KeyMapping windKey = mouse("wind_jump", InputConstants.MOUSE_BUTTON_4, category);
		KeyMapping pearlKey = key("wind_pearl", InputConstants.KEY_O, category);
		KeyMapping elytraKey = key("elytra_swap", InputConstants.KEY_COMMA, category);
		KeyMapping mlgKey = key("mlg", InputConstants.KEY_BACKSLASH, category);
		KeyMapping escapeKey = key("elytra_escape", InputConstants.KEY_LALT, category);
		KeyMapping spearMaceKey = key("spear_mace", InputConstants.KEY_GRAVE, category);
		KeyMapping backstabKey = key("elytra_backstab", InputConstants.KEY_RALT, category);
		KeyMapping doubleTapKey = key("double_tap", InputConstants.KEY_EQUALS, category);
		KeyMapping aimKey = key("aim_assist", InputConstants.KEY_RCONTROL, category);
		KeyMapping autoMaceKey = key("auto_mace", InputConstants.KEY_0, category);
		KeyMapping edgeKey = key("edge_jump", InputConstants.KEY_F7, category);
		KeyMapping jumpCheckKey = key("jump_check", InputConstants.KEY_F8, category);
		KeyMapping bedPearlKey = key("bed_pearl", InputConstants.KEY_HOME, category);
		KeyMapping espKey = key("esp", InputConstants.KEY_NUMPAD9, category);
		KeyMapping friendKey = key("friend", InputConstants.KEY_NUMPAD5, category);
		// Nowe moduły bez domyślnego klawisza: bind ustawia się w ClickGUI (ŚPM), żeby nic nie kolidowało.
		KeyMapping autoSprintKey = key("auto_sprint", InputConstants.UNKNOWN.getValue(), category);
		KeyMapping scaffoldKey = key("scaffold", InputConstants.UNKNOWN.getValue(), category);
		KeyMapping freecamKey = key("freecam", InputConstants.UNKNOWN.getValue(), category);
		KeyMapping freelookKey = key("freelook", InputConstants.UNKNOWN.getValue(), category);
		KeyMapping storageEspKey = key("storage_esp", InputConstants.UNKNOWN.getValue(), category);
		KeyMapping itemEspKey = key("item_esp", InputConstants.UNKNOWN.getValue(), category);
		KeyMapping antiMissKey = key("anti_miss", InputConstants.UNKNOWN.getValue(), category);
		KeyMapping fullbrightKey = key("fullbright", InputConstants.UNKNOWN.getValue(), category);
		KeyMapping blockEspKey = key("block_esp", InputConstants.UNKNOWN.getValue(), category);
		KeyMapping autoPearlKey = key("auto_pearl", InputConstants.UNKNOWN.getValue(), category);
		KeyMapping autoTotemKey = key("auto_totem", InputConstants.UNKNOWN.getValue(), category);
		KeyMapping noRenderKey = key("no_render", InputConstants.UNKNOWN.getValue(), category);
		KeyMapping zoomKey = key("zoom", InputConstants.KEY_C, category);
		KeyMapping triggerKey = key("trigger_bot", InputConstants.UNKNOWN.getValue(), category);
		KeyMapping pearlStrikeKey = key("pearl_strike", InputConstants.KEY_K, category);
		KeyMapping pearlFollowKey = key("pearl_follow", InputConstants.UNKNOWN.getValue(), category);
		KeyMapping webKey = key("web", InputConstants.UNKNOWN.getValue(), category);
		KeyMapping anchorKey = key("anchor", InputConstants.UNKNOWN.getValue(), category);
		KeyMapping autoCrystalKey = key("auto_crystal", InputConstants.UNKNOWN.getValue(), category);
		KeyMapping antiWebKey = key("anti_web", InputConstants.UNKNOWN.getValue(), category);
		KeyMapping autoShieldKey = key("auto_shield", InputConstants.UNKNOWN.getValue(), category);
		KeyMapping refillKey = key("auto_refill", InputConstants.UNKNOWN.getValue(), category);
		KeyMapping gappleKey = key("auto_gapple", InputConstants.UNKNOWN.getValue(), category);
		KeyMapping maceAlarmKey = key("mace_alarm", InputConstants.UNKNOWN.getValue(), category);
		KeyMapping killFxKey = key("kill_fx", InputConstants.UNKNOWN.getValue(), category);
		KeyMapping chatLogKey = key("chat_log", InputConstants.UNKNOWN.getValue(), category);
		KeyMapping autoArmorKey = key("auto_armor", InputConstants.UNKNOWN.getValue(), category);
		KeyMapping clutchKey = key("clutch", InputConstants.UNKNOWN.getValue(), category);
		KeyMapping bowAimKey = key("bow_aim", InputConstants.UNKNOWN.getValue(), category);
		Zoom.init(zoomKey);
		Freelook.init(freelookKey);
		KillBloom.init();
		// Rejestracja elementów HUD (kolejność = kolejność rysowania).
		List.of(Watermark.INSTANCE, CoordsHud.INSTANCE, Keystrokes.INSTANCE, PotionHud.INSTANCE, InventoryHud.INSTANCE, ComboCounter.INSTANCE,
				ArmorHud.INSTANCE, TargetHud.INSTANCE, CooldownHud.INSTANCE);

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
		HudPanels.bind(freelookKey, "pvptricks.name.freelook", Freelook::active);
		HudPanels.bind(storageEspKey, "pvptricks.name.storageesp", () -> config.storageEsp);
		HudPanels.bind(itemEspKey, "pvptricks.name.itemesp", () -> config.itemEsp);
		HudPanels.bind(antiMissKey, "pvptricks.name.antimiss", () -> config.antiMiss);
		HudPanels.bind(fullbrightKey, "pvptricks.name.fullbright", () -> config.fullbright);
		HudPanels.bind(blockEspKey, "pvptricks.name.blockesp", () -> config.blockEsp);
		HudPanels.bind(autoPearlKey, "pvptricks.name.autopearl", () -> config.autoPearl);
		HudPanels.bind(autoTotemKey, "pvptricks.name.autototem", () -> config.autoTotem);
		HudPanels.bind(noRenderKey, "pvptricks.name.norender", () -> config.noRender);
		HudPanels.bind(zoomKey, "pvptricks.name.zoom", Zoom::active);
		HudPanels.bind(triggerKey, "pvptricks.name.trigger", () -> config.triggerBot);
		HudPanels.bind(pearlStrikeKey, "pvptricks.name.pearlstrike", () -> false);
		HudPanels.bind(pearlFollowKey, "pvptricks.name.pearlfollow", () -> config.pearlFollow);
		HudPanels.bind(windKey, "pvptricks.name.wind", () -> false);
		HudPanels.bind(pearlKey, "pvptricks.name.pearl", () -> false);
		HudPanels.bind(elytraKey, "pvptricks.name.elytra", () -> false);
		HudPanels.bind(escapeKey, "pvptricks.name.escape", ElytraEscape::active);
		HudPanels.bind(spearMaceKey, "pvptricks.name.spearmace", AirStrike::spearActive);
		HudPanels.bind(backstabKey, "pvptricks.name.backstab", AirStrike::elytraActive);

		HudPanels.bind(webKey, "pvptricks.name.web", () -> config.webAuto);
		HudPanels.bind(anchorKey, "pvptricks.name.anchor", () -> false);
		HudPanels.bind(autoCrystalKey, "pvptricks.name.autocrystal", () -> config.autoCrystal);
		HudPanels.bind(antiWebKey, "pvptricks.name.antiweb", () -> config.antiWeb);
		HudPanels.bind(autoShieldKey, "pvptricks.name.autoshield", () -> config.autoShield);
		HudPanels.bind(refillKey, "pvptricks.name.refill", () -> config.autoRefill);
		HudPanels.bind(gappleKey, "pvptricks.name.gapple", () -> config.autoGapple);
		HudPanels.bind(maceAlarmKey, "pvptricks.name.macealarm", () -> config.maceAlarm);
		HudPanels.bind(killFxKey, "pvptricks.name.killfx", () -> config.killFx);
		HudPanels.bind(chatLogKey, "pvptricks.name.chatlog", () -> config.chatLog);
		HudPanels.bind(autoArmorKey, "pvptricks.name.autoarmor", () -> config.autoArmor);
		HudPanels.bind(clutchKey, "pvptricks.name.clutch", () -> config.blockClutch);
		HudPanels.bind(bowAimKey, "pvptricks.name.bowaim", () -> config.bowAim);

		ClientTickEvents.START_CLIENT_TICK.register(client -> {
			Easy360.startTick(client);
			EdgeJump.startTick(client);
			Scaffold.startTick(client);
			Freecam.startTick(client);
		});

		ClientTickEvents.END_CLIENT_TICK.register(client -> {
			Session.tick(client);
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
				Freelook.stop(client);
				BlockEsp.reset();
				HitFx.reset();
				ComboCounter.reset();
				AutoTotem.reset();
				Zoom.reset();
				TriggerBot.reset();
				PearlStrike.reset();
				PearlFollow.reset();
				UseHold.reset();
				MaceAlarm.reset();
				AutoShield.reset();
				AutoGapple.reset();
				AutoRefill.reset();
				AntiWeb.reset();
				WebTrap.reset();
				AutoCrystal.reset();
				AnchorBomb.reset();
				KillFx.reset();
				AutoArmor.reset();
				BlockClutch.reset();
				BowAim.reset();
				ArmorHud.reset();
				TargetHud.reset();
				CooldownHud.reset();
			} else {
				while (guiKey.consumeClick()) client.gui.setScreen(new ClickGuiScreen(client.gui.screen()));
				while (kbKey.consumeClick()) onTechniqueKey(client, Technique.KB);
				while (swapKey.consumeClick()) onTechniqueKey(client, Technique.SWAP);
				while (lungeKey.consumeClick()) onTechniqueKey(client, Technique.LUNGE);
				while (tickKey.consumeClick()) onToggleKey(client, Toggle.TICK);
				while (shieldKey.consumeClick()) onToggleKey(client, Toggle.SHIELD);
				while (cartKey.consumeClick()) onToggleKey(client, Toggle.CART);
				while (ldirKey.consumeClick()) onTechniqueKey(client, Technique.LDIR);
				while (critKey.consumeClick()) onToggleKey(client, Toggle.CRIT);
				while (axeKey.consumeClick()) onToggleKey(client, Toggle.AXE);
				while (stunKey.consumeClick()) onToggleKey(client, Toggle.STUN);
				while (mlgKey.consumeClick()) onToggleKey(client, Toggle.MLG);
				while (doubleTapKey.consumeClick()) onToggleKey(client, Toggle.DTAP);
				while (aimKey.consumeClick()) onToggleKey(client, Toggle.AIM);
				while (autoMaceKey.consumeClick()) onToggleKey(client, Toggle.AUTOMACE);
				while (edgeKey.consumeClick()) onToggleKey(client, Toggle.EDGE);
				while (jumpCheckKey.consumeClick()) onToggleKey(client, Toggle.JUMPCHECK);
				while (espKey.consumeClick()) onToggleKey(client, Toggle.ESP);
				while (friendKey.consumeClick()) Friends.key(client);
				while (autoSprintKey.consumeClick()) onToggleKey(client, Toggle.AUTOSPRINT);
				while (scaffoldKey.consumeClick()) onToggleKey(client, Toggle.SCAFFOLD);
				while (storageEspKey.consumeClick()) onToggleKey(client, Toggle.STORAGEESP);
				while (itemEspKey.consumeClick()) onToggleKey(client, Toggle.ITEMESP);
				while (freecamKey.consumeClick()) Freecam.toggle(client);
				while (antiMissKey.consumeClick()) onToggleKey(client, Toggle.ANTIMISS);
				while (fullbrightKey.consumeClick()) onToggleKey(client, Toggle.FULLBRIGHT);
				while (blockEspKey.consumeClick()) onToggleKey(client, Toggle.BLOCKESP);
				while (autoPearlKey.consumeClick()) AutoPearl.key(client);
				while (autoTotemKey.consumeClick()) onToggleKey(client, Toggle.AUTOTOTEM);
				while (noRenderKey.consumeClick()) onToggleKey(client, Toggle.NORENDER);
				while (triggerKey.consumeClick()) onToggleKey(client, Toggle.TRIGGERBOT);
				while (pearlFollowKey.consumeClick()) onToggleKey(client, Toggle.PEARLFOLLOW);
				while (autoCrystalKey.consumeClick()) onToggleKey(client, Toggle.AUTOCRYSTAL);
				while (antiWebKey.consumeClick()) onToggleKey(client, Toggle.ANTIWEB);
				while (autoShieldKey.consumeClick()) onToggleKey(client, Toggle.AUTOSHIELD);
				while (refillKey.consumeClick()) onToggleKey(client, Toggle.REFILL);
				while (gappleKey.consumeClick()) onToggleKey(client, Toggle.GAPPLE);
				while (maceAlarmKey.consumeClick()) onToggleKey(client, Toggle.MACEALARM);
				while (killFxKey.consumeClick()) onToggleKey(client, Toggle.KILLFX);
				while (chatLogKey.consumeClick()) onToggleKey(client, Toggle.CHATLOG);
				while (autoArmorKey.consumeClick()) onToggleKey(client, Toggle.AUTOARMOR);
				while (clutchKey.consumeClick()) onToggleKey(client, Toggle.CLUTCH);
				while (bowAimKey.consumeClick()) onToggleKey(client, Toggle.BOWAIM);
				while (webKey.consumeClick()) WebTrap.key(client);
				while (anchorKey.consumeClick()) AnchorBomb.start(client);
				// Najpierw obrona: tarcza i jabłko trzymają używanie, więc reszta wtedy czeka.
				UseHold.tick(client);
				MaceAlarm.tick(client);
				AutoShield.tick(client);
				AutoGapple.tick(client);
				AutoRefill.tick(client);
				AutoArmor.tick(client);
				AntiWeb.tick(client);
				WebTrap.tick(client);
				AnchorBomb.tick(client);
				AutoCrystal.tick(client);
				KillFx.tick(client);
				Zoom.tick(client);
				PearlStrike.tick(client);
				while (pearlStrikeKey.consumeClick()) PearlStrike.key(client);
				PearlFollow.tick(client);
				TriggerBot.tick(client);
				BlockEsp.tick(client);
				HitFx.tick(client);
				ComboCounter.tick(client);
				ArmorHud.tick(client);
				TargetHud.tick(client);
				CooldownHud.tick(client);
				BowAim.tick(client);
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
				BlockClutch.tick(client);
				while (e360Key.consumeClick()) Easy360.start(client);
				while (windKey.consumeClick()) Tricks.windJump(client);
				while (pearlKey.consumeClick()) Tricks.windPearl(client);
				while (elytraKey.consumeClick()) Tricks.elytraSwap(client);
				while (escapeKey.consumeClick()) ElytraEscape.start(client);
				while (spearMaceKey.consumeClick()) AirStrike.startSpear(client);
				while (backstabKey.consumeClick()) AirStrike.startElytra(client);
				boolean bedTapped = false;
				while (bedPearlKey.consumeClick()) bedTapped = true;
				BedPearl.key(client, bedPearlKey.isDown() && client.gui.screen() == null, bedTapped);
				JumpCheck.tick(client);
				BedPearl.tick(client);
				PlayerEsp.tick(client);
			}
			AutoHit.tick(client);
		});

		HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("pvptricks", "status"),
				(context, tickCounter) -> renderHud(context, Minecraft.getInstance()));
	}

	private static KeyMapping key(String id, int code, KeyMapping.Category category) {
		// Kody SDL: klawisze (scancody) i przyciski myszy (1-8) się pokrywają, więc typ jest podany wprost.
		return KeyMappingHelper.registerKeyMapping(new KeyMapping("key.pvptricks." + id, InputConstants.Type.KEYBOARD, code, category));
	}

	private static KeyMapping mouse(String id, int button, KeyMapping.Category category) {
		return KeyMappingHelper.registerKeyMapping(new KeyMapping("key.pvptricks." + id, InputConstants.Type.MOUSE, button, category));
	}

	/** Zwykłe wciśnięcie: uzbrój/rozbrój na jeden hit. Z Shiftem: włącz na stałe. Gdy włączone na stałe: wyłącz. */
	private static void onTechniqueKey(Minecraft client, Technique technique) {
		Component name = Component.translatable("pvptricks.name." + technique.name().toLowerCase(java.util.Locale.ROOT));
		boolean always = switch (technique) {
			case KB -> config.kbAlways;
			case SWAP -> config.swapAlways;
			case LUNGE -> config.lungeAlways;
			case LDIR -> config.ldirAlways;
		};

		if (always || client.hasShiftDown()) {
			boolean enable = !always;
			switch (technique) {
				case KB -> { config.kbAlways = enable; kbArmed = false; }
				case SWAP -> { config.swapAlways = enable; swapArmed = false; }
				case LUNGE -> { config.lungeAlways = enable; lungeArmed = false; }
				case LDIR -> { config.ldirAlways = enable; ldirArmed = false; }
			}
			config.save();
			actionBar(client, enable
					? Component.translatable("pvptricks.msg.always", name).withStyle(ChatFormatting.GREEN)
					: Component.translatable("pvptricks.msg.off", name).withStyle(ChatFormatting.GRAY));
			return;
		}

		boolean armed = switch (technique) {
			case KB -> kbArmed = !kbArmed;
			case SWAP -> {
				if (!swapArmed && config.slot1 == config.slot2) {
					actionBar(client, Component.translatable("pvptricks.msg.swap.same").withStyle(ChatFormatting.YELLOW));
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
				? Component.translatable("pvptricks.msg.armed", name).withStyle(ChatFormatting.GOLD)
				: Component.translatable("pvptricks.msg.off", name).withStyle(ChatFormatting.GRAY));
	}

	private static void onToggleKey(Minecraft client, Toggle toggle) {
		Component name = Component.translatable("pvptricks.name." + toggle.name().toLowerCase(java.util.Locale.ROOT));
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
			case TRIGGERBOT -> config.triggerBot = !config.triggerBot;
			case AUTOCRYSTAL -> config.autoCrystal = !config.autoCrystal;
			case ANTIWEB -> config.antiWeb = !config.antiWeb;
			case AUTOSHIELD -> config.autoShield = !config.autoShield;
			case REFILL -> config.autoRefill = !config.autoRefill;
			case GAPPLE -> config.autoGapple = !config.autoGapple;
			case MACEALARM -> config.maceAlarm = !config.maceAlarm;
			case KILLFX -> config.killFx = !config.killFx;
			case CHATLOG -> config.chatLog = !config.chatLog;
			case AUTOARMOR -> config.autoArmor = !config.autoArmor;
			case CLUTCH -> config.blockClutch = !config.blockClutch;
			case BOWAIM -> config.bowAim = !config.bowAim;
			case PEARLFOLLOW -> config.pearlFollow = !config.pearlFollow;
		};
		config.save();
		actionBar(client, enabled
				? Component.translatable("pvptricks.msg.on", name).withStyle(ChatFormatting.GREEN)
				: Component.translatable("pvptricks.msg.off", name).withStyle(ChatFormatting.GRAY));
	}

	private static void actionBar(Minecraft client, Component text) {
		if (client.player != null) client.player.sendOverlayMessage(text);
	}

	private static void renderHud(GuiGraphicsExtractor context, Minecraft client) {
		if (client.gui.hud.isHidden() || client.player == null) return;
		Feedback.render(context, client);
		PearlPath.render(context, client);
		JumpCheck.render(context, client);
		BedPearl.render(context, client);
		Zoom.render(context, client);
		MaceAlarm.render(context, client);
		HudElement.renderAll(context, client);
		// Na ekranie przesuwania HUD panele rysuje sam ekran.
		if (client.gui.screen() instanceof HudEditScreen) return;
		HudPanels.render(context, client, PvpTricksMod::statusLines);
	}

	/** Linie panelu "co mam włączone". */
	public static List<HudPanels.Line> statusLines() {
		List<HudPanels.Line> lines = new ArrayList<>();
		if (config.kbAlways || kbArmed) {
			Object direction = config.direction == Config.Direction.CUSTOM ? config.customAngle + "°" : config.direction.label();
			hudLine(lines, Component.translatable("pvptricks.hud.kb", direction), config.kbAlways, 0xFFFF5555);
		}
		if (config.swapAlways || swapArmed) {
			hudLine(lines, Component.translatable("pvptricks.hud.swap", config.slot1 + 1, config.slot2 + 1), config.swapAlways, 0xFF55FFFF);
		}
		if (config.lungeAlways || lungeArmed) {
			hudLine(lines, Component.translatable("pvptricks.hud.lunge"), config.lungeAlways, 0xFFFFAA00);
		}
		if (config.ldirAlways || ldirArmed) {
			Object direction = config.lungeDirection == Config.LungeDir.CUSTOM ? config.lungeAngle + "°" : config.lungeDirection.label();
			hudLine(lines, Component.translatable("pvptricks.hud.ldir", direction), config.ldirAlways, 0xFFFFD700);
		}
		if (config.tickSync) hudLine(lines, Component.translatable("pvptricks.hud.tick", config.tickMode.label()), null, 0xFFFF55FF);
		if (config.shieldTiming) hudLine(lines, Component.translatable("pvptricks.hud.shield"), null, 0xFF5555FF);
		if (config.critTiming) hudLine(lines, Component.translatable("pvptricks.hud.crit"), null, 0xFFFFFF55);
		if (config.axeSwap) hudLine(lines, Component.translatable("pvptricks.hud.axe"), null, 0xFFAAAAAA);
		if (config.stunSlam) hudLine(lines, Component.translatable("pvptricks.hud.stun"), null, 0xFFAA55FF);
		if (config.cartBow) hudLine(lines, Component.translatable("pvptricks.hud.cart"), null, 0xFF55FF55);
		if (config.mlg) hudLine(lines, Component.translatable("pvptricks.hud.mlg"), null, 0xFF3F76E4);
		if (config.aimAssist) hudLine(lines, Component.translatable("pvptricks.hud.aim", config.aimMode.label(), config.aimStrength), null, 0xFF55FF55);
		if (config.autoMace) hudLine(lines, Component.translatable("pvptricks.hud.automace"), null, 0xFFFF7F3F);
		if (config.doubleTap) hudLine(lines, Component.translatable("pvptricks.hud.dtap"), null, 0xFFFFD700);
		if (AirStrike.spearActive()) hudLine(lines, Component.translatable("pvptricks.hud.spearmace"), null, 0xFFFFAA00);
		if (AirStrike.elytraActive()) hudLine(lines, Component.translatable("pvptricks.hud.backstab"), null, 0xFFFF5555);
		if (ElytraEscape.active()) hudLine(lines, Component.translatable("pvptricks.hud.escape"), null, 0xFFCC99FF);
		if (config.edgeJump) hudLine(lines, Component.translatable("pvptricks.hud.edge"), null, 0xFF77DDFF);
		if (config.jumpCheck) hudLine(lines, Component.translatable("pvptricks.hud.jumpcheck"), null, 0xFF55FF55);
		if (config.esp) hudLine(lines, Component.translatable("pvptricks.hud.esp"), null, 0xFFFF5555);
		if (Easy360.active()) hudLine(lines, Component.translatable("pvptricks.hud.e360"), null, 0xFFFFFFFF);
		if (config.autoSprint) hudLine(lines, Component.translatable("pvptricks.name.autosprint"), null, 0xFF77DDFF);
		if (config.scaffold) hudLine(lines, Component.translatable("pvptricks.hud.scaffold", config.scaffoldMode.label()), null, 0xFFFFAA00);
		if (Freecam.active()) hudLine(lines, Component.translatable("pvptricks.name.freecam"), null, 0xFFCC99FF);
		if (Freelook.active()) hudLine(lines, Component.translatable("pvptricks.name.freelook"), null, 0xFFCC99FF);
		if (config.storageEsp) hudLine(lines, Component.translatable("pvptricks.hud.storageesp", StorageEsp.count()), null, 0xFFFFAA00);
		if (config.itemEsp) hudLine(lines, Component.translatable("pvptricks.name.itemesp"), null, 0xFF55FFFF);
		if (config.antiMiss) hudLine(lines, Component.translatable("pvptricks.name.antimiss"), null, 0xFFFF5555);
		if (config.fullbright) hudLine(lines, Component.translatable("pvptricks.name.fullbright"), null, 0xFFFFFF55);
		if (config.autoTotem) hudLine(lines, Component.translatable("pvptricks.name.autototem"), null, 0xFFFFD700);
		if (config.autoPearl) hudLine(lines, Component.translatable("pvptricks.name.autopearl"), null, 0xFF55DDAA);
		if (config.bridgeAssist) hudLine(lines, Component.translatable("pvptricks.name.bridgeassist"), null, 0xFFFFAA00);
		if (config.triggerBot) {
			hudLine(lines, TriggerBot.spam() ? Component.translatable("pvptricks.hud.trigger.spam", config.triggerCps)
					: Component.translatable("pvptricks.name.trigger"), null, 0xFFFF5555);
		}
		if (config.pearlFollow) hudLine(lines, Component.translatable("pvptricks.name.pearlfollow"), null, 0xFF55DDAA);
		if (config.autoCrystal) hudLine(lines, Component.translatable("pvptricks.name.autocrystal"), null, 0xFFFF77CC);
		if (config.antiWeb) hudLine(lines, Component.translatable("pvptricks.name.antiweb"), null, 0xFFEEEEEE);
		if (config.autoShield) hudLine(lines, Component.translatable("pvptricks.name.autoshield"), null, 0xFF5599FF);
		if (config.autoRefill) hudLine(lines, Component.translatable("pvptricks.name.refill"), null, 0xFF55DDAA);
		if (config.autoArmor) hudLine(lines, Component.translatable("pvptricks.name.autoarmor"), null, 0xFF9FB8D0);
		if (config.blockClutch) hudLine(lines, Component.translatable("pvptricks.name.clutch"), null, 0xFF7FE07F);
		if (config.bowAim) hudLine(lines, Component.translatable("pvptricks.name.bowaim"), null, 0xFFFFAA33);
		if (config.autoGapple) hudLine(lines, Component.translatable("pvptricks.name.gapple"), null, 0xFFFFD700);
		if (config.maceAlarm) hudLine(lines, Component.translatable("pvptricks.name.macealarm"), null, 0xFFFF7F3F);
		if (config.killFx) hudLine(lines, Component.translatable("pvptricks.name.killfx"), null, 0xFFFF9FCF);
		if (config.chatLog) hudLine(lines, Component.translatable("pvptricks.name.chatlog"), null, 0xFFAAAAAA);
		if (config.webAuto) hudLine(lines, Component.translatable("pvptricks.name.web"), null, 0xFFEEEEEE);
		if (Zoom.active()) hudLine(lines, Component.translatable("pvptricks.name.zoom"), null, 0xFFFFFFFF);
		if (ProxyNet.active(Minecraft.getInstance())) hudLine(lines, Component.translatable("pvptricks.name.proxy"), null, 0xFF55FF55);
		if (config.blockEsp) hudLine(lines, Component.translatable("pvptricks.hud.blockesp", BlockEsp.count()), null, 0xFF4BE3FF);

		return lines;
	}

	/** @param always null dla zwykłych przełączników, inaczej: na stałe (true) albo na jeden hit (false). */
	private static void hudLine(List<HudPanels.Line> lines, MutableComponent text, Boolean always, int color) {
		if (always != null) {
			text = text.append(" ").append(Component.translatable(always ? "pvptricks.hud.always" : "pvptricks.hud.once"));
		}
		lines.add(new HudPanels.Line(text, color));
	}
}
