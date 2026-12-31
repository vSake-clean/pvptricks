package pl.vsake.pvptricks;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.network.chat.Component;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;

public class Config {
	public enum Direction {
		LEFT(-90f), RIGHT(90f), TOWARD(180f), FORWARD(0f), CUSTOM(0f),
		/** Mod sam wybiera stronę, w której cel wypadnie za krawędź ({@link KbAuto}). */
		AUTO(0f);

		public final float offset;

		Direction(float offset) {
			this.offset = offset;
		}

		public Component label() {
			return Component.translatable("pvptricks.kb.dir." + name().toLowerCase(Locale.ROOT));
		}
	}

	/** Kierunek lunge względem kierunku patrzenia. */
	public enum LungeDir {
		LEFT(-90f), RIGHT(90f), BACK(180f), CUSTOM(0f);

		public final float offset;

		LungeDir(float offset) {
			this.offset = offset;
		}

		public Component label() {
			return Component.translatable("pvptricks.ldir.dir." + name().toLowerCase(Locale.ROOT));
		}
	}

	/** Kiedy hit ma trafić względem ticka obrażeń od ognia/trucizny. */
	public enum TickMode {
		/** Tuż po ticku: ofiara ma i-frame'y, hit wchodzi bez bazowego odrzutu. */
		IN_TICK,
		/** Po wygaśnięciu i-frame'ów, przed kolejnym tickiem: pełny hit z odrzutem. */
		BETWEEN;

		public Component label() {
			return Component.translatable("pvptricks.tick.mode." + name().toLowerCase(Locale.ROOT));
		}
	}

	/** Jak działa wsparcie celowania. */
	public enum AimMode {
		/** Przyciąga celownik do hitboxu, gdy z niego zjedziesz. */
		ASSIST,
		/** Sam trzyma celownik na celu. */
		LOCK;

		public Component label() {
			return Component.translatable("pvptricks.aim.mode." + name().toLowerCase(Locale.ROOT));
		}
	}

	/** Którą stroną Easy 360 okrąża blok. */
	public enum Side {
		AUTO, LEFT, RIGHT;

		public Component label() {
			return Component.translatable("pvptricks.e360.side." + name().toLowerCase(Locale.ROOT));
		}
	}

	/** Gdzie perła na łóżko ma spaść. */
	public enum BedTarget {
		/** Na łóżko (albo na wierzch osłony nad nim). */
		BED,
		/** Na blok przed łóżkiem, od strony gracza. */
		FRONT,
		/** Na łóżko albo blok przed nim: co wyjdzie pewniej. */
		ANY;

		public Component label() {
			return Component.translatable("pvptricks.bedpearl.target." + name().toLowerCase(Locale.ROOT));
		}
	}

	/** Jak serwer liczy lot perły. */
	public enum PearlPhysics {
		/** Mod rozpoznaje z każdej własnej perły i pamięta dla serwera. */
		AUTO,
		/** Od 1.21.2: grawitacja przed ruchem. */
		MODERN,
		/** 1.9-1.21.1: ruch przed grawitacją. */
		CLASSIC,
		/** 1.8 (przez ViaVersion): ruch przed grawitacją, start 0,16 w prawo. */
		LEGACY;

		public Component label() {
			return Component.translatable("pvptricks.bedpearl.physics." + name().toLowerCase(Locale.ROOT));
		}
	}

	/** Który tor perły na łóżko. */
	public enum PearlArc {
		/** Ten, po którym częściej stajesz na celu (szybszy przy równej szansie). */
		AUTO,
		/** Płaski: szybki, ale opada prawie poziomo, więc łatwo przelatuje nad celem albo spada przed nim. */
		FLAT,
		/** Wysoki łuk: wolny (kilka sekund), spada stromo. */
		HIGH;

		public Component label() {
			return Component.translatable("pvptricks.bedpearl.arc." + name().toLowerCase(Locale.ROOT));
		}
	}

	/** Czym kolorowane jest ESP graczy. */
	public enum EspColor {
		/** Kolor drużyny gracza (bez drużyny: czerwony). */
		TEAM,
		/** Od zielonego (pełne zdrowie) do czerwonego. */
		HEALTH;

		public Component label() {
			return Component.translatable("pvptricks.esp.color." + name().toLowerCase(Locale.ROOT));
		}
	}

	/** Tryb scaffolda. */
	public enum ScaffoldMode {
		/** Nic nie stawia, tylko kuca na krawędzi. */
		LEGIT,
		/** Sam stawia bloki pod nogami. */
		PLACE;

		public Component label() {
			return Component.translatable("pvptricks.scaffold.mode." + name().toLowerCase(Locale.ROOT));
		}
	}

