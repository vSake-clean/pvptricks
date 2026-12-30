package pl.vsake.pvptricks;

import net.minecraft.client.Camera;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3fc;

/**
 * Pomijanie ramek i podpisów poza ekranem. Stożek widzenia pochodzi z Camera.update z tej samej klatki,
 * więc uwzględnia zoom, freecam i widok z trzeciej osoby.
 */
public final class ViewCull {
	private static Frustum frustum;
	/** Pozycja kamery i kierunek patrzenia, do taniego odrzucenia wszystkiego za plecami. */
	private static double x, y, z;
	private static double fx, fy, fz;

	private ViewCull() {
	}

	/** Z końca Camera.update, gdy gra policzyła już stożek dla tej klatki. */
	public static void update(Camera camera) {
		frustum = camera.getCullFrustum();
		Vec3 pos = camera.position();
		x = pos.x;
		y = pos.y;
		z = pos.z;
		Vector3fc forward = camera.forwardVector();
		fx = forward.x();
		fy = forward.y();
		fz = forward.z();
	}

	public static boolean visible(AABB box) {
		Frustum f = frustum;
		if (f == null) return true;
		// Róg ramki najdalej w stronę patrzenia: gdy i on jest za kamerą, cała ramka jest za plecami.
		double front = ((fx > 0 ? box.maxX : box.minX) - x) * fx
				+ ((fy > 0 ? box.maxY : box.minY) - y) * fy
				+ ((fz > 0 ? box.maxZ : box.minZ) - z) * fz;
		return front > 0 && f.isVisible(box);
	}
}
