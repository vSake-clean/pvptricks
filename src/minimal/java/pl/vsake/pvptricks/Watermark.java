package pl.vsake.pvptricks;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.util.Util;

/**
 * Watermark: logo, "Shake Client" gradientem i wybrane informacje (wersja, FPS, ping, serwer). Miejsce
 * i wielkość ustawia się na ekranie "Przesuń HUD", kotwica działa jak przy panelach HUD.
 *
 * Wersja minimalistyczna: treść i szerokość odświeżają się 10 razy na sekundę zamiast dwa razy na klatkę.
 */
public final class Watermark extends HudElement {
	private static final int PAD = 5;
	private static final int H = 15;

	private static final long REFRESH_MS = 100;

	private static List<String> infoCache = List.of();
	private static int widthCache;
	private static long infoTime = -REFRESH_MS;

	public static final Watermark INSTANCE = new Watermark();

	private Watermark() {
		super("watermark", "pvptricks.gui.watermark", 0f, 0f);
	}

	@Override
	public boolean enabled() {
		return PvpTricksMod.config.watermark;
	}

	@Override
	public void setEnabled(boolean on) {
		PvpTricksMod.config.watermark = on;
	}

	private static void refresh(Minecraft client) {
		long now = Util.getMillis();
		if (now - infoTime < REFRESH_MS) return;
		infoTime = now;
		infoCache = info(client);
		Font font = client.font;
		int w = PAD + Theme.LOGO_W + 4 + font.width(Theme.NAME) + font.width(" " + Theme.SUFFIX);
		for (String s : infoCache) w += font.width(" | " + s);
		widthCache = w + PAD;
	}

	private static List<String> info(Minecraft client) {
		Config cfg = PvpTricksMod.config;
		List<String> info = new ArrayList<>();
		if (cfg.watermarkVersion) info.add("v" + Theme.VERSION);
		if (cfg.watermarkFps) info.add(client.getFps() + " fps");
		if (cfg.watermarkPing && client.player != null && client.getConnection() != null && !client.isLocalServer()) {
			PlayerInfo entry = client.getConnection().getPlayerInfo(client.player.getUUID());
			if (entry != null) info.add(entry.getLatency() + " ms");
		}
		if (cfg.watermarkServer) {
			ServerData server = client.getCurrentServer();
			info.add(client.isLocalServer() || server == null ? "singleplayer" : server.ip);
		}
		return info;
	}

	@Override
	public int width(Minecraft client, boolean preview) {
		refresh(client);
		return widthCache;
	}

	@Override
	public int height(Minecraft client, boolean preview) {
		return H;
	}

	@Override
	protected void draw(GuiGraphicsExtractor c, Minecraft client, boolean preview) {
		Font font = client.font;
		int w = width(client, preview);
		List<String> info = infoCache;
		panel(c, w, H);
		int cx = PAD;
		Theme.logo(c, cx, 4, 1, false);
		cx += Theme.LOGO_W + 4;
		cx += Theme.gradientText(c, font, Theme.NAME, cx, 4, 0);
		c.text(font, " " + Theme.SUFFIX, cx, 4, TEXT);
		cx += font.width(" " + Theme.SUFFIX);
		for (String part : info) {
			c.text(font, " | ", cx, 4, DIM);
			cx += font.width(" | ");
			c.text(font, part, cx, 4, TEXT);
			cx += font.width(part);
		}
	}
}
