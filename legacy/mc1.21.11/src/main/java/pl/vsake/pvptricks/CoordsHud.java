package pl.vsake.pvptricks;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.text.Text;
import net.minecraft.util.math.Direction;
import net.minecraft.world.World;

import java.util.ArrayList;
import java.util.List;

/** Współrzędne, kierunek i przeliczenie Overworld/Nether. */
public final class CoordsHud extends HudElement {
	private static final int PAD = 4;

	public static final CoordsHud INSTANCE = new CoordsHud();

	private CoordsHud() {
		super("coords", "pvptricks.name.coords", 0f, 0.08f);
	}

	@Override
	public boolean enabled() {
		return PvpTricksMod.config.coordsHud;
	}

	@Override
	public void setEnabled(boolean on) {
		PvpTricksMod.config.coordsHud = on;
	}

	private record Line(String label, String value) {
	}

	private static List<Line> lines(MinecraftClient client) {
		List<Line> lines = new ArrayList<>();
		if (client.player == null || client.world == null) {
			lines.add(new Line("XYZ", "0 64 0"));
			return lines;
		}
		var p = client.player;
		lines.add(new Line("XYZ", fmt(p.getX(), p.getY(), p.getZ())));
		Direction d = p.getHorizontalFacing();
		String axis = switch (d) {
			case NORTH -> "-Z";
			case SOUTH -> "+Z";
			case WEST -> "-X";
			default -> "+X";
		};
		lines.add(new Line(Text.translatable("pvptricks.coords.facing").getString(),
				Text.translatable("pvptricks.coords.dir." + d.asString()).getString() + " (" + axis + ")"));
		if (PvpTricksMod.config.coordsHudNether) {
			if (client.world.getRegistryKey() == World.OVERWORLD) {
				lines.add(new Line("Nether", fmt(p.getX() / 8, p.getY(), p.getZ() / 8)));
			} else if (client.world.getRegistryKey() == World.NETHER) {
				lines.add(new Line("Overworld", fmt(p.getX() * 8, p.getY(), p.getZ() * 8)));
			}
		}
		return lines;
	}

	private static String fmt(double x, double y, double z) {
		return (int) Math.floor(x) + " " + (int) Math.floor(y) + " " + (int) Math.floor(z);
	}

	@Override
	public int width(MinecraftClient client, boolean preview) {
		TextRenderer font = client.textRenderer;
		int w = 0;
		for (Line l : lines(client)) w = Math.max(w, font.getWidth(l.label() + " ") + font.getWidth(l.value()));
		return w + 2 * PAD;
	}

	@Override
	public int height(MinecraftClient client, boolean preview) {
		return lines(client).size() * 10 + 2 * PAD - 1;
	}

	@Override
	protected void draw(DrawContext c, MinecraftClient client, boolean preview) {
		TextRenderer font = client.textRenderer;
		panel(c, width(client, preview), height(client, preview));
		int y = PAD;
		for (Line l : lines(client)) {
			int x = PAD + Theme.gradientText(c, font, l.label() + " ", PAD, y, 0);
			c.drawTextWithShadow(font, l.value(), x, y, TEXT);
			y += 10;
		}
	}
}