	/** Perła w gracza: dokąd rzucać. */
	public enum StrikeMode {
		/** Zawsze w miejsce, w którym gracz stoi. */
		AT,
		/** Zawsze przed niego, w stronę, w którą biegnie. */
		LEAD,
		/** Przed niego, gdy ucieka; inaczej na niego. */
		AUTO;

		public Component label() {
			return Component.translatable("pvptricks.pearlstrike.mode." + name().toLowerCase(Locale.ROOT));
		}
	}

	/** Napis kill effectu. */
	public enum KillStyle {
		SAKURA, BLACKHOLE, LIGHTNING, ICE, SUPERNOVA, RANDOM;

		public Component label() {
			return Component.translatable("pvptricks.killfx.style." + name().toLowerCase(Locale.ROOT));
		}

		/** Numer stylu w kill_bloom.vsh; losowy styl losuje się przy każdym zabójstwie. */
		int shader(int random) {
			return this == RANDOM ? Math.floorMod(random, RANDOM.ordinal()) : ordinal();
		}
	}

	public enum ArmorHudMode {
		PERCENT, POINTS;

		public Component label() {
			return Component.translatable("pvptricks.armorhud.mode." + name().toLowerCase(Locale.ROOT));
		}
	}

	public enum KillText {
		NICK, SKILL, RANDOM, NONE;

		public Component label() {
			return Component.translatable("pvptricks.killfx.text." + name().toLowerCase(Locale.ROOT));
		}
	}

	/** Jak klawisz włącza freelook. */
	public enum LookKey {
		/** Kliknięcie przełącza, przytrzymanie działa do puszczenia. */
		BOTH, HOLD, TOGGLE;

		public Component label() {
			return Component.translatable("pvptricks.freelook.key." + name().toLowerCase(Locale.ROOT));
		}
	}

	/** Kiedy klika triggerbot. */
	public enum TriggerMode {
		/** 1.9+: jeden klik, gdy cios się naładuje. */
		CHARGED,
		/** 1.8: ciągłe klikanie w ustawionym tempie, naładowanie nie ma znaczenia. */
		SPAM;

		public Component label() {
			return Component.translatable("pvptricks.trigger.mode." + name().toLowerCase(Locale.ROOT));
		}
	}

	/** Kolor akcentu ClickGUI: dwa końce animowanego gradientu. */
	public enum GuiAccent {
		VIOLET(0xFF6A3DFF, 0xFFC04BFF), BLUE(0xFF2F6BFF, 0xFF3FD0FF), MINT(0xFF00C6A0, 0xFF4BE3FF),
		GREEN(0xFF2BD957, 0xFFB6F23B), RED(0xFFFF3B3B, 0xFFFF8A3B), PINK(0xFFFF4FA3, 0xFFB05CFF), RAINBOW(0, 0);

		public final int from;
		public final int to;

		GuiAccent(int from, int to) {
			this.from = from;
			this.to = to;
		}

		public Component label() {
			return Component.translatable("pvptricks.gui.accent." + name().toLowerCase(Locale.ROOT));
		}
	}

	/** Miejsce elementu HUD: kotwica (ułamek ekranu) i wielkość. */
	public static class HudPos {
		public float x;
		public float y;
		public float scale = 1f;
	}

	/** Miejsce panelu kategorii w ClickGUI (piksele GUI przed skalą menu). */
	public static class PanelPos {
		public int x;
		public int y;
		public boolean collapsed;
	}

	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static final Path PATH = FabricLoader.getInstance().getConfigDir().resolve("pvptricks.json");

	// Knockback displacement
	public boolean kbAlways = false;
	public Direction direction = Direction.LEFT;
	/** Kąt względem kierunku patrzenia, w stopniach; dodatni = w prawo. */
	public int customAngle = 45;
	/** Wysyła START_SPRINTING przed atakiem, żeby serwer zawsze doliczył odrzut ze sprintu. */
	public boolean kbForceSprint = true;

	// Attribute swapping (sloty hotbara 0-8)
	public boolean swapAlways = false;
	public int slot1 = 0;
	public int slot2 = 1;
	public boolean returnToSlot1 = true;

	// Lunge swap
	public boolean lungeAlways = false;

	// Lunge displacement
	public boolean ldirAlways = false;
	public LungeDir lungeDirection = LungeDir.BACK;
	/** Kąt względem kierunku patrzenia, w stopniach; dodatni = w prawo. */
	public int lungeAngle = 135;

	// Hit w ticku ognia/trucizny
	public boolean tickSync = false;
	public TickMode tickMode = TickMode.IN_TICK;

	// Timing pod tarczę
	public boolean shieldTiming = false;

	// Topór na tarczę: hit w podniesioną tarczę idzie toporem z hotbara
	public boolean axeSwap = false;

	// Stun slam: spadając z mace na tarczę - topór i mace w jednym ticku
	public boolean stunSlam = false;

