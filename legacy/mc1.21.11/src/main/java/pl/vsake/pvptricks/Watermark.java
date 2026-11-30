package pl.vsake.pvptricks;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.client.network.ServerInfo;

import java.util.ArrayList;
import java.util.List;

/**
 * Watermark: logo, "Shake Client" gradientem i wybrane informacje (wersja, FPS, ping, serwer). Miejsce
 * i wielkość ustawia się na ekranie "Przesuń HUD", kotwica działa jak przy panelach HUD.
 */
public final class Watermark extends HudElement {
	private static final int PAD = 5;
	private static final int H = 15;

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

	private static List<String> info(MinecraftClient client) {
		Config cfg = PvpTricksMod.config;
		List<String> info = new ArrayList<>();
		if (cfg.watermarkVersion) info.add("v" + Theme.VERSION);
		if (cfg.watermarkFps) info.add(client.getCurrentFps() + " fps");
		if (cfg.watermarkPing && client.player != null && client.getNetworkHandler() != null && !client.isInSingleplayer()) {
			PlayerListEntry entry = client.getNetworkHandler().getPlayerListEntry(client.player.getUuid());
			if (entry != null) info.add(entry.getLatency() + " ms");
		}
		if (cfg.watermarkServer) {
			ServerInfo server = client.getCurrentServerEntry();
			info.add(client.isInSingleplayer() || server == null ? "singleplayer" : server.address);
		}
		return info;
	}

	@Override
	public int width(MinecraftClient client, boolean preview) {
		TextRenderer font = client.textRenderer;
		int w = PAD + Theme.LOGO_W + 4 + font.getWidth(Theme.NAME) + font.getWidth(" " + Theme.SUFFIX);
		for (String s : info(client)) w += font.getWidth(" | " + s);
		return w + PAD;
	}

	@Override
	public int height(MinecraftClient client, boolean preview) {
		return H;
	}

	@Override
	protected void draw(DrawContext c, MinecraftClient client, boolean preview) {
		TextRenderer font = client.textRenderer;
		List<String> info = info(client);
		int w = width(client, preview);
		panel(c, w, H);
		int cx = PAD;
		Theme.logo(c, cx, 4, 1, false);
		cx += Theme.LOGO_W + 4;
		cx += Theme.gradientText(c, font, Theme.NAME, cx, 4, 0);
		c.drawTextWithShadow(font, " " + Theme.SUFFIX, cx, 4, TEXT);
		cx += font.getWidth(" " + Theme.SUFFIX);
		for (String part : info) {
			c.drawTextWithShadow(font, " | ", cx, 4, DIM);
			cx += font.getWidth(" | ");
			c.drawTextWithShadow(font, part, cx, 4, TEXT);
			cx += font.getWidth(part);
		}
	}
}
