package pl.vsake.pvptricks;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.util.Util;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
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

	public static void tick(Minecraft client) {
		ClientLevel world = client.level;
		if (world == null || client.player == null) {
			reset();
			return;
		}
		int hurt = client.player.hurtTime;
		if (hurt > lastHurtTime && combo > 0) combo = 0;
		lastHurtTime = hurt;
		if (combo > 0 && Util.getMillis() - lastHit > TIMEOUT_MS) combo = 0;
		Iterator<Map.Entry<Integer, Integer>> it = PENDING.entrySet().iterator();
		while (it.hasNext()) {
			Map.Entry<Integer, Integer> e = it.next();
			Entity entity = world.getEntity(e.getKey());
			if (entity instanceof LivingEntity living && living.hurtTime >= living.hurtDuration - 2 && living.hurtTime > 0) {
				combo++;
				best = Math.max(best, combo);
				lastHit = Util.getMillis();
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
	public boolean hasContent(Minecraft client) {
		return combo > 0;
	}

	private static String number(boolean preview) {
		return String.valueOf(combo > 0 || !preview ? combo : 3);
	}

	@Override
	public int width(Minecraft client, boolean preview) {
		Font font = client.font;
		return font.width(number(preview)) * 2 + 4 + font.width("combo");
	}

	@Override
	public int height(Minecraft client, boolean preview) {
		return 18;
	}

	@Override
	protected void draw(GuiGraphicsExtractor c, Minecraft client, boolean preview) {
		Font font = client.font;
		String n = number(preview);
		// Pop: liczba na chwilę rośnie po każdym trafieniu.
		long since = Util.getMillis() - lastHit;
		float pop = since < 150 ? 1f + 0.25f * (1f - since / 150f) : 1f;
		c.pose().pushMatrix();
		c.pose().translate(font.width(n), 9);
		c.pose().scale(2f * pop, 2f * pop);
		Theme.gradientText(c, font, n, -font.width(n) / 2, -4, 0);
		c.pose().popMatrix();
		c.text(font, "combo", font.width(n) * 2 + 4, 9, TEXT);
	}
}
