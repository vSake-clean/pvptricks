package pl.vsake.pvptricks;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.PlayerFaceExtractor;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.EntityHitResult;

/**
 * Panel przeciwnika: twarz, nick, HP, zbroja, przedmiot w ręce, odległość, różnica HP i ile totemów już zużył.
 * Pokazuje gracza, którego ostatnio trafiłeś (albo który trafił ciebie), a poza walką tego pod celownikiem.
 */
public final class TargetHud extends HudElement {
	private static final int W = 134;
	private static final int H = 48;
	/** Po tylu tickach bez trafienia panel znika. */
	private static final int KEEP = 120;
	private static final double RANGE = 32;

	public static final TargetHud INSTANCE = new TargetHud();

	/** Nick -> zużyte totemy, do śmierci gracza albo zmiany świata. */
	private static final Map<String, Integer> TOTEMS = new HashMap<>();
	private static Player target;
	private static int age;
	private static Object level;
	private static float shownHp;
	private static long lastFrame;

	private TargetHud() {
		super("target", "pvptricks.name.targethud", 0.36f, 0.72f);
	}

	@Override
	public boolean enabled() {
		return PvpTricksMod.config.targetHud;
	}

	@Override
	public void setEnabled(boolean on) {
		PvpTricksMod.config.targetHud = on;
	}

	/** Trafienie w jedną albo drugą stronę. */
	public static void onFight(Entity other) {
		if (!PvpTricksMod.config.targetHud || !(other instanceof Player player) || player == Minecraft.getInstance().player) return;
		if (target != player) shownHp = hp(player);
		target = player;
		age = 0;
	}

	/** Obrażenia od strzały, perły albo kryształu nie przechodzą przez zwykły cios. */
	public static void onDamaged(LivingEntity entity, DamageSource source) {
		LocalPlayer me = Minecraft.getInstance().player;
		if (me == null || source.getEntity() == null) return;
		if (source.getEntity() == me) onFight(entity);
		else if (entity == me) onFight(source.getEntity());
	}

	/** Animacja totemu przychodzi do wszystkich, którzy widzą gracza. */
	public static void onTotem(Entity entity) {
		if (entity instanceof Player player && player != Minecraft.getInstance().player) TOTEMS.merge(player.getScoreboardName(), 1, Integer::sum);
	}

	public static void onDeath(Entity entity) {
		if (entity instanceof Player player) TOTEMS.remove(player.getScoreboardName());
	}

	static int totems(String name) {
		return TOTEMS.getOrDefault(name, 0);
	}

	static Player target() {
		return target;
	}

	public static void tick(Minecraft client) {
		LocalPlayer me = client.player;
		if (client.level != level) {
			level = client.level;
			reset();
			level = client.level;
		}
		if (!PvpTricksMod.config.targetHud || me == null) {
			target = null;
			return;
		}
		if (target == null || ++age > KEEP) {
			Player looked = client.hitResult instanceof EntityHitResult hit && hit.getEntity() instanceof Player p && p != me ? p : null;
			if (looked != target && looked != null) shownHp = hp(looked);
			target = looked;
			if (looked != null) age = KEEP;
		}
		if (target != null && (target.isRemoved() || target.isDeadOrDying() || target.distanceToSqr(me) > RANGE * RANGE)) target = null;
	}

	public static void reset() {
		TOTEMS.clear();
		target = null;
		age = 0;
	}

	private static float hp(Player p) {
		return p.getHealth() + p.getAbsorptionAmount();
	}

	@Override
	public boolean hasContent(Minecraft client) {
		return target != null && client.player != null;
	}

	@Override
	public int width(Minecraft client, boolean preview) {
		return W;
	}

	@Override
	public int height(Minecraft client, boolean preview) {
		return H;
	}

	private static String number(float v) {
		return String.format(Locale.ROOT, Math.abs(v - Math.round(v)) < 0.05f ? "%.0f" : "%.1f", v);
	}

	@Override
	protected void draw(GuiGraphicsExtractor c, Minecraft client, boolean preview) {
		LocalPlayer me = client.player;
		// Na ekranie edycji bez celu: ty sam jako przykład.
		Player p = target != null ? target : preview ? me : null;
		panel(c, W, H);
		if (p == null || me == null) return;
		Font font = client.font;
		if (p instanceof AbstractClientPlayer skinned) PlayerFaceExtractor.extractRenderState(c, skinned.getSkin(), 4, 4, 24);

		c.text(font, font.plainSubstrByWidth(p.getScoreboardName(), W - 36), 32, 4, Friends.is(p) ? 0xFF77DDFF : TEXT);

		float hp = hp(p), max = Math.max(1f, p.getMaxHealth());
		long now = System.nanoTime();
		float dt = Mth.clamp((now - lastFrame) / 1.0e9f, 0f, 0.1f);
		lastFrame = now;
		shownHp = p == target ? shownHp + (hp - shownHp) * (1f - (float) Math.exp(-10f * dt)) : hp;
		int barW = W - 36;
		c.fill(32, 15, 32 + barW, 20, 0x60000000);
		// Jaśniejszy ślad: ile właśnie stracił.
		c.fill(32, 15, 32 + Math.round(barW * Mth.clamp(shownHp / max, 0f, 1f)), 20, 0x90FFFFFF);
		int fill = Math.round(barW * Mth.clamp(hp / max, 0f, 1f));
		c.fill(32, 15, 32 + fill, 20, ArmorHud.color(Math.round(100 * hp / max)));
		if (p.getAbsorptionAmount() > 0) c.fill(32, 19, 32 + Math.round(barW * Mth.clamp(p.getAbsorptionAmount() / max, 0f, 1f)), 20, 0xFFFFD700);

		String health = number(hp) + " HP";
		c.text(font, health, 32, 22, TEXT);
		float diff = me.getHealth() + me.getAbsorptionAmount() - hp;
		String edge = (diff > 0 ? "+" : "") + number(diff);
		if (p != me) c.text(font, edge, 36 + font.width(health), 22, diff > 0 ? 0xFF55FF55 : diff < 0 ? 0xFFFF5555 : DIM);
		String away = String.format(Locale.ROOT, "%.1fm", me.distanceTo(p));
		c.text(font, away, W - 4 - font.width(away), 22, DIM);

		int x = 4;
		for (EquipmentSlot slot : ArmorHud.ARMOR) x = item(c, font, p.getItemBySlot(slot), x);
		x = item(c, font, p.getMainHandItem(), x + 3);
		item(c, font, p.getOffhandItem(), x);
		int used = totems(p.getScoreboardName());
		if (used > 0) {
			String text = "✝" + used;
			c.text(font, text, W - 4 - font.width(text), 36, 0xFFFFD700);
		}
	}

	private static int item(GuiGraphicsExtractor c, Font font, ItemStack stack, int x) {
		if (!stack.isEmpty()) {
			c.item(stack, x, 30);
			c.itemDecorations(font, stack, x, 30);
		}
		return x + 17;
	}
}