	// Timing krytyków
	public boolean critTiming = false;
	/** Na czas hitu zdejmuje sprint (serwer nie daje krytyka w sprincie). */
	public boolean critDropSprint = true;

	// Wagonik z TNT pod strzałę
	public boolean cartBow = false;

	// Podgląd: u gracza wygląda to tak, jakby robił technikę sam (ruch kamery, przedmiot w ręce, slot na hotbarze)
	public boolean kbShow = true;
	public boolean swapShow = true;
	public boolean lungeShow = true;
	public boolean ldirShow = true;
	public boolean tickShow = false;
	public boolean shieldShow = false;
	public boolean critShow = false;
	public boolean axeShow = true;
	public boolean stunShow = true;
	public boolean cartShow = true;

	// HP nad graczami
	public boolean healthTags = false;

	// Easy 360
	public Side e360Side = Side.AUTO;

	// Skok w ostatnim ticku przed krawędzią
	public boolean edgeJump = false;
	/** Tylko w sprincie - zwykłe zejście z bloku chodem nie skacze. */
	public boolean edgeJumpSprintOnly = true;

	// Czy doskoczę: ramka na bloku, na który patrzysz, i tor skoku
	public boolean jumpCheck = false;
	public boolean jumpCheckPath = true;

	// Perła na łóżko (bedwars)
	public BedTarget bedPearlTarget = BedTarget.BED;
	public PearlPhysics bedPearlPhysics = PearlPhysics.AUTO;
	public PearlArc bedPearlArc = PearlArc.AUTO;
	/** Wykryta fizyka perły na serwerach (adres -> MODERN / CLASSIC / LEGACY). */
	public java.util.Map<String, String> bedPearlServers = new java.util.HashMap<>();
	public boolean bedPearlShow = true;

	// Wind charge pod nogi
	/** Skok razem z wind chargem, jeśli gracz stoi na ziemi. */
	public boolean windJump = true;
	public boolean windShow = true;

	// Perła w wind charge
	/** true: prosto w górę; false: tam, gdzie patrzy gracz. */
	public boolean pearlUp = true;
	/** Ile ticków po perle leci wind charge; im więcej, tym dalej się spotkają. */
	public int pearlDelay = 1;
	public boolean pearlShow = true;

	// Miejsce upadku perły
	public boolean pearlPath = false;

	// Elytra swap
	public boolean elytraShow = true;

	// MLG: wiadro wody pod nogi tuż przed lądowaniem
	public boolean mlg = false;
	public boolean mlgShow = true;

	// Clutch blokami
	public boolean blockClutch = false;
	/** Dostawia blok pod nogi w locie. */
	public boolean clutchCatch = true;
	/** Kładzie slime, siano itp. tuż nad ziemią. */
	public boolean clutchSoft = true;
	/** Od tylu kratek upadku łapie (w pustkę zawsze). */
	public int clutchMinFall = 6;
	public boolean clutchShow = true;
	/** Mówi serwerowi, że patrzysz na stawiany blok (bez tego anticheaty cofają stawianie). */
	public boolean clutchRotate = true;

	// Double tap: miecz + mace w jednym ticku (dwa totemy)
	public boolean doubleTap = false;
	public boolean doubleTapShow = true;

	// Spear macing: lunge w powietrzu + slam mace
	public boolean spearMaceShow = true;

	// Back stab na elytrze: przelot przez cel, w ostatniej chwili zamknięcie elytry i mace
	public boolean backstabShow = true;
	/** Po hicie elytra otwiera się z powrotem. */
	public boolean backstabReopen = true;

	// Wsparcie celowania
	public boolean aimAssist = false;
	public AimMode aimMode = AimMode.ASSIST;
	/** 1-100: jak mocno / jak szybko obraca. */
	public int aimStrength = 30;
	/** Zasięg w kratkach. */
	public int aimRange = 6;
	/** Pole widzenia, w którym szuka celu, w stopniach. */
	public int aimFov = 70;
	public boolean aimPlayersOnly = true;
	/** Tryb pomocy działa tylko przy trzymanym (albo przed chwilą klikniętym) ataku. */
	public boolean aimOnlyAttacking = true;
	/** Kamera rusza się tylko razem z twoją myszą: przy nieruchomej myszy mod nie obraca nic. */
	public boolean aimNeedMouse = true;

	// ESP graczy: widać ich przez ściany
	public boolean esp = false;
	/** Ramka hitboxu. */
	public boolean espBox = true;
	/** Obrys sylwetki (jak efekt świecenia). */
	public boolean espGlow = false;
	/** Linia od celownika do gracza. */
	public boolean espTracers = false;
	/** Nick, HP i odległość pod graczem. */
	public boolean espLabels = true;
	public EspColor espColor = EspColor.TEAM;
	/** Zasięg w kratkach. */
	public int espRange = 128;

