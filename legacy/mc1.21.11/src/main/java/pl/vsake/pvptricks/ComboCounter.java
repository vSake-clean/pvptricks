package pl.vsake.pvptricks;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.Util;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

/**
 * Licznik combo: ile hitów z rzędu trafiłeś (cel dostał obrażenia po twoim ataku), zanim sam oberwałeś.
 * Po 3 s bez trafienia licznik gaśnie.
 */
public final class ComboCounter extends HudElement {
	private static final long TIMEOUT_MS = 3000;

	public static final ComboCounter INSTANCE = new ComboCounter();

	/** Id celu -> ile ticków jeszcze czekamy na potwierdzenie trafienia. */
	private static final Map<Integer, Integer> PENDING = new HashMap<>();
	private static int combo;
	private static int best;
	private static long lastHit;
	private static int lastHurtTime;

	private ComboCounter() {
		super("combo", "pvptricks.name.combo", 0.70f, 0.45f);
	}

	@Override
	public boolean enabled() {
		return PvpTricksMod.config.combo;
	}

	@Override
	public void setEnabled(boolean on) {
		PvpTricksMod.config.combo = on;
	}

	public static void onAttack(Entity target) {
		if (PvpTricksMod.config.combo && target instanceof LivingEntity) PENDING.put(target.getId(), 4);
	}

	public static void tick(MinecraftClient client) {
		ClientWorld world = client.world;
		if (world == null || client.player == null) {
			reset();
			return;
		}
		int hurt = client.player.hurtTime;
		if (hurt > lastHurtTime && combo > 0) combo = 0;
		lastHurtTime = hurt;
		if (combo > 0 && Util.getMeasuringTimeMs() - lastHit > TIMEOUT_MS) combo = 0;
		Iterator<Map.Entry<Integer, Integer>> it = PENDING.entrySet().iterator();
		while (it.hasNext()) {
			Map.Entry<Integer, Integer> e = it.next();
			Entity entity = world.getEntityById(e.getKey());
			if (entity instanceof LivingEntity living && living.hurtTime >= living.maxHurtTime - 2 && living.hurtTime > 0) {
				combo++;
				best = Math.max(best, combo);
				lastHit = Util.getMeasuringTimeMs();
				it.remove();
			} else if (e.getValue() <= 1) {
				it.remove();
			} else {
				e.setValue(e.getValue() - 1);
			}
		}
	}

	public static void reset() {
		PENDING.clear();
		combo = 0;
		lastHurtTime = 0;
	}

	@Override
	public boolean hasContent(MinecraftClient client) {
		return combo > 0;
	}

	private static String number(boolean preview) {
		return String.valueOf(combo > 0 || !preview ? combo : 3);
	}

	@Override
	public int width(MinecraftClient client, boolean preview) {
		TextRenderer font = client.textRenderer;
		return font.getWidth(number(preview)) * 2 + 4 + font.getWidth("combo");
	}

	@Override
	public int height(MinecraftClient client, boolean preview) {
		return 18;
	}

	@Override
	protected void draw(DrawContext c, MinecraftClient client, boolean preview) {
		TextRenderer font = client.textRenderer;
		String n = number(preview);
		// Pop: liczba na chwilę rośnie po każdym trafieniu.
		long since = Util.getMeasuringTimeMs() - lastHit;
		float pop = since < 150 ? 1f + 0.25f * (1f - since / 150f) : 1f;
		c.getMatrices().pushMatrix();
		c.getMatrices().translate(font.getWidth(n), 9);
		c.getMatrices().scale(2f * pop, 2f * pop);
		Theme.gradientText(c, font, n, -font.getWidth(n) / 2, -4, 0);
		c.getMatrices().popMatrix();
		c.drawTextWithShadow(font, "combo", font.getWidth(n) * 2 + 4, 9, TEXT);
	}
}
