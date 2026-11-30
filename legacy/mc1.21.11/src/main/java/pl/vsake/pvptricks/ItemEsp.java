package pl.vsake.pvptricks;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.DrawStyle;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.Entity;
import net.minecraft.entity.ItemEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Formatting;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.debug.gizmo.GizmoDrawing;
import net.minecraft.world.debug.gizmo.TextGizmo;

/** Item ESP: leżące przedmioty przez ściany, ramka w kolorze rzadkości i podpis "nazwa x ilość". */
public final class ItemEsp {
	private static final float LABEL_SCALE = 0.35f;

	private ItemEsp() {
	}

	public static void frame(Entity focused, float tickProgress) {
		Config cfg = PvpTricksMod.config;
		ClientWorld world = MinecraftClient.getInstance().world;
		if (!cfg.itemEsp || world == null || focused == null || !cfg.itemEspBox && !cfg.itemEspLabels) return;
		try {
			Vec3d eye = focused.getCameraPosVec(tickProgress);
			double range2 = (double) cfg.itemEspRange * cfg.itemEspRange;
			int drawn = 0;
			for (Entity e : world.getEntities()) {
				if (!(e instanceof ItemEntity item) || !item.isAlive() || item.squaredDistanceTo(eye) > range2) continue;
				if (++drawn > 300) break;
				ItemStack stack = item.getStack();
				Formatting f = stack.getRarity().getFormatting();
				Integer value = f.getColorValue();
				int rgb = value == null ? 0xFFFFFF : value;
				Vec3d pos = item.getLerpedPos(tickProgress);
				Box box = item.getBoundingBox().offset(pos.subtract(item.getEntityPos())).expand(0.05);
				if (cfg.itemEspBox) GizmoDrawing.box(box, DrawStyle.stroked(0xFF000000 | rgb, 1.5f)).ignoreOcclusion();
				if (cfg.itemEspLabels) {
					double distance = eye.distanceTo(pos);
					float scale = LABEL_SCALE * (float) Math.max(1.0, distance / 10.0);
					String label = stack.getName().getString() + (stack.getCount() > 1 ? " x" + stack.getCount() : "");
					GizmoDrawing.text(label, new Vec3d(pos.x, box.maxY + 0.25 * scale / LABEL_SCALE, pos.z),
							TextGizmo.Style.left(0xFF000000 | rgb).scaled(scale)).ignoreOcclusion();
				}
			}
		} catch (IllegalStateException e) {
			// Poza klatką renderowania gra nie przyjmuje linii.
		}
	}
}
