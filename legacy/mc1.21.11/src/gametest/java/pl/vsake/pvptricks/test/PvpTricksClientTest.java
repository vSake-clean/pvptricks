package pl.vsake.pvptricks.test;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.block.Blocks;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.vehicle.TntMinecartEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import org.lwjgl.glfw.GLFW;
import pl.vsake.pvptricks.Config;
import pl.vsake.pvptricks.PvpTricksMod;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/**
 * Odpala prawdziwego klienta z modem w świecie testowym i mierzy po stronie serwera,
 * co faktycznie zrobiły pakiety wysłane przez mod.
 */
public class PvpTricksClientTest implements FabricClientGameTest {
	private record Ev(long tick, String type, double x, double z, double vx, double vz, float amount, int regen) {
	}

	private static final List<Ev> EVENTS = Collections.synchronizedList(new ArrayList<>());
	private static volatile int tntCartsSeen;
	private static volatile int fireworksSeen;
	private static final List<DummyPlayer> DUMMIES = new java.util.concurrent.CopyOnWriteArrayList<>();
	private static final java.util.Set<String> RAILS_SEEN = Collections.synchronizedSet(new java.util.TreeSet<>());

	static {
		// Na wolnej maszynie (programowe renderowanie) klatka trwa dłużej niż tick i serwer, stale "spóźniony",
		// przestaje obsługiwać wczytywanie chunków. Wolniejsze ticki dają mu zapas; logika gry liczy się w tickach.
		net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents.SERVER_STARTED.register(
				server -> server.getTickManager().setTickRate(Float.parseFloat(System.getProperty("pvptricks.test.tickRate", "5"))));
		ServerTickEvents.END_SERVER_TICK.register(server -> {
			long tick = server.getTicks();
			for (ServerWorld world : server.getWorlds()) {
				for (Entity entity : world.iterateEntities()) {
					if (entity.isAlive() && entity.getCommandTags().contains("t")) {
						EVENTS.add(new Ev(tick, "target", entity.getX(), entity.getZ(),
								entity.getVelocity().x, entity.getVelocity().z,
								entity instanceof LivingEntity living ? living.getHealth() : 0f, entity.timeUntilRegen));
					}
				}
			}
			// Gracza bez połączenia nikt nie tickuje - robimy to za jego nieistniejącego klienta.
			for (DummyPlayer dummy : DUMMIES) {
				if (!dummy.isRemoved()) dummy.playerTick();
			}
			// Tor znika w wybuchu po 1-2 tickach, więc łapiemy go na bieżąco.
			for (BlockPos pos : BlockPos.iterate(-3, 200, -1, 3, 200, 8)) {
				if (server.getOverworld().getBlockState(pos).isOf(Blocks.RAIL)) RAILS_SEEN.add(pos.toShortString());
			}
			for (ServerPlayerEntity player : server.getPlayerManager().getPlayerList()) {
				EVENTS.add(new Ev(tick, "player", player.getX(), player.getZ(),
						player.getVelocity().x, player.getVelocity().z, player.getAttackCooldownProgress(0f),
						player.getInventory().getSelectedSlot()));
			}
		});
		ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) -> {
			if (entity.getCommandTags().contains("t")) {
				long tick = entity.getEntityWorld().getServer().getTicks();
				EVENTS.add(new Ev(tick, "dmg:" + source.getName(),
						entity.getX(), entity.getZ(), 0, 0, amount, entity.timeUntilRegen));
				if (source.getAttacker() instanceof ServerPlayerEntity attacker) {
					// czym serwer widzi atak: przedmiot w ręce atakującego w chwili hitu
					EVENTS.add(new Ev(tick, "atk:" + net.minecraft.registry.Registries.ITEM.getId(
							attacker.getMainHandStack().getItem()).getPath(), 0, 0, 0, 0, amount, attacker.isSprinting() ? 1 : 0));
				}
			}
			return true;
		});
		net.fabricmc.fabric.api.event.player.AttackEntityCallback.EVENT.register((player, world, hand, entity, hit) -> {
			if (!world.isClient()) {
				PvpTricksMod.LOGGER.info("[pvptricks-test] serwer: atak {} w {} gliding={} fall={} dyst={}",
						net.minecraft.registry.Registries.ITEM.getId(player.getMainHandStack().getItem()).getPath(),
						entity.getClass().getSimpleName(), player.isGliding(), player.fallDistance,
						Math.sqrt(entity.getBoundingBox().squaredMagnitude(player.getEyePos())));
			}
			return net.minecraft.util.ActionResult.PASS;
		});
		ServerEntityEvents.ENTITY_LOAD.register((entity, world) -> {
			if (entity instanceof TntMinecartEntity) tntCartsSeen++;
			if (entity instanceof net.minecraft.entity.projectile.FireworkRocketEntity) fireworksSeen++;
		});
	}

	/**
	 * Prawdziwy serwerowy gracz bez połączenia - cel do testów tarczy. Topór wyłącza tarczę tylko graczom
	 * (PlayerEntity.takeShieldHit), więc mob się do tego nie nadaje.
	 */
	private static final class DummyPlayer extends ServerPlayerEntity {
		DummyPlayer(net.minecraft.server.MinecraftServer server, ServerWorld world) {
			super(server, world, new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(), "cel"),
					net.minecraft.network.packet.c2s.common.SyncedClientOptions.createDefault());
		}

		@Override
		public boolean isInvulnerableTo(ServerWorld world, net.minecraft.entity.damage.DamageSource source) {
			return false; // bazowa wersja odmawia obrażeń graczowi bez otwartego połączenia
		}
	}

	private final List<String> report = new ArrayList<>();
	private int failures;
	private ClientGameTestContext ctx;
	private TestServerContext server;

	@Override
	public void runTest(ClientGameTestContext context) {
		ctx = context;
		// Jak najlżej: test ma działać także na programowym renderowaniu (xvfb).
		context.runOnClient(client -> {
			client.options.getViewDistance().setValue(2);
			client.options.getSimulationDistance().setValue(5);
			client.options.getMenuBackgroundBlurriness().setValue(0);
			client.options.getCloudRenderMode().setValue(net.minecraft.client.option.CloudRenderMode.OFF);
			client.options.getParticles().setValue(net.minecraft.particle.ParticlesMode.MINIMAL);
		});
		String onlyMenu = System.getProperty("pvptricks.test.only", "");
		if (onlyMenu.isEmpty() || onlyMenu.contains("sky")) {
			// Droga Mleczna liczy się w tle kilka sekund, potem płynnie się pojawia.
			ctx.waitTicks(300);
			note("menu główne, zrzut: " + ctx.takeScreenshot("pvptricks-menu-cosmic"));
			check("kosmiczne menu bez błędu shadera", !ctx.computeOnClient(c -> pl.vsake.pvptricks.CosmicSky.broken()), null);
		}
		// Ekran ładowania świata też rysuje tło menu; na llvmpipe kosmos tak spowalnia klatki, że serwer
		// w trybie lockstep nie dochodzi do generowania chunków ("Preparing spawn area: 16%").
		ctx.runOnClient(c -> PvpTricksMod.config.menuCosmic = false);
		try (TestSingleplayerContext singleplayer = context.worldBuilder().adjustSettings(creator -> {
			creator.setGameMode(net.minecraft.client.gui.screen.world.WorldCreator.Mode.CREATIVE);
			creator.setGenerateStructures(false);
			creator.getNormalWorldTypes().stream()
					.filter(type -> type.preset() != null && type.preset().matchesKey(net.minecraft.world.gen.WorldPresets.FLAT))
					.findFirst().ifPresent(creator::setWorldType);
		}).create()) {
			server = singleplayer.getServer();
			singleplayer.getClientWorld().waitForChunksRender();
			server.runCommand("gamemode creative @a");
			server.runCommand("gamerule doMobSpawning false");
			server.runCommand("fill -8 199 -8 8 199 14 minecraft:stone");
			server.runCommand("fill -8 200 -8 8 205 14 minecraft:air");
			ctx.waitTicks(5);
			note("cursorLocked=" + ctx.computeOnClient(c -> c.mouse.isCursorLocked())
					+ " screen=" + ctx.computeOnClient(c -> String.valueOf(c.currentScreen)));
			try {
				String only = System.getProperty("pvptricks.test.only", "");
				if (only.isEmpty() || only.contains("gui")) settingsScreenTest();
				if (only.isEmpty() || only.contains("sky")) skyTest();
				if (only.isEmpty() || only.contains("hud")) hudEditTest();
				if (only.isEmpty() || only.contains("kb")) knockbackTests();
				if (only.isEmpty() || only.contains("tick")) tickHitTests();
				if (only.isEmpty() || only.contains("shield")) shieldTimingTest();
				if (only.isEmpty() || only.contains("swap")) attributeSwapTest();
				if (only.isEmpty() || only.contains("lunge")) lungeSwapTest();
				if (only.isEmpty() || only.contains("ldir")) lungeDisplacementTest();
				if (only.isEmpty() || only.contains("crit")) critTimingTest();
				if (only.isEmpty() || only.contains("axe")) shieldBreakTests();
				if (only.isEmpty() || only.contains("cart")) cartBowTest();
				if (only.isEmpty() || only.contains("void")) kbAutoTest();
				if (only.isEmpty() || only.contains("mlg")) mlgTest();
				if (only.isEmpty() || only.contains("escape")) escapeTest();
				if (only.isEmpty() || only.contains("dtap")) doubleTapTest();
				if (only.isEmpty() || only.contains("spearmace")) spearMaceTest();
				if (only.isEmpty() || only.contains("automace")) autoMaceTest();
				if (only.isEmpty() || only.contains("backstab")) backstabTest();
				if (only.isEmpty() || only.contains("aim")) aimTest();
				if (only.isEmpty() || only.contains("friends")) friendsEspTest();
				if (only.isEmpty() || only.contains("edge")) edgeJumpTest();
				if (only.isEmpty() || only.contains("jumpcheck")) jumpCheckTest();
				if (only.isEmpty() || only.contains("neo")) neoTest();
				if (only.isEmpty() || only.contains("bedpearl")) bedPearlTest();
			} catch (Throwable t) {
				failures++;
				note("EXCEPTION " + t);
				PvpTricksMod.LOGGER.error("test crashed", t);
			}
		} finally {
			StringBuilder out = new StringBuilder();
			for (String line : report) out.append(line).append('\n');
			out.append(failures == 0 ? "RESULT: ALL PASSED" : "RESULT: " + failures + " FAILED").append('\n');
			try {
				Files.writeString(Path.of("pvptricks-test-report.txt"), out.toString());
			} catch (Exception ignored) {
			}
			PvpTricksMod.LOGGER.info("\n===== PVPTRICKS TEST REPORT =====\n{}", out);
		}
		if (failures > 0) throw new AssertionError(failures + " pvptricks checks failed, see pvptricks-test-report.txt");
	}

	// ------------------------------------------------------------------ scenariusze

	/** Kosmiczne niebo: zorza, księżyc w pełni i w kwadrze, ClickGUI z kosmicznym tłem, czarna dziura w Endzie (zrzuty). */
	private void skyTest() {
		server.runCommand("time set 18000");
		server.runCommand("tp @a 0 200 0 180 -15");
		ctx.waitTicks(40);
		note("noc, północ z zorzą, zrzut: " + ctx.takeScreenshot("pvptricks-sky-north"));
		server.runCommand("tp @a 0 200 0 180 -90");
		ctx.waitTicks(10);
		note("pełnia w zenicie, zrzut: " + ctx.takeScreenshot("pvptricks-sky-moon"));
		server.runCommand("time set 66000");
		ctx.waitTicks(10);
		note("księżyc w kwadrze, zrzut: " + ctx.takeScreenshot("pvptricks-sky-moon-quarter"));
		server.runCommand("tp @a 0 200 0 180 -15");
		ctx.getInput().pressKey(GLFW.GLFW_KEY_RIGHT_SHIFT);
		ctx.waitTicks(10);
		note("ClickGUI z kosmicznym tłem, zrzut: " + ctx.takeScreenshot("pvptricks-sky-gui"));
		ctx.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE);
		ctx.waitTicks(3);
		// Czarna dziura wisi na zachodzie, ok. 20° nad horyzontem (CosmicBake.HOLE_DIR). Wysoko nad wyspami,
		// bo na wysokości spawnu (y 49) przy x 100 jest już end stone wyspy głównej. Platforma dopiero po
		// pierwszym teleporcie: wcześniej chunki Endu nie są wczytane i fill nic nie stawia.
		server.runCommand("execute in minecraft:the_end run tp @a 100 120 0 82.6 -21");
		ctx.waitTicks(10);
		server.runCommand("execute in minecraft:the_end run fill 98 119 -2 102 119 2 minecraft:obsidian");
		server.runCommand("execute in minecraft:the_end run tp @a 100 120 0 82.6 -21");
		ctx.waitTicks(80);
		// Smok żyje: gra daje gęstą mgłę i bez CosmicSky.forcesEndSky nie rysowałaby nieba wcale.
		note("End z czarną dziurą (smok żyje), zrzut: " + ctx.takeScreenshot("pvptricks-sky-end"));
		server.runCommand("execute in minecraft:the_end run kill @e[type=minecraft:ender_dragon]");
		ctx.waitTicks(60);
		note("End z czarną dziurą (bez smoka), zrzut: " + ctx.takeScreenshot("pvptricks-sky-end-clear"));
		check("kosmiczne niebo bez błędu shadera", !ctx.computeOnClient(c -> pl.vsake.pvptricks.CosmicSky.broken()), null);
		server.runCommand("execute in minecraft:overworld run tp @a 0 200 0 0 0");
		server.runCommand("time set 1000");
		ctx.waitTicks(40);
	}

	private void settingsScreenTest() {
		ctx.getInput().pressKey(GLFW.GLFW_KEY_RIGHT_SHIFT);
		ctx.waitTicks(3);
		boolean gui = ctx.computeOnClient(c -> c.currentScreen instanceof pl.vsake.pvptricks.ClickGuiScreen);
		check("prawy Shift otwiera ClickGUI", gui, null);
		if (gui) {
			ctx.waitTicks(10);
			note("ClickGUI, zrzut: " + ctx.takeScreenshot("pvptricks-clickgui"));
			set(c -> c.kbAlways = false);
			double[] kb = ctx.computeOnClient(c -> ((pl.vsake.pvptricks.ClickGuiScreen) c.currentScreen).moduleCenter("pvptricks.name.kb"));
			check("ClickGUI ma moduł Knockback displacement", kb != null, null);
			if (kb != null) {
				double scale = ctx.computeOnClient(c -> c.getWindow().getScaleFactor());
				ctx.getInput().setCursorPos(kb[0] * scale, kb[1] * scale);
				ctx.getInput().pressMouse(GLFW.GLFW_MOUSE_BUTTON_LEFT);
				ctx.waitTicks(3);
				check("LPM na module włącza go", ctx.computeOnClient(c -> pl.vsake.pvptricks.PvpTricksMod.config.kbAlways), null);
				ctx.getInput().pressMouse(GLFW.GLFW_MOUSE_BUTTON_RIGHT);
				ctx.waitTicks(10);
				note("ClickGUI z rozwiniętym modułem, zrzut: " + ctx.takeScreenshot("pvptricks-clickgui-open"));
				set(c -> c.kbAlways = false);
			}
			ctx.runOnClient(c -> c.setScreen(new pl.vsake.pvptricks.SettingsScreen(c.currentScreen)));
			ctx.waitTicks(2);
		}
		boolean open = ctx.computeOnClient(c -> c.currentScreen instanceof pl.vsake.pvptricks.SettingsScreen);
		check("klasyczne menu otwiera się z ClickGUI", open, null);
		if (open) {
			int[] size = ctx.computeOnClient(c -> new int[] {c.currentScreen.width, c.currentScreen.height});
			for (int page = 0; page < pl.vsake.pvptricks.SettingsScreen.PAGES; page++) {
				int index = page;
				ctx.runOnClient(c -> ((pl.vsake.pvptricks.SettingsScreen) c.currentScreen).showPage(index));
				ctx.waitTicks(2);
				int[] bounds = ctx.computeOnClient(c -> {
					int lowest = 0, widgets = 0;
					for (var e : c.currentScreen.children()) {
						if (e instanceof net.minecraft.client.gui.widget.ClickableWidget widget) {
							lowest = Math.max(lowest, widget.getBottom());
							widgets++;
						}
					}
					return new int[] {lowest, widgets};
				});
				note("GUI " + size[0] + "x" + size[1] + " strona " + (page + 1) + ": " + bounds[1]
						+ " kontrolek, najniższa kończy się na y=" + bounds[0]
						+ ", zrzut: " + ctx.takeScreenshot("pvptricks-settings-" + (page + 1)));
				check("strona " + (page + 1) + ": wszystkie przyciski mieszczą się na ekranie",
						bounds[0] <= size[1] && bounds[1] >= 8, null);
			}
			ctx.runOnClient(c -> ((pl.vsake.pvptricks.SettingsScreen) c.currentScreen).showPage(0));
			ctx.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE);
			ctx.waitTicks(3);
			ctx.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE);
			ctx.waitTicks(3);
			check("Esc zamyka GUI", ctx.computeOnClient(c -> c.currentScreen == null), null);
		}
	}

	/** Panel bindów: pokazuje bindy, a na ekranie "Przesuń HUD" daje się przeciągnąć myszą. */
	private void hudEditTest() {
		resetConfig();
		set(c -> { c.hudShowBinds = true; c.hudShowStatus = true; c.hudBindsX = 0f; c.hudBindsY = 0.12f; c.mlg = true;
			c.hudBindsScale = 1f; c.hudHiddenBinds.clear(); });
		java.util.List<String> binds = ctx.computeOnClient(c -> pl.vsake.pvptricks.HudPanels.bindLines().stream().map(l -> l.text().getString()).toList());
		note("panel bindów: " + binds);
		check("panel bindów ma linie z klawiszami", binds.size() >= 10 && binds.stream().allMatch(l -> l.startsWith("[")), null);
		ctx.runOnClient(c -> c.setScreen(new pl.vsake.pvptricks.HudEditScreen(null)));
		ctx.waitTicks(3);
		// Rect panelu w pikselach GUI, skala, by przeliczyć na piksele okna.
		double[] r = ctx.computeOnClient(c -> {
			var lines = pl.vsake.pvptricks.HudPanels.bindLines();
			var rect = pl.vsake.pvptricks.HudPanels.rect(pl.vsake.pvptricks.HudPanels.Panel.BINDS, lines, c.textRenderer,
					c.getWindow().getScaledWidth(), c.getWindow().getScaledHeight());
			return new double[] {rect.x(), rect.y(), rect.w(), rect.h(), c.getWindow().getScaleFactor(), c.getWindow().getScaledWidth(), c.getWindow().getScaledHeight()};
		});
		note("panel bindów przed: x=" + r[0] + " y=" + r[1] + " w=" + r[2] + " h=" + r[3] + " skala " + r[4]);
		double scale = r[4];
		double grabX = r[0] + 5, grabY = r[1] + 3;
		ctx.getInput().setCursorPos(grabX * scale, grabY * scale);
		ctx.waitTicks(1);
		ctx.getInput().holdMouse(GLFW.GLFW_MOUSE_BUTTON_LEFT);
		ctx.waitTicks(1);
		double targetX = r[5] - r[2] - 20; // prawa strona ekranu
		for (int i = 1; i <= 5; i++) {
			ctx.getInput().setCursorPos((grabX + (targetX + 5 - grabX) * i / 5) * scale, (grabY + 20.0 * i / 5) * scale);
			ctx.waitTicks(1);
		}
		ctx.getInput().releaseMouse(GLFW.GLFW_MOUSE_BUTTON_LEFT);
		ctx.waitTicks(2);

		// Kółko w dół nad panelem: mniejszy o 3 x 10%. Panel przy prawej dolnej krawędzi kurczy się do niej,
		// więc kursor stoi przy jego prawym dolnym rogu.
		double[] moved = ctx.computeOnClient(c -> {
			var rect = pl.vsake.pvptricks.HudPanels.rect(pl.vsake.pvptricks.HudPanels.Panel.BINDS, pl.vsake.pvptricks.HudPanels.bindLines(true),
					c.textRenderer, c.getWindow().getScaledWidth(), c.getWindow().getScaledHeight());
			return new double[] {rect.x() + rect.w() - 6, rect.y() + rect.h() - 4};
		});
		ctx.getInput().setCursorPos(moved[0] * scale, moved[1] * scale);
		ctx.waitTicks(1);
		for (int i = 0; i < 3; i++) {
			ctx.getInput().scroll(-1);
			ctx.waitTicks(1);
		}
		double[] small = ctx.computeOnClient(c -> {
			var rect = pl.vsake.pvptricks.HudPanels.rect(pl.vsake.pvptricks.HudPanels.Panel.BINDS, pl.vsake.pvptricks.HudPanels.bindLines(true),
					c.textRenderer, c.getWindow().getScaledWidth(), c.getWindow().getScaledHeight());
			return new double[] {PvpTricksMod.config.hudBindsScale, rect.x(), rect.y(), rect.w(), rect.h()};
		});
		note("po 3 x kółko w dół: skala " + small[0] + ", panel w=" + small[3] + " h=" + small[4]);
		check("kółko myszy zmniejsza panel bindów", Math.abs(small[0] - 0.7) < 0.01 && small[4] < r[3] * 0.75, null);

		// Prawy przycisk na pierwszej linii (bind GUI): chowa ją.
		ctx.getInput().setCursorPos((small[1] + 4) * scale, (small[2] + 2) * scale);
		ctx.waitTicks(1);
		ctx.getInput().pressMouse(GLFW.GLFW_MOUSE_BUTTON_RIGHT);
		ctx.waitTicks(2);
		java.util.List<String> hidden = ctx.computeOnClient(c -> java.util.List.copyOf(PvpTricksMod.config.hudHiddenBinds));
		int visible = ctx.computeOnClient(c -> pl.vsake.pvptricks.HudPanels.bindLines().size());
		note("schowane bindy: " + hidden + ", w grze widać " + visible + " z " + binds.size());
		check("prawy przycisk chowa bind z panelu", hidden.equals(java.util.List.of("key.pvptricks.gui")) && visible == binds.size() - 1, null);

		float[] anchor = ctx.computeOnClient(c -> new float[] {PvpTricksMod.config.hudBindsX, PvpTricksMod.config.hudBindsY});
		note("kotwica po przeciągnięciu: " + anchor[0] + ", " + anchor[1] + ", zrzut: " + ctx.takeScreenshot("pvptricks-hud-edit"));
		check("przeciągnięcie przeniosło panel na prawą stronę", anchor[0] > 0.8f, null);
		ctx.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE);
		ctx.waitTicks(3);
		check("Esc zamyka ekran HUD", ctx.computeOnClient(c -> c.currentScreen == null), null);
		boolean saved = ctx.computeOnClient(c -> {
			Config loaded = Config.load();
			return Math.abs(loaded.hudBindsX - PvpTricksMod.config.hudBindsX) < 1e-4 && loaded.hudShowBinds
					&& Math.abs(loaded.hudBindsScale - 0.7f) < 0.01f && loaded.hudHiddenBinds.contains("key.pvptricks.gui");
		});
		check("pozycja panelu zapisana w configu", saved, null);
		note("HUD w grze, zrzut: " + ctx.takeScreenshot("pvptricks-hud-game"));
		set(c -> { c.hudBindsScale = 1f; c.hudHiddenBinds.clear(); c.hudShowBinds = false; });
		resetConfig();
	}

	private void knockbackTests() {
		resetConfig();
		give(0, "minecraft:stick[minecraft:enchantments={\"minecraft:knockback\":2}]");
		give(1, "minecraft:air");

		// Gracz stoi w (0.5, 0.5) i patrzy na +Z; "lewo" to +X, "prawo" to -X.
		double[] v = hit("baseline: Knockback II, nic nie uzbrojone", () -> { });
		check("baseline leci prosto (+Z)", v[1] > 0.5 && Math.abs(v[0]) < 0.1, v);

		v = hit("Knockback II + Mysz 5 (LEWO, bez wymuszania sprintu)", () -> {
			set(c -> { c.kbForceSprint = false; c.direction = Config.Direction.LEFT; });
			ctx.getInput().pressMouse(GLFW.GLFW_MOUSE_BUTTON_5); // knockback displacement: Mysz 5
			ctx.waitTicks(2);
			check("Mysz 5 uzbroiła technikę", ctx.computeOnClient(c -> PvpTricksMod.kbArmed), null);
		});
		check("KB II uzbrojone -> leci w lewo (+X)", v[0] > 0.7 && v[0] > Math.abs(v[1]) * 2, v);
		check("po hicie technika rozbrojona", !ctx.computeOnClient(c -> PvpTricksMod.kbArmed), null);

		give(0, "minecraft:air");
		v = hit("goła ręka z miejsca, bez wymuszania sprintu (odtworzenie zgłoszenia)", () -> {
			set(c -> c.kbForceSprint = false);
			ctx.runOnClient(c -> PvpTricksMod.kbArmed = true);
		});
		check("bez sprintu i bez Knockback kierunek się NIE zmienia", Math.abs(v[0]) < 0.05 && v[1] > 0.2, v);

		v = hit("goła ręka z miejsca, wymuszony sprint, LEWO", () -> {
			set(c -> { c.kbForceSprint = true; c.direction = Config.Direction.LEFT; });
			ctx.runOnClient(c -> PvpTricksMod.kbArmed = true);
		});
		check("wymuszony sprint -> leci w lewo (+X)", v[0] > 0.3, v);

		v = hit("wymuszony sprint, PRAWO", () -> {
			set(c -> c.direction = Config.Direction.RIGHT);
			ctx.runOnClient(c -> PvpTricksMod.kbArmed = true);
		});
		check("PRAWO -> leci w -X", v[0] < -0.3, v);

		v = hit("wymuszony sprint, DO SIEBIE", () -> {
			set(c -> c.direction = Config.Direction.TOWARD);
			ctx.runOnClient(c -> PvpTricksMod.kbArmed = true);
		});
		check("DO SIEBIE -> leci w -Z (w stronę gracza)", v[1] < -0.1 && Math.abs(v[0]) < 0.05, v);

		v = hit("Shift+Mysz 5 (na stałe), własny kąt 45°", () -> {
			set(c -> { c.direction = Config.Direction.CUSTOM; c.customAngle = 45; });
			ctx.getInput().holdShift();
			ctx.waitTicks(2);
			ctx.getInput().pressMouse(GLFW.GLFW_MOUSE_BUTTON_5); // knockback displacement: Mysz 5
			ctx.waitTicks(2);
			ctx.getInput().releaseShift();
			ctx.waitTicks(1);
			check("Shift+Mysz 5 włączył tryb na stałe", ctx.computeOnClient(c -> PvpTricksMod.config.kbAlways), null);
		});
		check("kąt 45° w prawo -> składowa -X", v[0] < -0.2, v);
		v = hit("drugi hit w trybie na stałe (bez ponownego uzbrajania)", () -> { });
		check("tryb na stałe działa przy kolejnym hicie", v[0] < -0.2, v);

		boolean sprinting = server.computeOnServer(s -> s.getPlayerManager().getPlayerList().get(0).isSprinting());
		check("serwer nie zostaje z włączonym sprintem po wymuszeniu", !sprinting, null);
	}

	private void tickHitTests() {
		resetConfig();
		give(0, "minecraft:iron_sword");
		for (Config.TickMode mode : Config.TickMode.values()) {
			summonTarget(true);
			set(c -> {
				c.tickSync = true;
				c.tickMode = mode;
				c.kbAlways = true;
				c.kbForceSprint = true;
				c.direction = Config.Direction.LEFT;
			});
			ctx.waitTicks(25);
			long from = lastTick();
			ctx.getInput().holdMouse(GLFW.GLFW_MOUSE_BUTTON_LEFT);
			ctx.waitTicks(90);
			ctx.getInput().releaseMouse(GLFW.GLFW_MOUSE_BUTTON_LEFT);
			ctx.waitTicks(3);

			List<Ev> events = eventsSince(from);
			long lastFire = Long.MIN_VALUE;
			int hits = 0, inIframes = 0, clean = 0;
			StringBuilder offsets = new StringBuilder();
			for (Ev ev : events) {
				// regen > 10 w chwili próby obrażeń = trwają i-frame'y; realny tick ognia to ten bez i-frame'ów
				if (ev.type.equals("dmg:onFire") && ev.regen <= 10) lastFire = ev.tick;
				if (ev.type.equals("dmg:player")) {
					hits++;
					if (ev.regen > 10) inIframes++; else clean++;
					offsets.append(lastFire == Long.MIN_VALUE ? "?" : String.valueOf(ev.tick - lastFire)).append(' ');
				}
			}
			note("tick sync " + mode + ": hity=" + hits + " w i-frame'ach=" + inIframes + " czyste=" + clean
					+ " | ticków po ticku ognia: " + offsets);
			if (mode == Config.TickMode.IN_TICK) {
				check("W TICKU: przytrzymanie ataku bije, i każdy hit trafia w i-frame'y po ticku ognia", hits >= 3 && clean == 0, null);
				double[] v = velocityAfterLastHit(events);
				check("W TICKU + KB LEWO: czysty odrzut w bok, bez bazowego (+Z ~ 0)", v[0] > 0.3 && Math.abs(v[1]) < 0.06, v);
			} else {
				check("MIĘDZY TICKAMI: przytrzymanie ataku bije, i żaden hit nie trafia w i-frame'y", hits >= 3 && inIframes == 0, null);
			}
		}

		// kontrola: ten sam cel bez ognia - trzymanie ataku nie robi nic ponad vanillę
		summonTarget(false);
		ctx.waitTicks(25);
		long from = lastTick();
		ctx.getInput().holdMouse(GLFW.GLFW_MOUSE_BUTTON_LEFT);
		ctx.waitTicks(40);
		ctx.getInput().releaseMouse(GLFW.GLFW_MOUSE_BUTTON_LEFT);
		ctx.waitTicks(3);
		long hits = eventsSince(from).stream().filter(ev -> ev.type.equals("dmg:player")).count();
		check("cel bez ognia: przytrzymanie daje 1 zwykły hit (vanilla)", hits == 1, new double[] {hits, 0});
	}

	private void shieldTimingTest() {
		resetConfig();
		give(0, "minecraft:iron_sword");
		summonTarget(false, true);
		set(c -> c.shieldTiming = true);
		setBlocking(true);
		ctx.waitTicks(25);

		shieldDiag("przed atakiem");
		long from = lastTick();
		ctx.getInput().holdMouse(GLFW.GLFW_MOUSE_BUTTON_LEFT);
		ctx.waitTicks(40);
		long attempts = eventsSince(from).stream().filter(ev -> ev.type.equals("dmg:player")).count();
		shieldDiag("po 40 tickach trzymania");
		check("tarcza trzymana w górze: przytrzymanie ataku nie bije w tarczę", attempts == 0, new double[] {attempts, 0});

		// przeciwnik "klika tarczę": 6 ticków opuszczona, 10 ticków podniesiona
		from = lastTick();
		for (int i = 0; i < 8; i++) {
			setBlocking(false);
			ctx.waitTicks(6);
			setBlocking(true);
			ctx.waitTicks(10);
		}
		ctx.getInput().releaseMouse(GLFW.GLFW_MOUSE_BUTTON_LEFT);
		ctx.waitTicks(3);
		int[] result = hitsAndLanded(eventsSince(from));
		note("timing pod tarczę (spam 6/10 ticków): hity=" + result[0] + " weszło=" + result[1]);
		check("spam tarczą: mod bije i każdy hit omija tarczę", result[0] >= 4 && result[1] == result[0], null);

		// kontrola: bez modułu te same kliknięcia w podniesioną tarczę są blokowane
		set(c -> c.shieldTiming = false);
		setBlocking(true);
		ctx.waitTicks(25);
		from = lastTick();
		ctx.getInput().pressMouse(GLFW.GLFW_MOUSE_BUTTON_LEFT);
		ctx.waitTicks(5);
		result = hitsAndLanded(eventsSince(from));
		check("kontrola: bez modułu hit w podniesioną tarczę jest blokowany", result[0] == 1 && result[1] == 0, null);

		// z toporem moduł nie czeka - hit w tarczę ma ją wyłączyć
		set(c -> c.shieldTiming = true);
		give(0, "minecraft:iron_axe");
		ctx.waitTicks(30);
		from = lastTick();
		ctx.getInput().pressMouse(GLFW.GLFW_MOUSE_BUTTON_LEFT);
		ctx.waitTicks(5);
		attempts = eventsSince(from).stream().filter(ev -> ev.type.equals("dmg:player")).count();
		check("topór: bije w podniesioną tarczę od razu", attempts == 1, new double[] {attempts, 0});
	}

	private void shieldDiag(String when) {
		String client = ctx.computeOnClient(c -> {
			if (!(c.crosshairTarget instanceof net.minecraft.util.hit.EntityHitResult hit)
					|| !(hit.getEntity() instanceof LivingEntity target)) {
				return "celownik nie jest na celu: " + c.crosshairTarget.getType();
			}
			return "using=" + target.isUsingItem() + " active=" + target.getActiveItem() + " useTime=" + target.getItemUseTime()
					+ " hand=" + target.getActiveHand() + " offhand=" + target.getOffHandStack()
					+ " headYaw=" + target.getHeadYaw() + " blocking=" + target.isBlocking();
		});
		String serverSide = server.computeOnServer(s -> {
			LivingEntity target = target(s);
			return target == null ? "brak" : "using=" + target.isUsingItem() + " active=" + target.getActiveItem()
					+ " useTime=" + target.getItemUseTime() + " headYaw=" + target.getHeadYaw() + " blocking=" + target.isBlocking();
		});
		note("tarcza [" + when + "] klient: " + client + " | serwer: " + serverSide);
	}

	/** @return {liczba hitów gracza, ile z nich realnie zabrało zdrowie (nie zostało zablokowanych)} */
	private static int[] hitsAndLanded(List<Ev> events) {
		int hits = 0, landed = 0;
		for (Ev ev : events) {
			if (!ev.type.equals("dmg:player")) continue;
			hits++;
			// Zdrowie sprzed hitu bierzemy z całej historii: hit bywa pierwszym zdarzeniem w oknie pomiaru.
			float before = Float.NaN, after = Float.NaN;
			synchronized (EVENTS) {
				for (Ev sample : EVENTS) {
					if (!sample.type.equals("target")) continue;
					if (sample.tick < ev.tick) before = sample.amount;
					if (sample.tick >= ev.tick && sample.tick <= ev.tick + 1) after = sample.amount;
				}
			}
			if (!Float.isNaN(before) && !Float.isNaN(after) && after < before - 0.5f) landed++;
		}
		return new int[] {hits, landed};
	}

	private void setBlocking(boolean blocking) {
		server.runOnServer(s -> {
			LivingEntity target = target(s);
			if (target == null) return;
			target.setYaw(180f);
			target.setHeadYaw(180f);
			target.setBodyYaw(180f);
			if (blocking) {
				target.setCurrentHand(net.minecraft.util.Hand.OFF_HAND);
			} else {
				target.clearActiveItem();
			}
		});
	}

	private void attributeSwapTest() {
		resetConfig();
		give(0, "minecraft:diamond_sword");
		give(1, "minecraft:stick[minecraft:enchantments={\"minecraft:fire_aspect\":2}]");
		summonTarget(false);
		set(c -> { c.slot1 = 0; c.slot2 = 1; c.returnToSlot1 = true; });
		ctx.runOnClient(c -> c.player.getInventory().setSelectedSlot(1));
		ctx.waitTicks(5);
		ctx.getInput().pressKey(GLFW.GLFW_KEY_V);
		ctx.waitTicks(30);
		check("klawisz V uzbroił swap i przełączył na slot 1",
				ctx.computeOnClient(c -> PvpTricksMod.swapArmed && c.player.getInventory().getSelectedSlot() == 0), null);
		long from = lastTick();
		ctx.getInput().pressMouse(GLFW.GLFW_MOUSE_BUTTON_LEFT);
		ctx.waitTicks(6);
		List<Ev> events = eventsSince(from);
		float damage = events.stream().filter(ev -> ev.type.equals("dmg:player")).map(Ev::amount).findFirst().orElse(-1f);
		boolean burning = server.computeOnServer(s -> target(s) != null && target(s).isOnFire());
		int slot = server.computeOnServer(s -> s.getPlayerManager().getPlayerList().get(0).getInventory().getSelectedSlot());
		note("attribute swap: obrażenia=" + damage + " cel płonie=" + burning + " slot na serwerze po hicie=" + slot);
		check("obrażenia z miecza diamentowego (7), nie z patyka (1)", Math.abs(damage - 7f) < 0.01f, null);
		check("enchant z patyka zadziałał (Fire Aspect podpalił cel)", burning, null);
		check("po hicie serwer ma z powrotem slot broni 1", slot == 0, null);
	}

	private void lungeSwapTest() {
		resetConfig();
		server.runCommand("kill @e[tag=t]");
		give(0, "minecraft:stick");
		give(1, "minecraft:air");
		give(4, "minecraft:iron_spear[minecraft:enchantments={\"minecraft:lunge\":3}]");
		ctx.runOnClient(c -> c.player.getInventory().setSelectedSlot(0));
		server.runCommand("tp @a 0.5 200 0.5 0 0");
		set(c -> c.lungeAlways = true);
		ctx.waitTicks(30);

		double[] dz = new double[3];
		for (int i = 0; i < dz.length; i++) {
			double before = playerZ();
			ctx.getInput().pressMouse(GLFW.GLFW_MOUSE_BUTTON_LEFT);
			ctx.waitTicks(8); // dużo krócej niż "timer" żelaznej włóczni
			dz[i] = playerZ() - before;
		}
		int slot = ctx.computeOnClient(c -> c.player.getInventory().getSelectedSlot());
		note(String.format(Locale.ROOT, "lunge swap: przesunięcie do przodu w 3 kliknięciach co 8 ticków: %.2f %.2f %.2f, slot po=%d",
				dz[0], dz[1], dz[2], slot));
		check("lunge działa z patykiem w ręce (pierwsze kliknięcie)", dz[0] > 0.5, null);
		check("kolejne lunge co 8 ticków też działają (brak timera włóczni)", dz[1] > 0.5 && dz[2] > 0.5, null);
		check("w ręce dalej jest patyk (slot 1)", slot == 0, null);
		set(c -> c.lungeAlways = false);
	}

	private void lungeDisplacementTest() {
		resetConfig();
		server.runCommand("kill @e[tag=t]");
		give(0, "minecraft:stick");
		give(1, "minecraft:air");
		give(4, "minecraft:iron_spear[minecraft:enchantments={\"minecraft:lunge\":3}]");

		// Gracz patrzy na +Z: "do tyłu" to -Z, "lewo" to +X, "prawo" to -X.
		double[] d = lunge("patyk w ręce, klawisz Z (1 hit), DO TYŁU", 0, () -> {
			set(c -> c.lungeDirection = Config.LungeDir.BACK);
			ctx.getInput().pressKey(GLFW.GLFW_KEY_Z);
			ctx.waitTicks(2);
			check("klawisz Z uzbroił lunge displacement", ctx.computeOnClient(c -> PvpTricksMod.ldirArmed), null);
		});
		check("DO TYŁU -> lunge niesie w -Z", d[1] < -0.5 && Math.abs(d[0]) < 0.3, d);
		check("po pchnięciu technika rozbrojona", !ctx.computeOnClient(c -> PvpTricksMod.ldirArmed), null);

		d = lunge("kontrola: nic nie uzbrojone, włócznia w ręce", 4, () -> { });
		check("bez techniki lunge niesie do przodu (+Z)", d[1] > 0.5 && Math.abs(d[0]) < 0.3, d);

		d = lunge("włócznia w ręce, na stałe, LEWO", 4, () -> set(c -> {
			c.ldirAlways = true;
			c.lungeDirection = Config.LungeDir.LEFT;
		}));
		check("LEWO -> lunge niesie w +X", d[0] > 0.5 && Math.abs(d[1]) < 0.3, d);

		d = lunge("patyk w ręce, na stałe, własny kąt 90° (w prawo)", 0, () -> set(c -> {
			c.lungeDirection = Config.LungeDir.CUSTOM;
			c.lungeAngle = 90;
		}));
		check("kąt 90° -> lunge niesie w -X", d[0] < -0.5 && Math.abs(d[1]) < 0.3, d);
		float yaw = ctx.computeOnClient(c -> c.player.getYaw());
		float serverYaw = server.computeOnServer(s -> s.getPlayerManager().getPlayerList().get(0).getYaw());
		check("kamera się nie ruszyła, a serwer ma z powrotem prawdziwy obrót",
				Math.abs(yaw) < 0.01f && Math.abs(serverYaw) < 0.01f, new double[] {yaw, serverYaw});
		check("w ręce dalej jest patyk (slot 1)", ctx.computeOnClient(c -> c.player.getInventory().getSelectedSlot()) == 0, null);
		set(c -> c.ldirAlways = false);
	}

	/** Ustawia gracza, wykonuje przygotowanie, klika i zwraca przesunięcie gracza po pchnięciu: {dx, dz}. */
	private double[] lunge(String name, int slot, Runnable prepare) {
		server.runCommand("tp @a 0.5 200 0.5 0 0");
		ctx.runOnClient(c -> c.player.getInventory().setSelectedSlot(slot));
		ctx.waitTicks(45); // pełne naładowanie także dla samej włóczni
		prepare.run();
		ctx.waitTicks(3);
		double[] before = playerPos();
		ctx.getInput().pressMouse(GLFW.GLFW_MOUSE_BUTTON_LEFT);
		ctx.waitTicks(10);
		double[] after = playerPos();
		double[] d = {after[0] - before[0], after[1] - before[1]};
		note(String.format(Locale.ROOT, "lunge displacement: %s -> dx=%.2f dz=%.2f", name, d[0], d[1]));
		return d;
	}

	private void critTimingTest() {
		resetConfig();
		give(0, "minecraft:iron_sword");
		give(1, "minecraft:air");

		for (boolean enabled : new boolean[] {false, true}) {
			summonTarget(false);
			server.runCommand("tp @a 0.5 200 0.5 0 35"); // w dół, żeby w skoku celownik nie przeleciał nad głową celu
			set(c -> c.critTiming = enabled);
			ctx.waitTicks(25);
			long from = lastTick();
			// skok, kliknięcie w trakcie wznoszenia i trzymanie przycisku do końca skoku
			ctx.getInput().holdKey(GLFW.GLFW_KEY_SPACE);
			ctx.waitTicks(2);
			ctx.getInput().holdMouse(GLFW.GLFW_MOUSE_BUTTON_LEFT);
			ctx.waitTicks(1);
			ctx.getInput().releaseKey(GLFW.GLFW_KEY_SPACE);
			ctx.waitTicks(12);
			ctx.getInput().releaseMouse(GLFW.GLFW_MOUSE_BUTTON_LEFT);
			ctx.waitTicks(8);
			List<Float> damage = eventsSince(from).stream().filter(ev -> ev.type.equals("dmg:player")).map(Ev::amount).toList();
			note("crit timing " + (enabled ? "włączony" : "wyłączony") + ": klik w trakcie wznoszenia, obrażenia hitów=" + damage
					+ " | " + attackLog(eventsSince(from)));
			if (enabled) {
				check("z modułem: hit czeka na opadanie i wchodzi jako krytyk (6 x 1.5 = 9)",
						damage.size() == 1 && Math.abs(damage.get(0) - 9f) < 0.01f, null);
			} else {
				check("kontrola bez modułu: ten sam klik to zwykły hit (6)",
						damage.size() == 1 && Math.abs(damage.get(0) - 6f) < 0.01f, null);
			}
		}

		// na ziemi moduł nie wstrzymuje kliknięć
		summonTarget(false);
		ctx.waitTicks(25);
		long from = lastTick();
		ctx.getInput().pressMouse(GLFW.GLFW_MOUSE_BUTTON_LEFT);
		ctx.waitTicks(5);
		check("na ziemi klik bije od razu", eventsSince(from).stream().filter(ev -> ev.type.equals("dmg:player")).count() == 1, null);

		// sprint: serwer nie daje krytyka w sprincie, mod zdejmuje go na czas hitu
		for (boolean drop : new boolean[] {false, true}) {
			summonTarget(false);
			set(c -> { c.critTiming = true; c.critDropSprint = drop; });
			ctx.waitTicks(25);
			server.runCommand("tp @a 0.5 203.5 0.5 0 40");
			boolean falling = waitForFall(0.5);
			from = lastTick() - 1; // pakiet z runOnClient serwer może obsłużyć jeszcze "w starym" numerze ticka
			ctx.runOnClient(c -> {
				c.getNetworkHandler().sendPacket(new net.minecraft.network.packet.c2s.play.ClientCommandC2SPacket(
						c.player, net.minecraft.network.packet.c2s.play.ClientCommandC2SPacket.Mode.START_SPRINTING));
				c.player.setSprinting(true);
				c.interactionManager.attackEntity(c.player, clientTarget(c));
			});
			boolean clientSprinting = ctx.computeOnClient(c -> c.player.isSprinting());
			ctx.waitTicks(1);
			boolean serverSprinting = server.computeOnServer(s -> s.getPlayerManager().getPlayerList().get(0).isSprinting());
			ctx.waitTicks(4);
			List<Float> damage = eventsSince(from).stream().filter(ev -> ev.type.equals("dmg:player")).map(Ev::amount).toList();
			note("crit w sprincie, zdejmowanie sprintu=" + drop + ": spadanie=" + falling + " obrażenia=" + damage
					+ " | " + attackLog(eventsSince(from))
					+ " sprint po hicie klient=" + clientSprinting + " serwer=" + serverSprinting);
			if (drop) {
				check("sprint zdjęty na czas hitu: krytyk (9)", damage.size() == 1 && Math.abs(damage.get(0) - 9f) < 0.01f, null);
				check("po hicie sprint wraca u klienta i na serwerze", clientSprinting && serverSprinting, null);
			} else {
				check("kontrola: hit w sprincie nie jest krytykiem (6)", damage.size() == 1 && Math.abs(damage.get(0) - 6f) < 0.01f, null);
			}
			ctx.runOnClient(c -> {
				c.player.setSprinting(false);
				c.getNetworkHandler().sendPacket(new net.minecraft.network.packet.c2s.play.ClientCommandC2SPacket(
						c.player, net.minecraft.network.packet.c2s.play.ClientCommandC2SPacket.Mode.STOP_SPRINTING));
			});
			ctx.waitTicks(15);
		}
	}

	private void shieldBreakTests() {
		resetConfig();
		give(0, "minecraft:iron_sword");
		give(1, "minecraft:air");
		give(3, "minecraft:iron_axe");
		give(4, "minecraft:air");
		DummyPlayer dummy = spawnDummy();
		try {
			setBlocking(true);
			ctx.waitTicks(25);
			note("cel-gracz: " + ctx.computeOnClient(c -> {
				LivingEntity target = clientTarget(c);
				return target == null ? "klient go nie widzi" : target.getClass().getSimpleName() + " using=" + target.isUsingItem()
						+ " useTime=" + target.getItemUseTime() + " pod celownikiem="
						+ (c.crosshairTarget instanceof net.minecraft.util.hit.EntityHitResult hit && hit.getEntity() == target);
			}));

			// ---- topór na tarczę
			long from = lastTick();
			ctx.getInput().pressMouse(GLFW.GLFW_MOUSE_BUTTON_LEFT);
			ctx.waitTicks(5);
			List<Ev> events = eventsSince(from);
			check("kontrola bez modułu: hit mieczem w tarczę, zablokowany, tarcza dalej w górze",
					weapons(events).equals(List.of("iron_sword")) && hitsAndLanded(events)[1] == 0 && isBlocking(dummy), null);

			set(c -> c.axeSwap = true);
			ctx.waitTicks(25);
			from = lastTick();
			ctx.getInput().pressMouse(GLFW.GLFW_MOUSE_BUTTON_LEFT);
			ctx.waitTicks(5);
			events = eventsSince(from);
			boolean cooldown = server.computeOnServer(s -> dummy.getItemCooldownManager().isCoolingDown(dummy.getOffHandStack()));
			note("topór na tarczę: serwer widzi hit bronią " + weapons(events) + ", cel trzyma tarczę=" + isBlocking(dummy)
					+ ", tarcza na cooldownie=" + cooldown);
			check("hit w podniesioną tarczę poszedł toporem", weapons(events).equals(List.of("iron_axe")), null);
			check("tarcza gracza została wyłączona", !isBlocking(dummy) && cooldown, null);
			check("po hicie w ręce znów miecz (klient i serwer)", ctx.computeOnClient(c -> c.player.getInventory().getSelectedSlot()) == 0
					&& server.computeOnServer(s -> s.getPlayerManager().getPlayerList().get(0).getInventory().getSelectedSlot()) == 0, null);

			ctx.waitTicks(25);
			from = lastTick();
			ctx.getInput().pressMouse(GLFW.GLFW_MOUSE_BUTTON_LEFT);
			ctx.waitTicks(5);
			events = eventsSince(from);
			note("hit po wyłączeniu tarczy: " + attackLog(events) + " weszło=" + hitsAndLanded(events)[1] + " cel trzyma tarczę=" + isBlocking(dummy));
			check("kolejny hit (tarcza opuszczona) idzie mieczem i wchodzi",
					weapons(events).equals(List.of("iron_sword")) && hitsAndLanded(events)[1] == 1, null);

			// ---- timing pod tarczę razem z toporem: nie czeka, tylko zbija tarczę
			set(c -> c.shieldTiming = true);
			setBlocking(true);
			ctx.waitTicks(25);
			from = lastTick();
			ctx.getInput().holdMouse(GLFW.GLFW_MOUSE_BUTTON_LEFT);
			ctx.waitTicks(8);
			ctx.getInput().releaseMouse(GLFW.GLFW_MOUSE_BUTTON_LEFT);
			ctx.waitTicks(3);
			events = eventsSince(from);
			note("timing pod tarczę + topór: bronie hitów " + weapons(events) + ", cel trzyma tarczę=" + isBlocking(dummy));
			check("timing pod tarczę + topór: od razu hit toporem, tarcza wyłączona",
					!weapons(events).isEmpty() && weapons(events).get(0).equals("iron_axe") && !isBlocking(dummy), null);

			// ---- stun slam
			give(0, "minecraft:mace");
			for (boolean enabled : new boolean[] {false, true}) {
				set(c -> { c.shieldTiming = false; c.axeSwap = false; c.stunSlam = enabled; });
				server.runCommand("tp @a 0.5 200 0.5 0 0");
				setBlocking(true);
				ctx.waitTicks(45);
				float healthBefore = server.computeOnServer(s -> dummy.getHealth());
				server.runCommand("tp @a 0.5 206.5 1.3 0 60");
				boolean falling = waitForFall(2.5);
				from = lastTick() - 1;
				ctx.runOnClient(c -> c.interactionManager.attackEntity(c.player, clientTarget(c)));
				ctx.waitTicks(6);
				events = eventsSince(from);
				List<Ev> attacks = events.stream().filter(ev -> ev.type.startsWith("atk:")).toList();
				float healthAfter = server.computeOnServer(s -> dummy.getHealth());
				note("stun slam " + (enabled ? "włączony" : "wyłączony") + ": spadanie=" + falling + " hity " + attackLog(events) + " "
						+ String.format(Locale.ROOT, "zdrowie celu %.1f -> %.1f", healthBefore, healthAfter)
						+ " cel trzyma tarczę=" + isBlocking(dummy));
				if (enabled) {
					// Oba pakiety wychodzą w jednym wywołaniu klienta; serwer testowy obsługuje je jeden po drugim,
					// ale licznik ticków potrafi się przestawić akurat między nimi.
					check("stun slam: topór i zaraz po nim mace (ten sam albo sąsiedni tick serwera)", attacks.size() == 2
							&& weapons(events).equals(List.of("iron_axe", "mace")) && attacks.get(1).tick - attacks.get(0).tick <= 1, null);
					check("stun slam: tarcza wyłączona, a mace wszedł z obrażeniami za upadek",
							!isBlocking(dummy) && healthBefore - healthAfter > 8f, new double[] {healthBefore - healthAfter, 0});
					check("po stun slamie w ręce znów mace (klient i serwer)", ctx.computeOnClient(c -> c.player.getInventory().getSelectedSlot()) == 0
							&& server.computeOnServer(s -> s.getPlayerManager().getPlayerList().get(0).getInventory().getSelectedSlot()) == 0, null);
				} else {
					check("kontrola bez modułu: mace z góry trafia w tarczę i nic nie zadaje",
							weapons(events).equals(List.of("mace")) && healthBefore - healthAfter < 0.5f && isBlocking(dummy), null);
				}
				ctx.waitTicks(20);
			}
		} finally {
			removeDummy(dummy);
		}
	}

	private DummyPlayer spawnDummy() {
		server.runCommand("kill @e[tag=t]");
		server.runCommand("tp @a 0.5 200 0.5 0 0");
		ctx.waitTicks(2);
		DummyPlayer dummy = server.computeOnServer(s -> {
			ServerWorld world = s.getOverworld();
			DummyPlayer player = new DummyPlayer(s, world);
			new net.fabricmc.fabric.impl.event.interaction.FakePlayerNetworkHandler(player);
			player.changeGameMode(net.minecraft.world.GameMode.SURVIVAL);
			player.refreshPositionAndAngles(0.5, 200.0, 2.5, 180f, 0f);
			player.setHeadYaw(180f);
			player.setBodyYaw(180f);
			player.getAttributeInstance(net.minecraft.entity.attribute.EntityAttributes.MAX_HEALTH).setBaseValue(400.0);
			player.setHealth(400f);
			player.equipStack(net.minecraft.entity.EquipmentSlot.OFFHAND, new net.minecraft.item.ItemStack(net.minecraft.item.Items.SHIELD));
			player.addCommandTag("t");
			// klient tworzy byt gracza tylko dla kogoś, kogo ma na liście graczy
			s.getPlayerManager().sendToAll(net.minecraft.network.packet.s2c.play.PlayerListS2CPacket.entryFromPlayer(List.of(player)));
			world.onPlayerConnected(player);
			return player;
		});
		DUMMIES.add(dummy);
		ctx.waitTicks(5);
		return dummy;
	}

	private void removeDummy(DummyPlayer dummy) {
		DUMMIES.remove(dummy);
		server.runOnServer(s -> {
			s.getOverworld().removePlayer(dummy, Entity.RemovalReason.DISCARDED);
			s.getPlayerManager().sendToAll(new net.minecraft.network.packet.s2c.play.PlayerRemoveS2CPacket(List.of(dummy.getUuid())));
			// bez tego klient zostaje z "duchem" celu, w którego potem celuje mod
			s.getPlayerManager().sendToAll(new net.minecraft.network.packet.s2c.play.EntitiesDestroyS2CPacket(dummy.getId()));
		});
		ctx.waitTicks(3);
	}

	private boolean isBlocking(LivingEntity entity) {
		return server.computeOnServer(s -> entity.isUsingItem());
	}

	/** Hity gracza: tick serwera, broń, obrażenia i naładowanie ataku gracza tick wcześniej. */
	private static String attackLog(List<Ev> events) {
		StringBuilder log = new StringBuilder();
		for (Ev ev : events) {
			if (!ev.type.startsWith("atk:")) continue;
			float charge = Float.NaN;
			synchronized (EVENTS) {
				for (Ev sample : EVENTS) {
					if (sample.type.equals("player") && sample.tick == ev.tick - 1) charge = sample.amount;
				}
			}
			log.append(String.format(Locale.ROOT, "[tick %d %s %.2f naładowanie %.2f] ", ev.tick, ev.type.substring(4), ev.amount, charge));
		}
		return log.length() == 0 ? "brak hitów" : log.toString().trim();
	}

	/** Czym serwer widział kolejne hity gracza (przedmiot w ręce w chwili hitu). */
	private static List<String> weapons(List<Ev> events) {
		return events.stream().filter(ev -> ev.type.startsWith("atk:")).map(ev -> ev.type.substring(4)).toList();
	}

	/** Cel testu po stronie klienta: najbliższy żywy byt poza samym graczem. */
	private static LivingEntity clientTarget(net.minecraft.client.MinecraftClient c) {
		LivingEntity best = null;
		for (Entity entity : c.world.getEntities()) {
			if (entity == c.player || !entity.isAlive() || !(entity instanceof LivingEntity living)) continue;
			if (best == null || entity.squaredDistanceTo(c.player) < best.squaredDistanceTo(c.player)) best = living;
		}
		return best;
	}

	/** Czeka, aż gracz u klienta spada już co najmniej podaną odległość. */
	private boolean waitForFall(double distance) {
		for (int i = 0; i < 60; i++) {
			ctx.waitTicks(1);
			if (ctx.computeOnClient(c -> !c.player.isOnGround() && c.player.fallDistance > distance)) return true;
		}
		return false;
	}

	private double[] playerPos() {
		return server.computeOnServer(s -> {
			ServerPlayerEntity player = s.getPlayerManager().getPlayerList().get(0);
			return new double[] {player.getX(), player.getZ()};
		});
	}

	private void cartBowTest() {
		resetConfig();
		server.runCommand("kill @e[type=!player]");
		server.runCommand("fill -8 199 -8 8 199 14 minecraft:stone");
		server.runCommand("fill -8 200 -8 8 205 14 minecraft:air");
		give(0, "minecraft:bow[minecraft:enchantments={\"minecraft:flame\":1}]");
		give(1, "minecraft:rail");
		give(2, "minecraft:tnt_minecart");
		give(4, "minecraft:air");
		ctx.runOnClient(c -> c.player.getInventory().setSelectedSlot(0));
		server.runCommand("tp @a 0.5 200 0.5 0 40");
		set(c -> c.cartBow = true);
		ctx.waitTicks(20);
		int cartsBefore = tntCartsSeen;
		RAILS_SEEN.clear();

		ctx.getInput().holdMouse(GLFW.GLFW_MOUSE_BUTTON_RIGHT);
		ctx.waitTicks(14);
		ctx.getInput().releaseMouse(GLFW.GLFW_MOUSE_BUTTON_RIGHT);
		ctx.waitTicks(3);
		ctx.waitTicks(30);
		int cartsPlaced = tntCartsSeen - cartsBefore;
		int cartsLeft = server.computeOnServer(s -> s.getOverworld().getEntitiesByType(
				net.minecraft.entity.EntityType.TNT_MINECART, e -> true).size());
		int destroyed = server.computeOnServer(s -> {
			int air = 0;
			for (BlockPos pos : BlockPos.iterate(-4, 199, -2, 4, 199, 8)) {
				if (s.getOverworld().getBlockState(pos).isAir()) air++;
			}
			return air;
		});
		int slot = ctx.computeOnClient(c -> c.player.getInventory().getSelectedSlot());
		String rails = String.join("; ", RAILS_SEEN);
		note("cart bow: tory postawione w [" + rails + "] wagoniki postawione=" + cartsPlaced
				+ " pozostałe=" + cartsLeft + " zniszczone bloki podłogi=" + destroyed + " slot po=" + slot);
		check("mod postawił tor", !rails.isEmpty(), null);
		check("mod postawił wagonik z TNT", cartsPlaced == 1, null);
		check("strzała zdetonowała wagonik (wybuch zniszczył podłogę)", cartsLeft == 0 && destroyed > 0, null);
		check("po wszystkim w ręce znów jest łuk", slot == 0, null);
	}

	// ------------------------------------------------------------------ pomocnicze

	/** Stawia cel, wykonuje przygotowanie, klika i zwraca poziomą prędkość celu tuż po hicie: {vx, vz}. */
	private double[] hit(String name, Runnable prepare) {
		summonTarget(false);
		ctx.waitTicks(25); // pełny cooldown ataku
		prepare.run();
		ctx.waitTicks(3);
		long from = lastTick();
		ctx.getInput().pressMouse(GLFW.GLFW_MOUSE_BUTTON_LEFT);
		ctx.waitTicks(6);
		List<Ev> events = eventsSince(from);
		double[] v = velocityAfterLastHit(events);
		note(String.format(Locale.ROOT, "%s -> vx=%.3f vz=%.3f", name, v[0], v[1]));
		return v;
	}

	private static double[] velocityAfterLastHit(List<Ev> events) {
		long hitTick = -1;
		for (Ev ev : events) if (ev.type.equals("dmg:player")) hitTick = ev.tick;
		if (hitTick < 0) return new double[] {0, 0};
		double[] best = {0, 0};
		for (Ev ev : events) {
			if (ev.type.equals("target") && ev.tick >= hitTick && ev.tick <= hitTick + 1
					&& Math.hypot(ev.vx, ev.vz) > Math.hypot(best[0], best[1])) {
				best = new double[] {ev.vx, ev.vz};
			}
		}
		return best;
	}

	/** Krawędź platformy raz po lewej (+X), raz po prawej (-X): auto ma wybrać stronę przepaści. */
	private void kbAutoTest() {
		resetConfig();
		give(0, "minecraft:air");
		set(c -> { c.direction = Config.Direction.AUTO; c.kbForceSprint = true; });

		server.runCommand("fill 2 199 -8 8 199 14 minecraft:air");
		double[] v = hit("AUTO, przepaść po lewej (+X)", () -> ctx.runOnClient(c -> PvpTricksMod.kbArmed = true));
		check("AUTO wybrało lewo (+X), w stronę przepaści", v[0] > 0.3, v);
		server.runCommand("fill 2 199 -8 8 199 14 minecraft:stone");

		server.runCommand("fill -8 199 -8 -1 199 14 minecraft:air");
		v = hit("AUTO, przepaść po prawej (-X)", () -> ctx.runOnClient(c -> PvpTricksMod.kbArmed = true));
		check("AUTO wybrało prawo (-X), w stronę przepaści", v[0] < -0.3, v);
		server.runCommand("fill -8 199 -8 -1 199 14 minecraft:stone");

		v = hit("AUTO, dookoła pełna platforma", () -> ctx.runOnClient(c -> PvpTricksMod.kbArmed = true));
		check("AUTO bez przepaści: zwykły hit w przód (+Z)", v[1] > 0.2 && Math.abs(v[0]) < 0.1, v);
		server.runCommand("kill @e[tag=t]");
		resetConfig();
	}

	private float playerHealth() {
		return server.computeOnServer(s -> s.getPlayerManager().getPlayerList().get(0).getHealth());
	}

	/** Upadek z 12 kratek w survivalu: bez MLG boli, z MLG nie, a woda wraca do wiadra. */
	private void mlgTest() {
		resetConfig();
		server.runCommand("kill @e[tag=t]");
		server.runCommand("gamemode survival @a");
		give(0, "minecraft:stick");
		give(1, "minecraft:water_bucket");

		set(c -> c.mlg = false);
		server.runCommand("effect give @a minecraft:instant_health 1 5");
		ctx.waitTicks(3);
		server.runCommand("tp @a 0.5 212 0.5 0 0");
		ctx.waitTicks(40);
		float off = playerHealth();
		note("MLG wyłączone, upadek 12 kratek -> HP " + off);
		check("bez MLG upadek zadaje obrażenia (kontrola)", off < 19.5f, null);

		server.runCommand("effect give @a minecraft:instant_health 1 5");
		set(c -> c.mlg = true);
		ctx.waitTicks(5);
		server.runCommand("tp @a 0.5 212 0.5 0 0");
		boolean water = false;
		for (int i = 0; i < 40; i++) {
			ctx.waitTicks(1);
			water |= server.computeOnServer(s -> {
				for (BlockPos pos : BlockPos.iterate(-1, 200, -1, 1, 200, 1)) {
					if (s.getOverworld().getFluidState(pos).isIn(net.minecraft.registry.tag.FluidTags.WATER)) return true;
				}
				return false;
			});
		}
		float on = playerHealth();
		note("MLG włączone, upadek 12 kratek -> HP " + on);
		check("MLG: woda pojawiła się pod nogami", water, null);
		check("MLG: upadek bez obrażeń", on >= 19.99f, null);
		boolean cleaned = server.computeOnServer(s -> {
			for (BlockPos pos : BlockPos.iterate(-3, 200, -3, 3, 201, 3)) {
				if (!s.getOverworld().getFluidState(pos).isEmpty()) return false;
			}
			return true;
		});
		check("MLG: po lądowaniu woda nabrana z powrotem", cleaned, null);
		String held = server.computeOnServer(s -> net.minecraft.registry.Registries.ITEM.getId(
				s.getPlayerManager().getPlayerList().get(0).getInventory().getStack(1).getItem()).getPath());
		check("MLG: w slocie 2 znów wiadro wody (" + held + ")", held.equals("water_bucket"), null);

		set(c -> c.mlg = false);
		server.runCommand("fill -3 200 -3 3 201 3 minecraft:air");
		server.runCommand("gamemode creative @a");
		resetConfig();
	}

	/** Ucieczka na elytrze: wind charge, elytra, otwarcie, fajerwerk, po lądowaniu napierśnik. */
	private void escapeTest() {
		resetConfig();
		server.runCommand("kill @e[tag=t]");
		server.runCommand("gamemode survival @a");
		server.runCommand("effect give @a minecraft:resistance 60 4 true");
		server.runCommand("tp @a 0.5 200 0.5 0 -20");
		give(0, "minecraft:stick");
		give(1, "minecraft:wind_charge 8");
		give(2, "minecraft:firework_rocket 8");
		give(3, "minecraft:elytra");
		server.runCommand("item replace entity @a armor.chest with minecraft:diamond_chestplate");
		ctx.waitTicks(10);
		int fireworksBefore = fireworksSeen;

		ctx.getInput().pressKey(GLFW.GLFW_KEY_LEFT_ALT);
		boolean glided = false, elytraWorn = false;
		double maxY = 0, maxSpeed = 0;
		for (int i = 0; i < 25; i++) {
			ctx.waitTicks(1);
			double[] st = server.computeOnServer(s -> {
				ServerPlayerEntity p = s.getPlayerManager().getPlayerList().get(0);
				return new double[] {p.getY(), p.getVelocity().length(), p.isGliding() ? 1 : 0,
						p.getEquippedStack(net.minecraft.entity.EquipmentSlot.CHEST).isOf(net.minecraft.item.Items.ELYTRA) ? 1 : 0};
			});
			maxY = Math.max(maxY, st[0]);
			if (st[2] > 0) {
				glided = true;
				maxSpeed = Math.max(maxSpeed, st[1]);
			}
			if (st[3] > 0) elytraWorn = true;
		}
		note(String.format(Locale.ROOT, "Ucieczka: max Y %.1f, szybowanie %s, max prędkość w locie %.2f, fajerwerki %d",
				maxY, glided, maxSpeed, fireworksSeen - fireworksBefore));
		check("ucieczka: wind charge wyrzucił w górę (> 3 kratki)", maxY > 203.0, null);
		check("ucieczka: elytra założona w locie", elytraWorn, null);
		check("ucieczka: elytra otwarta (serwer widzi szybowanie)", glided, null);
		check("ucieczka: fajerwerk odpalony", fireworksSeen > fireworksBefore, null);
		check("ucieczka: fajerwerk przyspieszył lot (> 1 kratka/tick)", maxSpeed > 1.0, null);

		// Lądowanie: z powrotem na platformę.
		server.runCommand("tp @a 0.5 200 0.5 0 0");
		String chest = "";
		for (int i = 0; i < 30 && !chest.equals("diamond_chestplate"); i++) {
			ctx.waitTicks(1);
			chest = server.computeOnServer(s -> net.minecraft.registry.Registries.ITEM.getId(
					s.getPlayerManager().getPlayerList().get(0).getEquippedStack(net.minecraft.entity.EquipmentSlot.CHEST).getItem()).getPath());
		}
		check("ucieczka: po lądowaniu napierśnik wrócił (" + chest + ")", chest.equals("diamond_chestplate"), null);
		boolean idle = !ctx.computeOnClient(c -> pl.vsake.pvptricks.ElytraEscape.active());
		check("ucieczka: sekwencja zakończona", idle, null);

		server.runCommand("item replace entity @a armor.chest with minecraft:air");
		server.runCommand("effect clear @a");
		server.runCommand("gamemode creative @a");
		resetConfig();
		ctx.waitTicks(10); // niech odpowiedzi komend dojdą, zanim test zamknie świat
	}

	/** Gracz-cel z małym HP, bez tarczy, z totemami w obu rękach. */
	private DummyPlayer spawnTotemDummy(double x, double z) {
		DummyPlayer dummy = spawnDummy();
		server.runOnServer(s -> {
			dummy.getAttributeInstance(net.minecraft.entity.attribute.EntityAttributes.MAX_HEALTH).setBaseValue(20.0);
			dummy.setHealth(6f);
			dummy.equipStack(net.minecraft.entity.EquipmentSlot.OFFHAND, new net.minecraft.item.ItemStack(net.minecraft.item.Items.TOTEM_OF_UNDYING));
			dummy.equipStack(net.minecraft.entity.EquipmentSlot.MAINHAND, new net.minecraft.item.ItemStack(net.minecraft.item.Items.TOTEM_OF_UNDYING));
			dummy.refreshPositionAndAngles(x, 200.0, z, 180f, 0f);
		});
		ctx.waitTicks(5);
		return dummy;
	}

	private int totemsLeft(DummyPlayer dummy) {
		return server.computeOnServer(s -> (dummy.getMainHandStack().isOf(net.minecraft.item.Items.TOTEM_OF_UNDYING) ? 1 : 0)
				+ (dummy.getOffHandStack().isOf(net.minecraft.item.Items.TOTEM_OF_UNDYING) ? 1 : 0));
	}

	/** Spadanie z mace na gracza z 2 totemami: bez double tapa schodzi 1 totem, z nim 2. */
	private void doubleTapTest() {
		resetConfig();
		give(0, "minecraft:mace");
		give(1, "minecraft:diamond_sword");
		for (boolean enabled : new boolean[] {false, true}) {
			DummyPlayer dummy = spawnTotemDummy(0.5, 2.5);
			try {
				set(c -> c.doubleTap = enabled);
				ctx.waitTicks(40);
				server.runCommand("tp @a 0.5 212 1.3 0 60");
				boolean falling = waitForFall(8.0);
				long from = lastTick() - 1;
				ctx.runOnClient(c -> c.interactionManager.attackEntity(c.player, clientTarget(c)));
				ctx.waitTicks(6);
				List<Ev> events = eventsSince(from);
				int left = totemsLeft(dummy);
				boolean alive = server.computeOnServer(s -> dummy.isAlive());
				note("double tap " + (enabled ? "włączony" : "wyłączony") + ": spadanie=" + falling + " hity " + attackLog(events)
						+ " totemy zostały=" + left + " cel żyje=" + alive);
				if (enabled) {
					check("double tap: miecz, a zaraz po nim mace", weapons(events).equals(List.of("diamond_sword", "mace")), null);
					check("double tap: zbite oba totemy (albo cel nie żyje)", left == 0 || !alive, null);
					check("double tap: w ręce znów mace", ctx.computeOnClient(c -> c.player.getInventory().getSelectedSlot()) == 0, null);
				} else {
					check("kontrola bez double tapa: sam mace, schodzi 1 totem", weapons(events).equals(List.of("mace")) && left == 1, null);
				}
			} finally {
				removeDummy(dummy);
			}
			ctx.waitTicks(20);
		}
		resetConfig();
	}

	/**
	 * Auto mace: gracz w elytrze (nie leci) spada z 12 kratek obok celu, z kijem w ręce. Mod sam: zakłada
	 * napierśnik, uderza mace z bonusem, a tick później rzuca wind charge pod nogi.
	 */
	private void autoMaceTest() {
		resetConfig();
		give(0, "minecraft:stick");
		give(1, "minecraft:mace");
		give(3, "minecraft:wind_charge 8");
		give(4, "minecraft:diamond_chestplate");
		server.runCommand("effect give @a minecraft:resistance 60 4 true");
		server.runCommand("gamemode survival @a");
		server.runCommand("item replace entity @a armor.chest with minecraft:elytra");
		DummyPlayer dummy = spawnDummy();
		try {
			server.runOnServer(s -> {
				dummy.equipStack(net.minecraft.entity.EquipmentSlot.OFFHAND, net.minecraft.item.ItemStack.EMPTY);
				dummy.refreshPositionAndAngles(0.5, 200.0, 2.5, 180f, 0f);
			});
			set(c -> { c.autoMace = true; c.autoMaceWind = true; c.maceChest = true; });
			ctx.waitTicks(40);
			float before = server.computeOnServer(s -> dummy.getHealth());
			long from = lastTick();
			server.runCommand("tp @a 0.5 212 1.4 0 30");
			double minY = 999, maxYAfter = 0;
			boolean hit = false;
			for (int i = 0; i < 60; i++) {
				ctx.waitTicks(1);
				double y = server.computeOnServer(s -> s.getPlayerManager().getPlayerList().get(0).getY());
				if (!hit) {
					hit = eventsSince(from).stream().anyMatch(e -> e.type().startsWith("atk:"));
					minY = Math.min(minY, y);
				} else {
					maxYAfter = Math.max(maxYAfter, y);
				}
			}
			List<Ev> events = eventsSince(from);
			float after = server.computeOnServer(s -> dummy.getHealth());
			String chest = server.computeOnServer(s -> net.minecraft.registry.Registries.ITEM.getId(s.getPlayerManager().getPlayerList().get(0)
					.getEquippedStack(net.minecraft.entity.EquipmentSlot.CHEST).getItem()).getPath());
			int winds = server.computeOnServer(s -> s.getPlayerManager().getPlayerList().get(0).getInventory().count(net.minecraft.item.Items.WIND_CHARGE));
			int selected = ctx.computeOnClient(c -> c.player.getInventory().getSelectedSlot());
			note(String.format(Locale.ROOT, "auto mace: hity %s, zdrowie celu %.1f -> %.1f, napierśnik=%s, wind charge %d/8, najniżej przed hitem y=%.1f, najwyżej po hicie y=%.1f, slot %d",
					attackLog(events), before, after, chest, winds, minY, maxYAfter, selected + 1));
			check("auto mace: sam uderzył mace z bonusem (> 15 obrażeń)", weapons(events).equals(List.of("mace")) && before - after > 15f,
					new double[] {before - after, 0});
			check("auto mace: przed hitem założył napierśnik zamiast elytry", chest.equals("diamond_chestplate"), null);
			check("auto mace: po hicie wind charge pod nogi wybił w górę", winds == 7 && maxYAfter > minY + 2.0, new double[] {minY, maxYAfter});
			check("auto mace: w ręce znów kij", selected == 0, null);
		} finally {
			removeDummy(dummy);
			server.runCommand("effect clear @a");
			server.runCommand("item replace entity @a armor.chest with minecraft:air");
			server.runCommand("gamemode creative @a");
		}
		resetConfig();
	}

	/** Z ziemi: wind charge, lunge nad cel 5 kratek dalej, slam mace w ostatnim momencie. */
	private void spearMaceTest() {
		resetConfig();
		give(0, "minecraft:stick");
		give(1, "minecraft:mace");
		give(2, "minecraft:diamond_spear[minecraft:enchantments={\"minecraft:lunge\":3}]");
		give(3, "minecraft:wind_charge 8");
		server.runCommand("effect give @a minecraft:resistance 60 4 true");
		server.runCommand("gamemode survival @a");
		DummyPlayer dummy = spawnDummy();
		try {
			server.runOnServer(s -> {
				dummy.equipStack(net.minecraft.entity.EquipmentSlot.OFFHAND, net.minecraft.item.ItemStack.EMPTY);
				dummy.refreshPositionAndAngles(0.5, 200.0, 6.5, 180f, 0f);
			});
			server.runCommand("tp @a 0.5 200 0.5 0 0");
			ctx.waitTicks(40);
			float before = server.computeOnServer(s -> dummy.getHealth());
			long from = lastTick();
			ctx.getInput().pressKey(GLFW.GLFW_KEY_GRAVE_ACCENT);
			double maxY = 0;
			for (int i = 0; i < 80; i++) {
				ctx.waitTicks(1);
				maxY = Math.max(maxY, server.computeOnServer(s -> s.getPlayerManager().getPlayerList().get(0).getY()));
				if (i > 5 && !ctx.computeOnClient(c -> pl.vsake.pvptricks.AirStrike.spearActive())) break;
			}
			ctx.waitTicks(5);
			List<Ev> events = eventsSince(from);
			float after = server.computeOnServer(s -> dummy.getHealth());
			double[] pos = playerPos();
			note(String.format(Locale.ROOT, "spear macing: max Y %.1f, gracz skończył w z=%.1f, hity %s, zdrowie celu %.1f -> %.1f",
					maxY, pos[1], attackLog(events), before, after));
			check("spear macing: wind charge w górę", maxY > 204.0, null);
			check("spear macing: lunge doniósł nad cel (z > 3)", pos[1] > 3.0, null);
			check("spear macing: slam mace z bonusem za upadek (> 15 obrażeń)",
					weapons(events).contains("mace") && before - after > 15f, new double[] {before - after, 0});
		} finally {
			removeDummy(dummy);
			server.runCommand("effect clear @a");
			server.runCommand("gamemode creative @a");
		}
		resetConfig();
	}

	/** Elytra: nurkowanie przez cel, w ostatnim ticku zamknięcie elytry i mace, potem lot dalej. */
	private void backstabTest() {
		resetConfig();
		give(0, "minecraft:stick");
		give(1, "minecraft:mace");
		server.runCommand("effect give @a minecraft:resistance 60 4 true");
		server.runCommand("gamemode survival @a");
		server.runCommand("item replace entity @a armor.chest with minecraft:elytra");
		DummyPlayer dummy = spawnDummy();
		try {
			server.runOnServer(s -> {
				dummy.equipStack(net.minecraft.entity.EquipmentSlot.OFFHAND, net.minecraft.item.ItemStack.EMPTY);
				dummy.refreshPositionAndAngles(0.5, 200.0, 4.5, 180f, 0f);
			});
			server.runCommand("tp @a 0.5 216 -5.5 0 55");
			ctx.waitTicks(3);
			ctx.getInput().pressKey(GLFW.GLFW_KEY_RIGHT_ALT);
			ctx.waitTicks(1);
			ctx.runOnClient(c -> {
				c.player.checkGliding();
				c.player.networkHandler.sendPacket(new net.minecraft.network.packet.c2s.play.ClientCommandC2SPacket(
						c.player, net.minecraft.network.packet.c2s.play.ClientCommandC2SPacket.Mode.START_FALL_FLYING));
				c.player.setVelocity(0, -1.2, 0.8);
			});
			float before = server.computeOnServer(s -> dummy.getHealth());
			long from = lastTick();
			boolean reglide = false, hit = false;
			for (int i = 0; i < 40; i++) {
				ctx.waitTicks(1);
				boolean active = ctx.computeOnClient(c -> pl.vsake.pvptricks.AirStrike.elytraActive());
				if (!active) {
					hit = true;
					break;
				}
			}
			// Serwer obsługuje pakiety klienta z opóźnieniem ticka - czekamy na hit i ponowne otwarcie elytry.
			ctx.waitTicks(6);
			reglide = hit && server.computeOnServer(s -> {
				ServerPlayerEntity p = s.getPlayerManager().getPlayerList().get(0);
				return p.isGliding() || p.isOnGround(); // hit tuż nad ziemią: lądujesz, elytry nie ma gdzie otworzyć
			});
			List<Ev> events = eventsSince(from);
			float after = server.computeOnServer(s -> dummy.getHealth());
			note(String.format(Locale.ROOT, "back stab: hity %s, zdrowie celu %.1f -> %.1f, lot wznowiony %s",
					attackLog(events), before, after, reglide));
			check("back stab: mace w locie z bonusem za nurkowanie (> 12 obrażeń)",
					weapons(events).contains("mace") && before - after > 12f, new double[] {before - after, 0});
			check("back stab: po hicie sekwencja zakończona", !ctx.computeOnClient(c -> pl.vsake.pvptricks.AirStrike.elytraActive()), null);
			note("back stab: elytra otwarta z powrotem albo na ziemi = " + reglide + " (hit tuż nad ziemią - nie ma gdzie lecieć)");
		} finally {
			removeDummy(dummy);
			server.runCommand("item replace entity @a armor.chest with minecraft:air");
			server.runCommand("tp @a 0.5 200 0.5 0 0");
			server.runCommand("effect clear @a");
			server.runCommand("gamemode creative @a");
			ctx.waitTicks(10);
		}
		resetConfig();
	}

	/** Czy linia wzroku (do 6 kratek) trafia w hitbox celu. */
	private boolean crosshairOnTarget() {
		return ctx.computeOnClient(c -> {
			LivingEntity t = clientTarget(c);
			net.minecraft.util.math.Vec3d eye = c.player.getEyePos();
			return t != null && t.getBoundingBox().raycast(eye, eye.add(c.player.getRotationVec(1f).multiply(6))).isPresent();
		});
	}

	/** Kąt (stopnie) między celownikiem a środkiem celu. */
	private double aimError() {
		return ctx.computeOnClient(c -> {
			LivingEntity t = clientTarget(c);
			if (t == null) return 999.0;
			net.minecraft.util.math.Vec3d to = t.getBoundingBox().getCenter().subtract(c.player.getEyePos()).normalize();
			return Math.toDegrees(Math.acos(Math.min(1.0, to.dotProduct(c.player.getRotationVec(1f)))));
		});
	}

	/**
	 * Cel 25° obok celownika: pomoc przyciąga, "celuje za mnie" trzyma na celu, wyłączone nic nie robi.
	 * Każdy obrót to całe kroki myszy, a przy "tylko gdy ruszam myszą" i nieruchomej myszy kamera stoi.
	 */
	private void aimTest() {
		resetConfig();
		summonTarget(false);
		set(c -> { c.aimPlayersOnly = false; c.aimOnlyAttacking = false; c.aimRange = 6; c.aimFov = 90; c.aimNeedMouse = false; });
		double step = ctx.computeOnClient(c -> pl.vsake.pvptricks.AimAssist.stepDegrees(c, c.player));
		// {włączone, tryb, siła, tylko z ruchem myszy}
		Object[][] cases = {{false, Config.AimMode.ASSIST, 50, false}, {true, Config.AimMode.ASSIST, 50, false},
				{true, Config.AimMode.LOCK, 100, false}, {true, Config.AimMode.LOCK, 30, false}, {true, Config.AimMode.LOCK, 100, true}};
		for (Object[] cs : cases) {
			boolean on = (Boolean) cs[0];
			Config.AimMode mode = (Config.AimMode) cs[1];
			int strength = (Integer) cs[2];
			boolean needMouse = (Boolean) cs[3];
			set(c -> { c.aimAssist = false; });
			server.runCommand("tp @a 0.5 200 0.5 25 0");
			ctx.waitTicks(3);
			double start = aimError();
			double[] before = ctx.computeOnClient(c -> new double[] {c.player.getYaw(), c.player.getPitch()});
			set(c -> { c.aimAssist = on; c.aimMode = mode; c.aimStrength = strength; c.aimNeedMouse = needMouse; });
			ctx.waitTicks(mode == Config.AimMode.LOCK && strength < 100 ? 30 : 10);
			double end = aimError();
			boolean onTarget = crosshairOnTarget();
			double[] after = ctx.computeOnClient(c -> new double[] {c.player.getYaw(), c.player.getPitch()});
			double stepsYaw = (after[0] - before[0]) / step, stepsPitch = (after[1] - before[1]) / step;
			note(String.format(Locale.ROOT, "celowanie %s %s %d%%%s: odchylenie %.1f° -> %.1f°, obrót %.3f x %.3f kroków myszy (krok %.4f°)",
					on ? "wł." : "wył.", mode, strength, needMouse ? " (tylko z myszą)" : "", start, end, stepsYaw, stepsPitch, step));
			if (!on) check("celowanie wyłączone: kamera się nie rusza", Math.abs(end - start) < 0.5, null);
			else if (needMouse) check("tylko gdy ruszam myszą: przy nieruchomej myszy kamera stoi", after[0] == before[0] && after[1] == before[1], null);
			else if (mode == Config.AimMode.ASSIST) check("pomoc: celownik przyciągnięty na hitbox", onTarget && end < start - 5, null);
			else check("celuje za mnie: celownik na celu", onTarget, null);
			if (on && !needMouse) {
				check("obrót to całe kroki myszy", Math.abs(stepsYaw) > 5
						&& Math.abs(stepsYaw - Math.rint(stepsYaw)) < 0.02 && Math.abs(stepsPitch - Math.rint(stepsPitch)) < 0.02, null);
			}
		}
		set(c -> { c.aimAssist = false; c.aimNeedMouse = true; });
		server.runCommand("kill @e[tag=t]");
		resetConfig();
	}

	/** Przyjaciel nie dostaje hitu ani pomocy w celowaniu; ESP rysuje gracza i daje mu obrys. */
	private void friendsEspTest() {
		resetConfig();
		DummyPlayer dummy = spawnDummy();
		try {
			ctx.runOnClient(c -> {
				Config cfg = PvpTricksMod.config;
				cfg.friendsOn = cfg.friendsBlockHits = true;
				cfg.friends.clear();
				pl.vsake.pvptricks.Friends.reload();
			});
			ctx.waitTicks(25); // pełny cooldown ataku
			float h0 = server.computeOnServer(s -> dummy.getHealth());
			ctx.getInput().pressMouse(GLFW.GLFW_MOUSE_BUTTON_LEFT);
			ctx.waitTicks(6);
			float h1 = server.computeOnServer(s -> dummy.getHealth());
			check("kontrola: gracz spoza listy dostaje hit", h1 < h0 - 0.5f, null);

			ctx.waitTicks(25);
			boolean added = ctx.computeOnClient(c -> pl.vsake.pvptricks.Friends.add("CEL")); // wielkość liter bez znaczenia
			boolean friend = ctx.computeOnClient(c -> pl.vsake.pvptricks.Friends.is(clientTarget(c)));
			check("gracz dodany do przyjaciół po nicku", added && friend, null);
			long from = lastTick();
			ctx.getInput().pressMouse(GLFW.GLFW_MOUSE_BUTTON_LEFT);
			ctx.waitTicks(6);
			float h2 = server.computeOnServer(s -> dummy.getHealth());
			ctx.runOnClient(c -> c.interactionManager.attackEntity(c.player, clientTarget(c)));
			ctx.waitTicks(6);
			float h3 = server.computeOnServer(s -> dummy.getHealth());
			note(String.format(Locale.ROOT, "przyjaciel: zdrowie %.1f -> %.1f -> %.1f -> %.1f", h0, h1, h2, h3));
			check("przyjaciel: kliknięcie nie wysyła ataku", h2 == h1 && weapons(eventsSince(from)).isEmpty(), null);
			check("przyjaciel: atak wywołany wprost też nie wychodzi", h3 == h1, null);

			set(c -> { c.aimPlayersOnly = true; c.aimOnlyAttacking = false; c.aimRange = 6; c.aimFov = 90; c.aimNeedMouse = false;
				c.aimMode = Config.AimMode.LOCK; c.aimStrength = 100; });
			server.runCommand("tp @a 0.5 200 0.5 25 0");
			ctx.waitTicks(3);
			double start = aimError();
			set(c -> c.aimAssist = true);
			ctx.waitTicks(10);
			double held = aimError();
			check("przyjaciel: wsparcie celowania w niego nie celuje", Math.abs(held - start) < 0.5, null);
			ctx.runOnClient(c -> pl.vsake.pvptricks.Friends.remove("cel"));
			ctx.waitTicks(10);
			check("po usunięciu z listy wsparcie celowania znów działa", crosshairOnTarget(), null);
			set(c -> { c.aimAssist = false; c.aimNeedMouse = true; });

			set(c -> { c.esp = true; c.espBox = true; c.espGlow = true; c.espTracers = true; c.espLabels = true; c.espRange = 128; });
			ctx.waitTicks(5);
			int drawn = ctx.computeOnClient(c -> pl.vsake.pvptricks.PlayerEsp.lastDrawn);
			boolean outline = ctx.computeOnClient(c -> c.hasOutline(clientTarget(c)));
			check("ESP rysuje gracza", drawn == 1, null);
			check("ESP z obrysem: gra traktuje gracza jak świecącego", outline, null);
			set(c -> c.esp = false);
			ctx.waitTicks(5);
			drawn = ctx.computeOnClient(c -> pl.vsake.pvptricks.PlayerEsp.lastDrawn);
			outline = ctx.computeOnClient(c -> c.hasOutline(clientTarget(c)));
			check("ESP wyłączone: nic nie rysuje", drawn == 0 && !outline, null);
		} finally {
			ctx.runOnClient(c -> {
				pl.vsake.pvptricks.Friends.remove("cel");
				PvpTricksMod.config.esp = false;
				PvpTricksMod.config.aimAssist = false;
			});
			removeDummy(dummy);
		}
		resetConfig();
	}

	private void summonTarget(boolean burning) {
		summonTarget(burning, false);
	}

	private void summonTarget(boolean burning, boolean shield) {
		server.runCommand("kill @e[tag=t]");
		server.runCommand("tp @a 0.5 200 0.5 0 0");
		ctx.waitTicks(2);
		server.runCommand("summon minecraft:husk 0.5 200 2.5 {NoAI:1b,Silent:1b,PersistenceRequired:1b,Tags:[\"t\"],"
				+ "Health:400f,attributes:[{id:\"minecraft:max_health\",base:400}]"
				+ (burning ? ",Fire:2000s" : "")
				+ (shield ? ",equipment:{offhand:{id:\"minecraft:shield\",count:1}}" : "") + "}");
		ctx.waitTicks(3);
	}

	private static LivingEntity target(net.minecraft.server.MinecraftServer s) {
		for (Entity entity : s.getOverworld().iterateEntities()) {
			// zabity poprzedni cel jeszcze przez sekundę "umiera" na świecie - pomijamy go
			if (entity.isAlive() && entity.getCommandTags().contains("t") && entity instanceof LivingEntity living) return living;
		}
		return null;
	}

	private void give(int slot, String item) {
		server.runCommand("item replace entity @a hotbar." + slot + " with " + item);
	}

	// ------------------------------------------------------------------ parkour i perła na łóżko

	private double[] serverPos() {
		return server.computeOnServer(s -> {
			ServerPlayerEntity p = s.getPlayerManager().getPlayerList().get(0);
			return new double[] {p.getX(), p.getY(), p.getZ()};
		});
	}

	/** Bieg sprintem w +z; zwraca {z w ticku wybicia (NaN bez skoku), najwyższe y, z po 30 tickach}. */
	private double[] sprintRun(int ticks) {
		ctx.getInput().holdKey(GLFW.GLFW_KEY_W);
		ctx.getInput().holdKey(GLFW.GLFW_KEY_LEFT_CONTROL);
		double takeoff = Double.NaN, maxY = 0, lastZ = 0, lastY = 200, landZ = Double.NaN, landY = Double.NaN;
		double[] pos = null;
		for (int i = 0; i < ticks; i++) {
			ctx.waitTicks(1);
			pos = serverPos();
			if (Double.isNaN(takeoff) && pos[1] > lastY + 0.2) takeoff = lastZ;
			maxY = Math.max(maxY, pos[1]);
			// Pierwsze lądowanie po skoku: y przestaje spadać.
			if (!Double.isNaN(takeoff) && Double.isNaN(landZ) && maxY > pos[1] + 0.5
					&& Math.abs(pos[1] - Math.rint(pos[1])) < 1.0e-6) {
				landZ = pos[2];
				landY = pos[1];
			}
			lastZ = pos[2];
			lastY = pos[1];
		}
		ctx.getInput().releaseKey(GLFW.GLFW_KEY_W);
		ctx.getInput().releaseKey(GLFW.GLFW_KEY_LEFT_CONTROL);
		return new double[] {takeoff, maxY, landZ, landY};
	}

	/** Skok z krawędzi: bieg z krawędzią w z=3; z włączonym skokiem wybicie w ostatnim ticku (stopy już za krawędzią). */
	private void edgeJumpTest() {
		resetConfig();
		server.runCommand("fill -8 199 3 8 199 14 minecraft:air");
		set(c -> c.edgeJump = false);
		server.runCommand("tp @a 0.5 200 -2.5 0 0");
		ctx.waitTicks(5);
		double[] off = sprintRun(40);
		note(String.format(Locale.ROOT, "bez skoku z krawędzi: wybicie z=%s, max y=%.3f", off[0], off[1]));
		check("bez skoku z krawędzi gracz po prostu spada (kontrola)", Double.isNaN(off[0]) && off[1] < 200.01, null);

		set(c -> { c.edgeJump = true; c.edgeJumpSprintOnly = true; });
		server.runCommand("tp @a 0.5 200 -2.5 0 0");
		ctx.waitTicks(10);
		double[] on = sprintRun(40);
		note(String.format(Locale.ROOT, "skok z krawędzi: wybicie z=%.3f, max y=%.3f", on[0], on[1]));
		check("skok z krawędzi: gracz skoczył", !Double.isNaN(on[0]) && on[1] > 200.9, null);
		// Ostatni tick: przed nim cały hitbox (0,6) był już za krawędzią albo prawie - środek ponad 3,3 - 1 tick sprintu.
		check("skok z krawędzi: wybicie w ostatnim ticku (środek za z=3,0)", !Double.isNaN(on[0]) && on[0] > 3.0 && on[0] < 3.6,
				new double[] {on[0], 3.3});
		set(c -> c.edgeJump = false);
		server.runCommand("tp @a 0.5 200 0.5 0 0");
		resetConfig();
	}

	/** Czy doskoczę: werdykt dla bliskiego, średniego i za dalekiego bloku, a średni sprawdzony prawdziwym skokiem. */
	private void jumpCheckTest() {
		resetConfig();
		server.runCommand("fill -8 199 2 8 199 14 minecraft:air");
		server.runCommand("setblock 0 199 3 minecraft:stone");
		server.runCommand("setblock 0 199 5 minecraft:stone");
		server.runCommand("setblock 0 199 10 minecraft:stone");
		set(c -> c.jumpCheck = true);
		String[] verdicts = new String[3];
		int[] targets = {3, 5, 10};
		for (int i = 0; i < 3; i++) {
			double dz = targets[i];
			float pitch = (float) Math.toDegrees(Math.atan2(1.62 - 0.05, dz));
			server.runCommand(String.format(Locale.ROOT, "tp @a 0.5 200 0.5 0 %.2f", pitch));
			ctx.waitTicks(6);
			verdicts[i] = ctx.computeOnClient(c -> String.valueOf(pl.vsake.pvptricks.JumpCheck.verdict()));
			note("czy doskoczę: blok w z=" + targets[i] + " -> " + verdicts[i] + ", zrzut: "
					+ ctx.takeScreenshot("pvptricks-jumpcheck-" + targets[i]));
		}
		check("czy doskoczę: 1 kratka przerwy -> z miejsca (NOW)", "NOW".equals(verdicts[0]), null);
		check("czy doskoczę: 3 kratki przerwy -> po rozbiegu / z rozpędem", "RUN".equals(verdicts[1]) || "MOMENTUM".equals(verdicts[1]), null);
		check("czy doskoczę: 8 kratek przerwy -> nie (NO)", "NO".equals(verdicts[2]), null);

		// Werdykt "po rozbiegu" ma się sprawdzić: bieg z tego samego miejsca ze skokiem z krawędzi.
		if ("RUN".equals(verdicts[1])) {
			set(c -> { c.jumpCheck = false; c.edgeJump = true; });
			server.runCommand("tp @a 0.5 200 0.5 0 0");
			ctx.waitTicks(10);
			double[] run = sprintRun(30);
			note(String.format(Locale.ROOT, "bieg na blok w z=5: wybicie z=%.3f, lądowanie z=%.3f y=%.3f", run[0], run[2], run[3]));
			check("czy doskoczę: 'po rozbiegu' naprawdę doskakuje (skok z krawędzi)", Math.abs(run[3] - 200.0) < 0.01 && run[2] > 4.7 && run[2] < 6.3, null);
		}
		set(c -> { c.jumpCheck = false; c.edgeJump = false; });
		server.runCommand("tp @a 0.5 200 0.5 0 0");
		resetConfig();
	}

	/** Easy 360 wokół ściany 2 bloków: rozbieg 2, ściana z=2..3, lądowanie na z=4. */
	private void neoTest() {
		for (int length = 1; length <= 2; length++) {
			resetConfig();
			int land = 2 + length;
			server.runCommand("fill -8 199 -8 8 199 14 minecraft:air");
			server.runCommand("fill 0 199 0 0 199 1 minecraft:stone");
			server.runCommand("fill 0 200 2 0 201 " + (land - 1) + " minecraft:stone");
			server.runCommand("setblock 0 199 " + land + " minecraft:stone");
			server.runCommand("tp @a 0.5 200 0.5 0 0");
			ctx.waitTicks(10);
			ctx.getInput().pressKey(GLFW.GLFW_KEY_PERIOD);
			boolean started = false;
			for (int i = 0; i < 160; i++) {
				ctx.waitTicks(1);
				boolean active = ctx.computeOnClient(c -> pl.vsake.pvptricks.Easy360.active());
				if (active) started = true;
				if (started && !active) break;
			}
			ctx.waitTicks(10);
			double[] pos = serverPos();
			note(String.format(Locale.ROOT, "Easy 360 wokół %d bloków: koniec (%.3f, %.3f, %.3f)", length, pos[0], pos[1], pos[2]));
			check("Easy 360 wokół " + length + " bloków: wylądował na bloku za ścianą",
					Math.abs(pos[1] - 200.0) < 0.01 && pos[2] > land - 0.3 && pos[2] < land + 1.3 && pos[0] > -0.3 && pos[0] < 1.3, null);
		}
		server.runCommand("tp @a 0.5 200 0.5 0 0");
		resetConfig();
	}

	/** Perła na łóżko: łóżko 18 i 30 kratek przed graczem; na łóżko, na osłonę nad nim, na blok przed nim, wysoki łuk. */
	/** Jeden układ testu perły: gdzie stoi łóżko, w co mod celuje, skąd i ile razy rzuca. */
	private record PearlCase(String name, int bedZ, boolean across, boolean cover, Config.BedTarget target, Config.PearlArc arc,
			Config.PearlPhysics physics, int mode, int count) {
	}

	private void bedPearlTest() {
		resetConfig();
		server.runCommand("fill -8 199 15 8 199 30 minecraft:stone");
		server.runCommand("fill -8 200 15 8 212 30 minecraft:air");
		server.runCommand("fill -8 206 -8 8 212 14 minecraft:air");
		give(1, "minecraft:ender_pearl 16");
		set(cfg -> cfg.bedPearlServers.remove("singleplayer"));
		Config.PearlPhysics auto = Config.PearlPhysics.AUTO;
		// mode: 0 = z ziemi, 1 = z wieży (8 kratek wyżej), 2 = idąc w bok
		Config.BedTarget bed = Config.BedTarget.BED, any = Config.BedTarget.ANY;
		PearlCase[] cases = {
				new PearlCase("na łóżko", 12, false, false, bed, Config.PearlArc.AUTO, auto, 0, 3),
				new PearlCase("łóżko bokiem", 12, true, false, bed, Config.PearlArc.AUTO, auto, 0, 2),
				new PearlCase("na osłonę", 12, false, true, bed, Config.PearlArc.AUTO, auto, 0, 2),
				new PearlCase("przed łóżkiem", 12, false, false, Config.BedTarget.FRONT, Config.PearlArc.AUTO, auto, 0, 2),
				new PearlCase("łóżko albo przed", 12, false, false, any, Config.PearlArc.AUTO, auto, 0, 3),
				new PearlCase("bokiem albo przed", 12, true, false, any, Config.PearlArc.AUTO, auto, 0, 2),
				new PearlCase("wysoki łuk", 12, false, false, bed, Config.PearlArc.HIGH, auto, 0, 1),
				new PearlCase("z wieży", 12, false, false, bed, Config.PearlArc.AUTO, auto, 1, 2),
				new PearlCase("idąc w bok", 12, false, false, any, Config.PearlArc.AUTO, auto, 2, 2),
				new PearlCase("30 kratek", 24, false, false, any, Config.PearlArc.AUTO, auto, 0, 2),
				new PearlCase("zła fizyka", 12, false, false, bed, Config.PearlArc.FLAT, Config.PearlPhysics.CLASSIC, 0, 1),
		};
		int thrown = 0, hits = 0;
		double expected = 0.0, variance = 0.0;
		for (PearlCase c : cases) {
			int bedZ = c.bedZ();
			server.runCommand("fill -2 200 10 3 202 28 minecraft:air");
			if (c.across()) {
				server.runCommand("setblock 1 200 " + bedZ + " minecraft:red_bed[facing=east,part=head]");
				server.runCommand("setblock 0 200 " + bedZ + " minecraft:red_bed[facing=east,part=foot]");
			} else {
				server.runCommand("setblock 0 200 " + (bedZ + 1) + " minecraft:red_bed[facing=south,part=head]");
				server.runCommand("setblock 0 200 " + bedZ + " minecraft:red_bed[facing=south,part=foot]");
			}
			if (c.cover()) server.runCommand("fill -1 201 " + (bedZ - 1) + " 1 201 " + (bedZ + 2) + " minecraft:white_wool");
			server.runCommand("setblock 0 207 -6 minecraft:" + (c.mode() == 1 ? "stone" : "air"));
			set(cfg -> {
				cfg.bedPearlTarget = c.target();
				cfg.bedPearlArc = c.arc();
				cfg.bedPearlPhysics = c.physics();
			});
			// Pola celu: łóżko {minX, maxX, minZ, maxZ, y} i blok przed nim; stopy gracza muszą być nad polem
			// (z dokładnością do hitboxu) na jego wysokości.
			double[] onBed = {0.0, c.across() ? 2.0 : 1.0, bedZ, c.across() ? bedZ + 1.0 : bedZ + 2.0, c.cover() ? 202.0 : 200.5625};
			double[] inFront = {0.0, 1.0, bedZ - 1.0, bedZ, c.cover() ? 202.0 : 200.0};
			List<double[]> fields = new ArrayList<>();
			if (c.target() != Config.BedTarget.FRONT) fields.add(onBed);
			if (c.target() != bed) fields.add(inFront);
			boolean wrongPhysics = c.physics() != auto;
			for (int n = 0; n < c.count(); n++) {
				server.runCommand(c.mode() == 1 ? "tp @a 0.5 208 -5.5 0 10" : c.mode() == 2 ? "tp @a -4.5 200 -5.5 0 -5" : "tp @a 0.5 200 -5.5 0 -5");
				ctx.waitTicks(10);
				if (c.mode() == 2) {
					ctx.getInput().holdKey(GLFW.GLFW_KEY_A);
					ctx.waitTicks(6);
				}
				// Przytrzymanie: podgląd toru, puszczenie: rzut.
				ctx.getInput().holdKey(GLFW.GLFW_KEY_HOME);
				ctx.waitTicks(c.mode() == 2 ? 1 : 3);
				boolean previewed = ctx.computeOnClient(cl -> pl.vsake.pvptricks.BedPearl.previewReady());
				if (n == 0) ctx.takeScreenshot("pvptricks-bedpearl-" + c.name().replace(' ', '_'));
				ctx.getInput().releaseKey(GLFW.GLFW_KEY_HOME);
				ctx.waitTicks(2);
				if (c.mode() == 2) ctx.getInput().releaseKey(GLFW.GLFW_KEY_A);
				if (n == 0) check("perła " + c.name() + ": podgląd przy trzymanym klawiszu", previewed, null);
				// Wysoki łuk leci kilka sekund: czekamy, aż perła zniknie.
				for (int t = 0; t < 300; t++) {
					ctx.waitTicks(1);
					boolean flying = server.computeOnServer(sv -> !sv.getOverworld().getEntitiesByType(
							net.minecraft.entity.EntityType.ENDER_PEARL, e -> true).isEmpty());
					if (!flying) break;
				}
				ctx.waitTicks(16);
				double[] pos = serverPos();
				String bar = ctx.computeOnClient(cl -> pl.vsake.pvptricks.BedPearl.lastThrow);
				double chance = ctx.computeOnClient(cl -> pl.vsake.pvptricks.BedPearl.lastChance);
				double startError = ctx.computeOnClient(cl -> pl.vsake.pvptricks.BedPearl.lastStartError);
				double velocityError = ctx.computeOnClient(cl -> pl.vsake.pvptricks.BedPearl.lastVelocityError);
				double teleportError = ctx.computeOnClient(cl -> pl.vsake.pvptricks.BedPearl.lastTeleportError);
				Boolean verdict = ctx.computeOnClient(cl -> pl.vsake.pvptricks.BedPearl.lastVerdict);
				boolean onTarget = false;
				for (double[] f : fields) {
					onTarget |= pos[0] > f[0] - 0.3 && pos[0] < f[1] + 0.3 && pos[2] > f[2] - 0.3 && pos[2] < f[3] + 0.3
							&& Math.abs(pos[1] - f[4]) < 0.01;
				}
				note(String.format(Locale.ROOT, "perła (%s #%d): gracz (%.2f, %.3f, %.2f) %s; %s", c.name(), n + 1, pos[0], pos[1], pos[2],
						onTarget ? "NA CELU" : "obok", bar));
				// Rozrzut serwera to najwyżej 0,0258 na oś (0,045 łącznie); ruch gracza dołożyłby ok. 0,1.
				check("perła " + c.name() + ": serwer rzucił z miejsca i z prędkością policzoną przez mod",
						startError < 0.001 && velocityError < 0.046, new double[] {startError, velocityError});
				check("perła " + c.name() + ": teleport tam, gdzie wynika z lotu perły", teleportError < 0.02, new double[] {teleportError, 0});
				if (wrongPhysics) continue;
				check("perła " + c.name() + ": mod po starcie perły wie, czy staniesz na celu",
						verdict != null && verdict == onTarget, null);
				thrown++;
				if (onTarget) hits++;
				expected += chance;
				variance += chance * (1.0 - chance);
			}
		}
		note(String.format(Locale.ROOT, "perła: na celu %d z %d rzutów, mod liczył średnio na %.1f", hits, thrown, expected));
		check("perła: liczba trafień zgodna z szansą liczoną przez mod", hits >= expected - 2.5 * Math.sqrt(variance) - 0.5,
				new double[] {hits, expected});
		String detected = ctx.computeOnClient(cl -> PvpTricksMod.config.bedPearlServers.get("singleplayer"));
		String last = ctx.computeOnClient(cl -> pl.vsake.pvptricks.BedPearl.lastDetected);
		check("perła: wykryta fizyka 1.21.2+ w singlu (także po rzucie liczonym złą fizyką)",
				"MODERN".equals(detected) && "MODERN".equals(last), null);
		server.runCommand("fill -2 200 10 3 202 28 minecraft:air");
		server.runCommand("setblock 0 207 -6 minecraft:air");
		server.runCommand("fill -8 199 15 8 205 30 minecraft:air");
		server.runCommand("tp @a 0.5 200 0.5 0 0");
		set(cfg -> cfg.bedPearlPhysics = Config.PearlPhysics.AUTO);
		resetConfig();
	}

	private void set(java.util.function.Consumer<Config> change) {
		ctx.runOnClient(c -> change.accept(PvpTricksMod.config));
	}

	private void resetConfig() {
		// Arena od nowa: wybuch wagonika i test krawędzi zostawiają dziury w podłodze.
		server.runCommand("fill -8 199 -8 8 199 14 minecraft:stone");
		server.runCommand("fill -8 200 -8 8 205 14 minecraft:air");
		ctx.runOnClient(c -> {
			Config cfg = PvpTricksMod.config;
			cfg.kbAlways = cfg.swapAlways = cfg.lungeAlways = cfg.ldirAlways = false;
			cfg.tickSync = cfg.shieldTiming = cfg.cartBow = false;
			cfg.critTiming = cfg.axeSwap = cfg.stunSlam = false;
			cfg.critDropSprint = true;
			cfg.kbForceSprint = true;
			cfg.direction = Config.Direction.LEFT;
			cfg.mlg = false;
			cfg.autoMace = false;
			cfg.doubleTap = false;
			cfg.aimAssist = false;
			cfg.esp = false;
			cfg.edgeJump = false;
			cfg.jumpCheck = false;
			pl.vsake.pvptricks.AirStrike.reset();
			PvpTricksMod.kbArmed = PvpTricksMod.swapArmed = PvpTricksMod.lungeArmed = PvpTricksMod.ldirArmed = false;
			c.player.getInventory().setSelectedSlot(0);
		});
	}

	private double playerZ() {
		return server.computeOnServer(s -> s.getPlayerManager().getPlayerList().get(0).getZ());
	}

	private static long lastTick() {
		synchronized (EVENTS) {
			return EVENTS.isEmpty() ? 0 : EVENTS.get(EVENTS.size() - 1).tick;
		}
	}

	private static List<Ev> eventsSince(long tick) {
		synchronized (EVENTS) {
			return EVENTS.stream().filter(ev -> ev.tick > tick).toList();
		}
	}

	private void note(String line) {
		report.add(line);
		PvpTricksMod.LOGGER.info("[pvptricks-test] {}", line);
	}

	private void check(String what, boolean ok, double[] v) {
		if (!ok) failures++;
		note((ok ? "  PASS  " : "  FAIL  ") + what
				+ (v == null ? "" : String.format(Locale.ROOT, "  [%.3f, %.3f]", v[0], v[1])));
	}
}
