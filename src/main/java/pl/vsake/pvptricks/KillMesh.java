package pl.vsake.pvptricks;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Random;

/**
 * Siatka kill effectu: same kwadraty z losowymi liczbami w wierzchołkach. Ruch, obrót i kształt płatków liczy
 * z nich shader (kill_bloom), więc siatka powstaje raz na całą grę. Układ jak POSITION_TEX_COLOR.
 */
public final class KillMesh {
	/** Najpierw kwiat na ziemi, słup światła, błysk i iskry, potem płatki, których rysuje się tyle, ile trzeba. */
	public static final int SPARKS = 36;
	public static final int FIXED = 3 + SPARKS;
	public static final int MAX_PETALS = 300;
	public static final int QUADS = FIXED + MAX_PETALS;
	public static final int VERTEX_SIZE = 24;

	private static final int PETAL = 0, SPARK = 51, FLASH = 102, FLOWER = 153, BEAM = 204;
	private static final int[] CORNERS = {-1, -1, 1, -1, 1, 1, -1, 1};

	private KillMesh() {
	}

	public static ByteBuffer build() {
		ByteBuffer b = ByteBuffer.allocateDirect(QUADS * 4 * VERTEX_SIZE).order(ByteOrder.nativeOrder());
		Random random = new Random(7);
		for (int q = 0; q < QUADS; q++) {
			int kind = q == 0 ? FLOWER : q == 1 ? BEAM : q == 2 ? FLASH : q < FIXED ? SPARK : PETAL;
			float x = random.nextFloat(), y = random.nextFloat(), z = random.nextFloat();
			int rgb = random.nextInt(1 << 24);
			for (int c = 0; c < 8; c += 2) {
				b.putFloat(x).putFloat(y).putFloat(z).putFloat(CORNERS[c]).putFloat(CORNERS[c + 1]);
				b.put((byte) (rgb >> 16)).put((byte) (rgb >> 8)).put((byte) rgb).put((byte) kind);
			}
		}
		return b.flip();
	}
}