	// Przyjaciele: mod w nich nie celuje i nie pozwala ich uderzyć
	public boolean friendsOn = true;
	public boolean friendsBlockHits = true;
	/** Gwiazdka przy nicku nad głową. */
	public boolean friendsTag = true;
	public java.util.List<String> friends = new java.util.ArrayList<>();

	// Auto mace
	public boolean autoMace = false;
	/** Tick po hicie wind charge pod nogi. */
	public boolean autoMaceWind = true;
	public boolean autoMacePlayersOnly = false;
	public boolean autoMaceShow = true;
	/** Przy hicie mace w elytrze: najpierw napierśnik. */
	public boolean maceChest = true;

	// Ucieczka na elytrze
	/** Ile ticków po wind chargu mod otwiera elytrę. */
	public int escapeOpenDelay = 5;
	public boolean escapeShow = true;

	// HUD: panele i ich miejsce (kotwica jako ułamek ekranu, patrz HudPanels)
	public boolean hudShowStatus = true;
	public boolean hudShowBinds = false;
	public float hudStatusX = 1.0f;
	public float hudStatusY = 1.0f;
	public float hudBindsX = 0.0f;
	public float hudBindsY = 0.12f;
	/** Wielkość paneli (0.5-2.0), zmieniana kółkiem myszy na ekranie "Przesuń HUD". */
	public float hudStatusScale = 1.0f;
	public float hudBindsScale = 1.0f;
	/** Bindy schowane z panelu (id klawisza, np. key.pvptricks.gui). */
	public java.util.List<String> hudHiddenBinds = new java.util.ArrayList<>();

	// Ruch: auto sprint, freecam, scaffold
	public boolean autoSprint = false;
	/** Prędkość freecamu w dziesiątych częściach kratki na tick. */
	public int freecamSpeed = 6;
	public LookKey freelookKey = LookKey.BOTH;
	public boolean scaffold = false;
	public ScaffoldMode scaffoldMode = ScaffoldMode.LEGIT;
	/** Legit: tylko z blokiem w ręce. */
	public boolean scaffoldBlockOnly = true;
	/** Legit: tylko gdy idziesz do tyłu (klasyczne mostkowanie). */
	public boolean scaffoldBackOnly = false;
	/** Legit: ile ticków trzymać Shift po wykryciu krawędzi. */
	public int scaffoldSneakTicks = 3;
	/** Stawianie: wyślij serwerowi spojrzenie na stawiany blok. */
	public boolean scaffoldRotate = true;

	// Storage ESP i item ESP
	public boolean storageEsp = false;
	public int storageEspRange = 64;
	public boolean storageEspChests = true;
	public boolean storageEspEnder = true;
	public boolean storageEspShulkers = true;
	public boolean storageEspBarrels = true;
	/** Lejki, dozowniki, podajniki, piece. */
	public boolean storageEspOther = false;
	public boolean storageEspFill = true;
	public boolean storageEspTracers = false;
	public boolean itemEsp = false;
	public int itemEspRange = 32;
	public boolean itemEspBox = true;
	public boolean itemEspLabels = true;

	// Anti-miss, fullbright, block ESP, hit color, celownik
	public boolean antiMiss = false;
	/** Tylko z bronią w ręce (miecz, topór, mace, trójząb, włócznia). */
	public boolean antiMissWeaponOnly = true;
	public boolean fullbright = false;
	public int fullbrightStrength = 100;
	public boolean blockEsp = false;
	/** Zasięg w chunkach. */
	public int blockEspRange = 4;
	public boolean blockEspBeds = true;
	public boolean blockEspSpawners = true;
	public boolean blockEspDebris = true;
	public boolean blockEspDiamonds = false;
	public boolean blockEspEmeralds = false;
	public boolean blockEspFill = true;
	public boolean blockEspTracers = false;
	public boolean hitFx = false;
	public boolean hitFxFlash = true;
	public boolean hitFxNumbers = true;
	public boolean crosshair = false;
	public int crosshairLength = 4;
	public int crosshairGap = 2;
	public int crosshairThickness = 1;
	public boolean crosshairDot = false;
	public boolean crosshairOutline = true;
	public boolean crosshairCooldown = true;

	// Combo, perła na ucieczkę, bridge assist, auto totem
	public boolean combo = false;
	public boolean autoPearl = false;
	/** Sama rzuca przy HP (z absorpcją) najwyżej tyle i wrogu bliżej niż 6 kratek. */
	public int autoPearlHealth = 6;
	public boolean autoPearlShow = true;
	public boolean bridgeAssist = false;
	public int bridgeAssistStrength = 50;
	public boolean autoTotem = false;
	/** Gdy lewa ręka trzyma coś innego: zamień dopiero przy tylu HP; 20 = totem zawsze. */
	public int autoTotemHealth = 20;
	/** Ticki czekania przed włożeniem totemu (wygląda mniej automatycznie). */
	public int autoTotemDelay = 1;

