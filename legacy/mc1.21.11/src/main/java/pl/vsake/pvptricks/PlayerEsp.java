package pl.vsake.pvptricks;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.render.DrawStyle;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.scoreboard.AbstractTeam;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.debug.gizmo.GizmoDrawing;
import net.minecraft.world.debug.gizmo.TextGizmo;

import java.util.HashSet;
import java.util.Set;

/**
 * ESP graczy: innych graczy widać przez ściany. Do wyboru ramka hitboxu, obrys sylwetki (ten sam,
 * którym gra rysuje efekt świecenia), linia od celownika i podpis pod nogami (nick, HP, odległość).
 * Przyjaciele są zawsze błękitni; reszta w kolorze swojej drużyny albo według zdrowia.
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
		if (!cfg.esp || !(entity instanceof AbstractClientPlayerEntity other)) return false;
		ClientPlayerEntity self = MinecraftClient.getInstance().player;
		if (self == null || other == self || !other.isAlive() || other.isSpectator()) return false;
		return other.squaredDistanceTo(self) <= (double) cfg.espRange * cfg.espRange;
	}

	/** Koniec ticka klienta: którzy gracze mają teraz obrys. */
	public static void tick(MinecraftClient client) {
		Config cfg = PvpTricksMod.config;
		if (!cfg.esp || !cfg.espGlow || client.world == null || client.player == null) {
			reset();
			return;
		}
		Set<Integer> ids = new HashSet<>();
		for (AbstractClientPlayerEntity other : client.world.getPlayers()) {
			if (shows(other)) ids.add(other.getId());
		}
		outlined = Set.copyOf(ids);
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
		if (current == 0 || !(entity instanceof PlayerEntity other) || !glows(entity)) return current;
		return 0xFF000000 | rgb(other);
	}

	private static int rgb(PlayerEntity other) {
		if (Friends.is(other)) return FRIEND_RGB;
		if (PvpTricksMod.config.espColor == Config.EspColor.HEALTH) {
			float ratio = Math.clamp(other.getHealth() / Math.max(1f, other.getMaxHealth()), 0f, 1f);
			int red = ratio > 0.5f ? Math.round(255f * (1f - ratio) * 2f) : 255;
			int green = ratio > 0.5f ? 255 : Math.round(255f * ratio * 2f);
			return red << 16 | green << 8 | 0x30;
		}
		AbstractTeam team = other.getScoreboardTeam();
		Integer color = team == null ? null : team.getColor().getColorValue();
		return color == null ? NO_TEAM_RGB : color;
	}

	/** Z Camera.update: ramki, linie i podpisy liniami gry, rysowane ponad wszystkim. */
	public static void frame(Entity focused, float tickProgress) {
		lastDrawn = 0;
		Config cfg = PvpTricksMod.config;
		MinecraftClient client = MinecraftClient.getInstance();
		ClientWorld world = client.world;
		if (!cfg.esp || world == null || client.player == null || focused == null) return;
		if (!cfg.espBox && !cfg.espTracers && !cfg.espLabels) return;
		try {
			Vec3d eye = focused.getCameraPosVec(tickProgress);
			// Linia zaczyna się kawałek przed oczami, więc na ekranie wychodzi spod celownika.
			Vec3d origin = eye.add(focused.getRotationVec(tickProgress));
			for (AbstractClientPlayerEntity other : world.getPlayers()) {
				if (other == focused || !shows(other)) continue;
				Vec3d pos = other.getLerpedPos(tickProgress);
				Box box = other.getBoundingBox().offset(pos.subtract(other.getEntityPos()));
				int rgb = rgb(other);
				if (cfg.espBox) {
					GizmoDrawing.box(box, DrawStyle.stroked(0xFF000000 | rgb, BOX_WIDTH)).ignoreOcclusion();
				}
				if (cfg.espTracers) {
					GizmoDrawing.line(origin, box.getCenter(), 0xC0000000 | rgb, TRACER_WIDTH).ignoreOcclusion();
				}
				if (cfg.espLabels) {
					double distance = eye.distanceTo(box.getCenter());
					float scale = LABEL_SCALE * (float) Math.max(1.0, distance / LABEL_NEAR);
					String label = other.getNameForScoreboard() + " " + HealthTags.number(other.getHealth()) + "❤ "
							+ Math.round(distance) + "m";
					// Pusty "adjustLeft" stylu znaczy tekst wyśrodkowany na punkcie; tekst idzie w dół od punktu.
					GizmoDrawing.text(label, new Vec3d(pos.x, box.minY - 0.12 * scale / LABEL_SCALE, pos.z),
							TextGizmo.Style.left(0xFF000000 | rgb).scaled(scale)).ignoreOcclusion();
				}
				lastDrawn++;
			}
		} catch (IllegalStateException e) {
			// Poza klatką renderowania gra nie przyjmuje linii.
		}
	}
}
