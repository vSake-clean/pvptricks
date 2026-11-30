package pl.vsake.pvptricks;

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

/** Item ESP: leżące przedmioty przez ściany, ramka w kolorze rzadkości i podpis "nazwa x ilość". */
public final class ItemEsp {
	private static final float LABEL_SCALE = 0.35f;

	private ItemEsp() {
	}

	public static void frame(Entity focused, float tickProgress) {
		Config cfg = PvpTricksMod.config;
		ClientLevel world = Minecraft.getInstance().level;
		if (!cfg.itemEsp || world == null || focused == null || !cfg.itemEspBox && !cfg.itemEspLabels) return;
		try {
			Vec3 eye = focused.getEyePosition(tickProgress);
			double range2 = (double) cfg.itemEspRange * cfg.itemEspRange;
			int drawn = 0;
			for (Entity e : world.entitiesForRendering()) {
				if (!(e instanceof ItemEntity item) || !item.isAlive() || item.distanceToSqr(eye) > range2) continue;
				if (++drawn > 300) break;
				ItemStack stack = item.getItem();
				ChatFormatting f = stack.getRarity().color();
				TextColor value = TextColor.fromLegacyFormat(f);
				int rgb = value == null ? 0xFFFFFF : value.getValue();
				Vec3 pos = item.getPosition(tickProgress);
				AABB box = item.getBoundingBox().move(pos.subtract(item.position())).inflate(0.05);
				if (cfg.itemEspBox) Gizmos.cuboid(box, GizmoStyle.stroke(0xFF000000 | rgb, 1.5f)).setAlwaysOnTop();
				if (cfg.itemEspLabels) {
					double distance = eye.distanceTo(pos);
					float scale = LABEL_SCALE * (float) Math.max(1.0, distance / 10.0);
					String label = stack.getHoverName().getString() + (stack.getCount() > 1 ? " x" + stack.getCount() : "");
					Gizmos.billboardText(label, new Vec3(pos.x, box.maxY + 0.25 * scale / LABEL_SCALE, pos.z),
							TextGizmo.Style.forColorAndCentered(0xFF000000 | rgb).withScale(scale)).setAlwaysOnTop();
				}
			}
		} catch (IllegalStateException e) {
			// Poza klatką renderowania gra nie przyjmuje linii.
		}
	}
}