	// Zoom, triggerbot, perły na gracza
	public boolean zoom = true;
	/** Przybliżenie po wciśnięciu klawisza (razy). */
	public int zoomFactor = 4;
	/** false = działa przy przytrzymaniu, true = wciśnięcie włącza i wyłącza. */
	public boolean zoomToggle = false;
	public boolean zoomAnim = true;
	/** Czas animacji przybliżania w milisekundach. */
	public int zoomAnimMs = 200;
	public boolean zoomScroll = true;
	/** Przybliżenie ustawione kółkiem zostaje na następny zoom. */
	public boolean zoomKeepScroll = false;
	public boolean zoomSlowMouse = true;
	public boolean triggerBot = false;
	public TriggerMode triggerMode = TriggerMode.CHARGED;
	/** Tryb 1.8: średnio tyle kliknięć na sekundę. */
	public int triggerCps = 12;
	/** Tryb 1.8: o tyle procent przerwa między kliknięciami może być krótsza albo dłuższa. */
	public int triggerSpread = 25;
	/** Klika tylko, gdy gracz trzyma przycisk ataku. */
	public boolean triggerHold = false;
	/** Klika przy takim naładowaniu ciosu (%). */
	public int triggerCharge = 95;
	/** Losowe opóźnienie kliknięcia: od 0 do tylu ticków. */
	public int triggerDelay = 1;
	public boolean triggerPlayersOnly = true;
	public boolean triggerWeaponOnly = true;
	public StrikeMode pearlStrikeMode = StrikeMode.AUTO;
	/** Tyle kratek przed uciekającym graczem. */
	public int pearlStrikeLead = 2;
	public boolean pearlStrikeShow = true;
	public boolean pearlFollow = false;
	/** Najdalej tak daleko od ciebie przeciwnik może wylądować, żeby mod leciał za nim. */
	public int pearlFollowRange = 40;
	/** Rzuca tylko, gdy wyląduje najwyżej tyle kratek od miejsca przeciwnika. */
	public int pearlFollowError = 3;
	/** Tyle ticków czekania przed rzutem za przeciwnikiem. */
	public int pearlFollowDelay = 0;
	public boolean pearlFollowShow = true;

	// Pajęczyna pod nogi
	/** Sama stawia po twoim trafieniu; klawisz działa zawsze. */
	public boolean webAuto = false;
	/** Tyle ticków ruchu celu do przodu (ping dolicza się sam). */
	public int webLead = 2;
	public boolean webShow = true;

	// Auto crystal: trzy niezależne części
	public boolean autoCrystal = false;
	public boolean crystalBreak = true;
	public boolean crystalPlace = false;
	public boolean crystalObsidian = false;
	/** Wysadza tylko kryształy postawione przez ciebie. */
	public boolean crystalOnlyMine = true;
	public int crystalBreakDelay = 0;
	public int crystalPlaceDelay = 2;
	/** Mod sam stawia tylko tam, gdzie wybuch zabierze celowi co najmniej tyle HP. */
	public int crystalMinDamage = 4;
	public boolean crystalShow = true;

	// Anchor na klik
	/** Ticki między postawieniem, ładowaniem i detonacją. */
	public int anchorDelay = 1;
	public boolean anchorShow = true;

	// Anti-web
	public boolean antiWeb = false;
	public int antiWebDelay = 2;
	public boolean antiWebPickUp = true;
	public boolean antiWebShow = true;

	// Auto tarcza
	public boolean autoShield = false;
	public boolean autoShieldMace = true;
	public boolean autoShieldArrows = true;
	/** Obraca kamerę do zagrożenia; bez tego tarcza idzie w górę tylko, gdy stoisz przodem. */
	public boolean autoShieldTurn = false;

	// Auto refill
	public boolean autoRefill = false;
	public int refillThreshold = 4;
	public int refillDelay = 2;
	public boolean refillPearls = true;
	public boolean refillWind = true;
	public boolean refillGapples = true;

	// Auto armor
	public boolean autoArmor = false;
	public int autoArmorDelay = 3;
	public boolean autoArmorKeepElytra = true;
	/** Część z tyloma procentami wytrzymałości (lub mniej) zamienia na zdrowszą; 0 wyłącza. */
	public int autoArmorDurability = 5;

	// Celownik łuku
	public boolean bowAim = false;
	public boolean bowAimPath = false;

	// Auto gapple
	public boolean autoGapple = false;
	public int autoGappleHealth = 10;
	/** Poniżej tylu HP je enchantowane. */
	public int autoGappleNotch = 5;

	// Mace alarm
	public boolean maceAlarm = false;
	public boolean maceAlarmSound = true;
	/** Ostrzega też przed spadającymi bez mace w ręce (mogą ją wyjąć w ostatnim ticku). */
	public boolean maceAlarmAny = false;

