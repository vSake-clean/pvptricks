package pl.vsake.pvptricks;

import java.util.HashSet;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.gizmos.TextGizmo;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.scores.Team;

/**
 * ESP graczy: innych graczy widać przez ściany. Do wyboru ramka hitboxu, obrys sylwetki (ten sam,
 * którym gra rysuje efekt świecenia), linia od celownika i podpis pod nogami (nick, HP, odległość).
 * Przyjaciele są zawsze błękitni; reszta w kolorze swojej drużyny albo według zdrowia.
 *
 * Wersja minimalistyczna: gracze poza ekranem nie dostają ramki ani podpisu (linia od celownika zostaje).
 */
public final class PlayerEsp {
	private static final int FRIEND_RGB = 0x55FFFF;
	private static final int NO_TEAM_RGB = 0xFF5555;
	private static final float BOX_WIDTH = 2.0f;
	private static final float TRACER_WIDTH = 1.5f;
	/** Podpis tej wielkości ma litery jak nick nad głową. */
	private static final float LABEL_SCALE = 0.4f;
	/** Dalej niż tyle kratek podpis rośnie z odległością, żeby dało się go przeczytać. */
	private static final double LABEL_NEAR = 12.0;

	/** Ilu graczy narysowała ostatnia klatka (do testów). */
	public static int lastDrawn;
	/**
	 * Id graczy z obrysem, liczone raz na tick i podmieniane w całości: o obrys pyta też wątek moda
	 * EntityCulling (żeby nie chować gracza za ścianą), a z niego nie wolno sięgać do stanu gry.
	 */
	private static volatile Set<Integer> outlined = Set.of();

	private PlayerEsp() {
	}

	/** Czy ten gracz jest teraz pokazywany przez ESP. */
	public static boolean shows(Entity entity) {
		Config cfg = PvpTricksMod.config;
		if (!cfg.esp || !(entity instanceof AbstractClientPlayer other)) return false;
		LocalPlayer self = Minecraft.getInstance().player;
		if (self == null || other == self || !other.isAlive() || other.isSpectator()) return false;
		return other.distanceToSqr(self) <= (double) cfg.espRange * cfg.espRange;
	}

	/** Koniec ticka klienta: którzy gracze mają teraz obrys. */
	public static void tick(Minecraft client) {
		Config cfg = PvpTricksMod.config;
		if (!cfg.esp || !cfg.espGlow || client.level == null || client.player == null) {
			reset();
			return;
		}
		Set<Integer> ids = new HashSet<>();
		for (AbstractClientPlayer other : client.level.players()) {
			if (shows(other)) ids.add(other.getId());
		}
		if (!ids.equals(outlined)) outlined = Set.copyOf(ids);
	}

	public static void reset() {
		if (!outlined.isEmpty()) outlined = Set.of();
	}

	/** Z MinecraftClient.hasOutline: gra (i mod EntityCulling) traktuje gracza jak świecącego. */
	public static boolean glows(Entity entity) {
		Set<Integer> ids = outlined;
		return !ids.isEmpty() && ids.contains(entity.getId());
	}

	/** Kolor obrysu sylwetki; dla bytów spoza ESP zostaje ten, który wyliczyła gra. */
	public static int outlineColor(Entity entity, int current) {
		if (current == 0 || !(entity instanceof Player other) || !glows(entity)) return current;
		return 0xFF000000 | rgb(other);
	}

	private static int rgb(Player other) {
		if (Friends.is(other)) return FRIEND_RGB;
		if (PvpTricksMod.config.espColor == Config.EspColor.HEALTH) {
			float ratio = Math.clamp(other.getHealth() / Math.max(1f, other.getMaxHealth()), 0f, 1f);
			int red = ratio > 0.5f ? Math.round(255f * (1f - ratio) * 2f) : 255;
			int green = ratio > 0.5f ? 255 : Math.round(255f * ratio * 2f);
			return red << 16 | green << 8 | 0x30;
		}
		Team team = other.getTeam();
		Integer color = team == null ? null : team.getColor().map(net.minecraft.world.scores.TeamColor::rgb).orElse(null);
		return color == null ? NO_TEAM_RGB : color;
	}

	/** Z Camera.update: ramki, linie i podpisy liniami gry, rysowane ponad wszystkim. */
	public static void frame(Entity focused, float tickProgress) {
		lastDrawn = 0;
		Config cfg = PvpTricksMod.config;
		Minecraft client = Minecraft.getInstance();
		ClientLevel world = client.level;
		if (!cfg.esp || world == null || client.player == null || focused == null) return;
		if (!cfg.espBox && !cfg.espTracers && !cfg.espLabels) return;
		try {
			Vec3 eye = focused.getEyePosition(tickProgress);
			// Linia zaczyna się kawałek przed oczami, więc na ekranie wychodzi spod celownika.
			Vec3 origin = eye.add(focused.getViewVector(tickProgress));
			for (AbstractClientPlayer other : world.players()) {
				if (other == focused || !shows(other)) continue;
				Vec3 pos = other.getPosition(tickProgress);
				AABB box = other.getBoundingBox().move(pos.subtract(other.position()));
				int rgb = rgb(other);
				double distance = eye.distanceTo(box.getCenter());
				float grow = (float) Math.max(1.0, distance / LABEL_NEAR);
				// Podpis jest szerszy od ramki, więc przy krawędzi ekranu liczy się z zapasem.
				boolean visible = ViewCull.visible(cfg.espLabels ? box.inflate(2.0 * grow) : box);
				if (cfg.espBox && visible) {
					Gizmos.cuboid(box, GizmoStyle.stroke(0xFF000000 | rgb, BOX_WIDTH)).setAlwaysOnTop();
				}
				if (cfg.espTracers) {
					Gizmos.line(origin, box.getCenter(), 0xC0000000 | rgb, TRACER_WIDTH).setAlwaysOnTop();
				}
				if (cfg.espLabels && visible) {
					float scale = LABEL_SCALE * grow;
					String label = other.getScoreboardName() + " " + HealthTags.number(other.getHealth()) + "❤ "
							+ Math.round(distance) + "m";
					// Pusty "adjustLeft" stylu znaczy tekst wyśrodkowany na punkcie; tekst idzie w dół od punktu.
					Gizmos.billboardText(label, new Vec3(pos.x, box.minY - 0.12 * scale / LABEL_SCALE, pos.z),
							TextGizmo.Style.forColorAndCentered(0xFF000000 | rgb).withScale(scale)).setAlwaysOnTop();
				}
				lastDrawn++;
			}
		} catch (IllegalStateException e) {
			// Poza klatką renderowania gra nie przyjmuje linii.
		}
	}
}
