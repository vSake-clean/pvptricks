package pl.vsake.pvptricks;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.TextColor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.gizmos.TextGizmo;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Item ESP: leżące przedmioty przez ściany, ramka w kolorze rzadkości i podpis "nazwa x ilość".
 *
 * Wersja minimalistyczna: lista przedmiotów i podpisy powstają raz na tick zamiast co klatkę, a przedmioty
 * poza ekranem nie są rysowane.
 */
public final class ItemEsp {
	private static final float LABEL_SCALE = 0.35f;

	private static final int MAX = 300;

	private record Target(ItemEntity item, String label, int argb, GizmoStyle stroke) {
	}

	private static final List<Target> TARGETS = new ArrayList<>();
	private static ClientLevel scannedLevel;
	private static int scannedTick;

	private ItemEsp() {
	}

	public static void frame(Entity focused, float tickProgress) {
		Config cfg = PvpTricksMod.config;
		Minecraft client = Minecraft.getInstance();
		ClientLevel world = client.level;
		if (!cfg.itemEsp || world == null || client.player == null || focused == null || !cfg.itemEspBox && !cfg.itemEspLabels) {
			if (scannedLevel != null) {
				TARGETS.clear();
				scannedLevel = null;
			}
			return;
		}
		try {
			Vec3 eye = focused.getEyePosition(tickProgress);
			if (scannedLevel != world || scannedTick != client.player.tickCount) {
				scannedLevel = world;
				scannedTick = client.player.tickCount;
				scan(world, eye, (double) cfg.itemEspRange * cfg.itemEspRange);
			}
			for (Target t : TARGETS) {
				ItemEntity item = t.item();
				if (!item.isAlive()) continue;
				Vec3 pos = item.getPosition(tickProgress);
				AABB box = item.getBoundingBox().move(pos.subtract(item.position())).inflate(0.05);
				float grow = (float) Math.max(1.0, eye.distanceTo(pos) / 10.0);
				// Podpis jest szerszy od ramki, więc przy krawędzi ekranu liczy się z zapasem.
				if (!ViewCull.visible(cfg.itemEspLabels ? box.inflate(2.0 * grow) : box)) continue;
				if (cfg.itemEspBox) Gizmos.cuboid(box, t.stroke()).setAlwaysOnTop();
				if (cfg.itemEspLabels) {
					Gizmos.billboardText(t.label(), new Vec3(pos.x, box.maxY + 0.25 * grow, pos.z),
							TextGizmo.Style.forColorAndCentered(t.argb()).withScale(LABEL_SCALE * grow)).setAlwaysOnTop();
				}
			}
		} catch (IllegalStateException e) {
			// Poza klatką renderowania gra nie przyjmuje linii.
		}
	}

	private static void scan(ClientLevel world, Vec3 eye, double range2) {
		TARGETS.clear();
		for (Entity e : world.entitiesForRendering()) {
			if (!(e instanceof ItemEntity item) || !item.isAlive() || item.distanceToSqr(eye) > range2) continue;
			ItemStack stack = item.getItem();
			ChatFormatting f = stack.getRarity().color();
			TextColor value = TextColor.fromLegacyFormat(f);
			int argb = 0xFF000000 | (value == null ? 0xFFFFFF : value.getValue());
			String label = stack.getHoverName().getString() + (stack.getCount() > 1 ? " x" + stack.getCount() : "");
			TARGETS.add(new Target(item, label, argb, GizmoStyle.stroke(argb, 1.5f)));
			if (TARGETS.size() >= MAX) return;
		}
	}
}