	// Kill effect
	public boolean killFx = false;
	public KillText killFxText = KillText.NICK;
	public KillStyle killFxStyle = KillStyle.SAKURA;
	public int killFxPetals = 80;
	public boolean killFxSound = true;

	// Zapis czatu
	public boolean chatLog = false;
	/** Folder wpisany przez gracza (patrz ChatLog.resolve); pusty: "chat" w folderze gry. */
	public String chatLogFolder = "";

	/** Profil wczytywany sam po wejściu na serwer: adres (Session.key) -> nazwa profilu. */
	public java.util.Map<String, String> profileServers = new java.util.HashMap<>();

	/** Znak, od którego zaczynają się komendy moda na czacie. */
	public String commandPrefix = ";";

	// Kosmiczny styl: niebo
	public boolean cosmicSky = true;
	public int cosmicStrength = 100;
	/** Słaby kosmos widoczny też w dzień. */
	public boolean cosmicDay = false;
	public boolean cosmicHideStars = true;
	public boolean cosmicSkyColor = true;
	public boolean cosmicMeteors = true;
	public boolean cosmicTwinkle = true;
	public boolean cosmicNebulae = true;
	public boolean cosmicPlanet = true;
	public boolean cosmicAurora = true;
	/** Księżyc z shadera (fazy z gry, kratery, poświata) zamiast płaskiego. */
	public boolean cosmicMoon = true;
	/** Czarna dziura z dyskiem i ugięciem światła zamiast nieba Endu. */
	public boolean cosmicEndHole = true;

	// No render
	public boolean noRender = false;
	public boolean noRenderFire = true;
	public boolean noRenderWater = true;
	public boolean noRenderPumpkin = true;
	public boolean noRenderHurtcam = true;
	public boolean noRenderExplosions = false;
	public boolean noRenderTotem = false;

	// Elementy HUD
	public boolean keystrokes = false;
	public boolean potionHud = false;
	/** Chowa ikony efektów gry w prawym górnym rogu. */
	public boolean potionHudHideVanilla = true;
	public boolean inventoryHud = false;
	public boolean inventoryHudGrid = true;
	public boolean inventoryHudSummary = true;
	public boolean armorHud = false;
	public ArmorHudMode armorHudMode = ArmorHudMode.PERCENT;
	/** Obok siebie zamiast jedna pod drugą. */
	public boolean armorHudFlat = false;
	public boolean armorHudHands = true;
	/** Ostrzega, gdy części zbroi zostanie tyle procent; 0 wyłącza. */
	public int armorHudWarn = 15;
	public boolean targetHud = false;
	public boolean cooldownHud = false;
	public boolean coordsHud = false;
	public boolean coordsHudNether = true;
	public java.util.Map<String, HudPos> hudElements = new java.util.HashMap<>();

	// Watermark w lewym górnym rogu
	public boolean watermark = true;
	public boolean watermarkVersion = true;
	public boolean watermarkFps = true;
	public boolean watermarkPing = true;
	public boolean watermarkServer = false;
	/** Kotwica jak przy panelach HUD (ułamek ekranu) i wielkość 0.5-2.0. */
	public float watermarkX = 0f;
	public float watermarkY = 0f;
	public float watermarkScale = 1f;

	// ClickGUI
	public GuiAccent guiAccent = GuiAccent.VIOLET;
	public boolean guiBlur = true;
	/** Ruchomy kosmos za panelami ClickGUI zamiast rozmycia. */
	public boolean guiCosmicBackground = true;
	/** Kosmos z górami i zorzą zamiast panoramy w menu głównym, logo Shake na środku. */
	public boolean menuCosmic = true;
	/** Wielkość menu w procentach. */
	public int guiScale = 100;
	/** Pozycje paneli po przeciągnięciu, klucz = id kategorii. */
	public java.util.Map<String, PanelPos> guiPanels = new java.util.HashMap<>();

	public float yawOffset() {
		return direction == Direction.CUSTOM ? customAngle : direction.offset;
	}

	public float lungeYawOffset() {
		return lungeDirection == LungeDir.CUSTOM ? lungeAngle : lungeDirection.offset;
	}

	public static Config load() {
		try {
			if (Files.exists(PATH)) {
				Config c = GSON.fromJson(Files.readString(PATH), Config.class);
				if (c != null) {
					c.sanitize();
					return c;
				}
			}
		} catch (Exception e) {
			PvpTricksMod.LOGGER.warn("Nie udało się wczytać configu, używam domyślnego", e);
		}
		return new Config();
	}

	public void save() {
		try {
			Files.writeString(PATH, GSON.toJson(this));
		} catch (Exception e) {
			PvpTricksMod.LOGGER.warn("Nie udało się zapisać configu", e);
		}
	}

	/** Pola wspólne dla wszystkich profili (początki nazw): wygląd, przyjaciele i ustawienia samego klienta. */
	private static final java.util.List<String> NOT_IN_PROFILE = java.util.List.of("gui", "hud", "menuCosmic", "watermark", "friends",
			"chatLog", "commandPrefix", "bedPearlServers", "profileServers");

	private static boolean inProfile(String field) {
		return NOT_IN_PROFILE.stream().noneMatch(field::startsWith);
	}

	/** Moduły i ich ustawienia, do zapisania w profilu. */
	JsonObject toProfile() {
		JsonObject all = GSON.toJsonTree(this).getAsJsonObject();
		for (String name : java.util.List.copyOf(all.keySet())) if (!inProfile(name)) all.remove(name);
		return all;
	}

	/**
	 * Wczytuje profil do tego samego obiektu, bo menu i moduły trzymają do niego odwołania. Ustawienia,
	 * których w profilu nie ma (starsza wersja moda), zostają bez zmian.
	 */
	void applyProfile(JsonObject profile) {
		JsonObject all = GSON.toJsonTree(this).getAsJsonObject();
		for (var entry : profile.entrySet()) if (inProfile(entry.getKey())) all.add(entry.getKey(), entry.getValue());
		Config loaded = GSON.fromJson(all, Config.class);
		loaded.sanitize();
		try {
			for (java.lang.reflect.Field field : Config.class.getFields()) {
				if (java.lang.reflect.Modifier.isStatic(field.getModifiers()) || !inProfile(field.getName())) continue;
				field.set(this, field.get(loaded));
			}
		} catch (IllegalAccessException e) {
			throw new IllegalStateException(e);
		}
	}

	private void sanitize() {
		if (direction == null) direction = Direction.LEFT;
		if (tickMode == null) tickMode = TickMode.IN_TICK;
		if (lungeDirection == null) lungeDirection = LungeDir.BACK;
		if (e360Side == null) e360Side = Side.AUTO;
		if (bedPearlTarget == null) bedPearlTarget = BedTarget.BED;
		if (bedPearlPhysics == null) bedPearlPhysics = PearlPhysics.AUTO;
		if (bedPearlArc == null) bedPearlArc = PearlArc.AUTO;
		if (bedPearlServers == null) bedPearlServers = new java.util.HashMap<>();
		pearlDelay = Math.clamp(pearlDelay, 0, 4);
		escapeOpenDelay = Math.clamp(escapeOpenDelay, 2, 12);
		if (aimMode == null) aimMode = AimMode.ASSIST;
		aimStrength = Math.clamp(aimStrength, 1, 100);
		aimRange = Math.clamp(aimRange, 3, 8);
		aimFov = Math.clamp(aimFov, 20, 180);
		if (espColor == null) espColor = EspColor.TEAM;
		espRange = Math.clamp(espRange, 8, 256);
		if (friends == null) friends = new java.util.ArrayList<>();
		friends.removeIf(name -> name == null || name.isBlank());
		customAngle = Math.clamp(customAngle, -180, 180);
		lungeAngle = Math.clamp(lungeAngle, -180, 180);
		slot1 = Math.clamp(slot1, 0, 8);
		slot2 = Math.clamp(slot2, 0, 8);
		hudStatusX = clamp01(hudStatusX, 1f);
		hudStatusY = clamp01(hudStatusY, 1f);
		hudBindsX = clamp01(hudBindsX, 0f);
		hudBindsY = clamp01(hudBindsY, 0.12f);
		hudStatusScale = Float.isFinite(hudStatusScale) ? Math.clamp(hudStatusScale, 0.5f, 2f) : 1f;
		hudBindsScale = Float.isFinite(hudBindsScale) ? Math.clamp(hudBindsScale, 0.5f, 2f) : 1f;
		if (hudHiddenBinds == null) hudHiddenBinds = new java.util.ArrayList<>();
		watermarkX = clamp01(watermarkX, 0f);
		watermarkY = clamp01(watermarkY, 0f);
		watermarkScale = Float.isFinite(watermarkScale) ? Math.clamp(watermarkScale, 0.5f, 2f) : 1f;
		freecamSpeed = Math.clamp(freecamSpeed, 1, 30);
		if (freelookKey == null) freelookKey = LookKey.BOTH;
		if (scaffoldMode == null) scaffoldMode = ScaffoldMode.LEGIT;
		scaffoldSneakTicks = Math.clamp(scaffoldSneakTicks, 1, 8);
		storageEspRange = Math.clamp(storageEspRange, 16, 160);
		itemEspRange = Math.clamp(itemEspRange, 8, 96);
		fullbrightStrength = Math.clamp(fullbrightStrength, 10, 100);
		blockEspRange = Math.clamp(blockEspRange, 1, 8);
		crosshairLength = Math.clamp(crosshairLength, 1, 10);
		crosshairGap = Math.clamp(crosshairGap, 0, 8);
		crosshairThickness = Math.clamp(crosshairThickness, 1, 3);
		autoPearlHealth = Math.clamp(autoPearlHealth, 1, 20);
		bridgeAssistStrength = Math.clamp(bridgeAssistStrength, 1, 100);
		autoTotemHealth = Math.clamp(autoTotemHealth, 1, 20);
		autoTotemDelay = Math.clamp(autoTotemDelay, 0, 10);
		zoomFactor = Math.clamp(zoomFactor, 2, 30);
		zoomAnimMs = Math.clamp(zoomAnimMs, 0, 1000);
		triggerCharge = Math.clamp(triggerCharge, 50, 100);
		triggerDelay = Math.clamp(triggerDelay, 0, 6);
		if (triggerMode == null) triggerMode = TriggerMode.CHARGED;
		triggerCps = Math.clamp(triggerCps, 1, 20);
		triggerSpread = Math.clamp(triggerSpread, 0, 50);
		if (pearlStrikeMode == null) pearlStrikeMode = StrikeMode.AUTO;
		pearlStrikeLead = Math.clamp(pearlStrikeLead, 0, 6);
		pearlFollowRange = Math.clamp(pearlFollowRange, 8, 80);
		pearlFollowError = Math.clamp(pearlFollowError, 1, 8);
		pearlFollowDelay = Math.clamp(pearlFollowDelay, 0, 10);
		webLead = Math.clamp(webLead, 0, 8);
		crystalBreakDelay = Math.clamp(crystalBreakDelay, 0, 10);
		crystalPlaceDelay = Math.clamp(crystalPlaceDelay, 1, 20);
		crystalMinDamage = Math.clamp(crystalMinDamage, 1, 20);
		anchorDelay = Math.clamp(anchorDelay, 0, 10);
		antiWebDelay = Math.clamp(antiWebDelay, 0, 20);
		refillThreshold = Math.clamp(refillThreshold, 0, 15);
		refillDelay = Math.clamp(refillDelay, 1, 20);
		autoGappleHealth = Math.clamp(autoGappleHealth, 1, 19);
		autoGappleNotch = Math.clamp(autoGappleNotch, 0, 19);
		if (killFxText == null) killFxText = KillText.NICK;
		if (killFxStyle == null) killFxStyle = KillStyle.SAKURA;
		clutchMinFall = Math.clamp(clutchMinFall, 4, 30);
		autoArmorDelay = Math.clamp(autoArmorDelay, 0, 20);
		autoArmorDurability = Math.clamp(autoArmorDurability, 0, 50);
		if (armorHudMode == null) armorHudMode = ArmorHudMode.PERCENT;
		armorHudWarn = Math.clamp(armorHudWarn, 0, 50);
		killFxPetals = Math.clamp(killFxPetals, 10, 300);
		if (chatLogFolder == null) chatLogFolder = "";
		if (profileServers == null) profileServers = new java.util.HashMap<>();
		if (!validPrefix(commandPrefix)) commandPrefix = ";";
		if (hudElements == null) hudElements = new java.util.HashMap<>();
		hudElements.values().removeIf(java.util.Objects::isNull);
		for (HudPos p : hudElements.values()) {
			p.x = clamp01(p.x, 0f);
			p.y = clamp01(p.y, 0f);
			p.scale = Float.isFinite(p.scale) ? Math.clamp(p.scale, 0.5f, 2f) : 1f;
		}
		// Watermark z 1.14.x miał własne pola miejsca.
		if (!hudElements.containsKey("watermark") && (watermarkX != 0f || watermarkY != 0f || watermarkScale != 1f)) {
			HudPos p = new HudPos();
			p.x = watermarkX;
			p.y = watermarkY;
			p.scale = watermarkScale;
			hudElements.put("watermark", p);
		}
		cosmicStrength = Math.clamp(cosmicStrength, 10, 100);
		if (guiAccent == null) guiAccent = GuiAccent.VIOLET;
		guiScale = Math.clamp(guiScale, 50, 150);
		if (guiPanels == null) guiPanels = new java.util.HashMap<>();
		guiPanels.values().removeIf(java.util.Objects::isNull);
	}

	/** Jeden znak, który nie jest literą, cyfrą ani "/" (tym zaczynają się komendy gry). */
	public static boolean validPrefix(String s) {
		return s != null && s.length() == 1 && s.charAt(0) > ' ' && !Character.isLetterOrDigit(s.charAt(0)) && s.charAt(0) != '/';
	}

	private static float clamp01(float v, float fallback) {
		return Float.isFinite(v) ? Math.clamp(v, 0f, 1f) : fallback;
	}
}
