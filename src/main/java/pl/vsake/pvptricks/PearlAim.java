package pl.vsake.pvptricks;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Celowanie perłą w punkt: dla kątów rzutu liczy lot tick po ticku (jak ThrownEntity.tick: grawitacja
 * 0.03, opór 0.99, ruch) i bierze ten, po którym perła przeniesie gracza najbliżej celu. Gracz trafia
 * tam, gdzie perła była na początku ticka, w którym uderzyła (nie w miejsce uderzenia) - porównywany
 * jest właśnie ten punkt. Rzut idzie jak w perle na łóżko: tuż przed nim pakiet samego obrotu, po
 * którym serwer nie dolicza perle ruchu gracza, więc lot nie zależy od tego, czy biegniesz.
 */
public final class PearlAim {
	private static final float RAD = (float) (Math.PI / 180.0);
	private static final int MAX_TICKS = 300;

	/** Kąt rzutu, punkt teleportu, czas lotu i odległość teleportu od celu. */
	public record Shot(float yaw, float pitch, Vec3 teleport, int ticks, double error) {
	}

	/** Punkt teleportu i liczba ticków lotu. */
	public record Flight(Vec3 teleport, int ticks) {
	}

	private PearlAim() {
	}

	/** Gdzie perła startująca z {@code pos} z prędkością {@code v} przeniesie rzucającego; null, gdy nigdzie nie spadnie. */
	public static Flight fly(ClientLevel world, Entity context, Vec3 pos, Vec3 v, double lowestY) {
		for (int i = 0; i < MAX_TICKS; i++) {
			v = v.add(0.0, -0.03, 0.0).scale(0.99);
			Vec3 next = pos.add(v);
			BlockHitResult hit = world.clip(new ClipContext(pos, next, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, context));
			if (hit.getType() != HitResult.Type.MISS) return new Flight(pos, i + 1);
			if (next.y < lowestY) return null;
			pos = next;
		}
		return null;
	}

	/** Start perły rzuconej teraz (serwer: pozycja gracza, oczy - 0.1). */
	public static Vec3 start(LocalPlayer player) {
		return new Vec3(player.getX(), player.getEyeY() - 0.1f, player.getZ());
	}

	public static Vec3 velocity(float yaw, float pitch) {
		return new Vec3(
				-Mth.sin(yaw * RAD) * Mth.cos(pitch * RAD),
				-Mth.sin(pitch * RAD),
				Mth.cos(yaw * RAD) * Mth.cos(pitch * RAD)).normalize().scale(1.5);
	}

	/** Odległość dwóch punktów teleportu: w pionie liczy się połowa (gracz i tak spadnie na ziemię). */
	public static double error(Vec3 a, Vec3 b) {
		double dx = a.x - b.x, dy = (a.y - b.y) * 0.5, dz = a.z - b.z;
		return Math.sqrt(dx * dx + dy * dy + dz * dz);
	}

	/**
	 * Najlepszy rzut na {@code goal}: przy równej celności wygrywa krótszy lot ({@code tickCost} kratki
	 * kary za tick). Najpierw co stopień w pionie w stronę celu, potem dokładniej wokół najlepszego.
	 */
	public static Shot solve(ClientLevel world, LocalPlayer player, Vec3 goal, double tickCost) {
		Vec3 start = start(player);
		double lowest = Math.min(goal.y, start.y) - 24.0;
		float yaw = (float) (Mth.atan2(goal.z - start.z, goal.x - start.x) * Mth.RAD_TO_DEG) - 90f;
		Shot best = null;
		for (int pitch = -89; pitch <= 89; pitch++) best = better(best, shot(world, player, start, goal, yaw, pitch, lowest), tickCost);
		if (best == null) return null;
		Shot coarse = best;
		for (float p = coarse.pitch() - 1f; p <= coarse.pitch() + 1f; p += 0.05f) {
			best = better(best, shot(world, player, start, goal, yaw, Math.clamp(p, -90f, 90f), lowest), tickCost);
		}
		Shot pitched = best;
		for (float y = pitched.yaw() - 2f; y <= pitched.yaw() + 2f; y += 0.1f) {
			best = better(best, shot(world, player, start, goal, y, pitched.pitch(), lowest), tickCost);
		}
		Shot turned = best;
		for (float p = turned.pitch() - 0.06f; p <= turned.pitch() + 0.06f; p += 0.005f) {
			best = better(best, shot(world, player, start, goal, turned.yaw(), Math.clamp(p, -90f, 90f), lowest), tickCost);
		}
		return best;
	}

	private static Shot shot(ClientLevel world, LocalPlayer player, Vec3 start, Vec3 goal, float yaw, float pitch, double lowest) {
		Flight flight = fly(world, player, start, velocity(yaw, pitch), lowest);
		if (flight == null) return null;
		return new Shot(yaw, pitch, flight.teleport(), flight.ticks(), error(flight.teleport(), goal));
	}

	private static Shot better(Shot a, Shot b, double tickCost) {
		if (b == null) return a;
		if (a == null) return b;
		return b.error() + b.ticks() * tickCost < a.error() + a.ticks() * tickCost ? b : a;
	}

	/** Wierzch podłoża pod punktem (do kilku kratek w dół); bez podłoża punkt zostaje, jaki był. */
	public static Vec3 ground(ClientLevel world, Vec3 at) {
		BlockPos.MutableBlockPos pos = BlockPos.containing(at.x, at.y + 1.0, at.z).mutable();
		for (int i = 0; i < 12; i++) {
			VoxelShape shape = world.getBlockState(pos).getCollisionShape(world, pos);
			if (!shape.isEmpty()) {
				double top = pos.getY() + shape.max(Direction.Axis.Y);
				if (top <= at.y + 1.0) return new Vec3(at.x, top, at.z);
			}
			pos.move(Direction.DOWN);
		}
		return at;
	}

	/** Rzuca perłę z hotbara pod kątem z {@code shot}; false, gdy rzut nie wyszedł. */
	public static boolean throwShot(Minecraft client, int slot, Shot shot, boolean show) {
		LocalPlayer player = client.player;
		if (player == null || player.connection == null) return false;
		float realYaw = player.getYRot(), realPitch = player.getXRot();
		player.connection.send(new ServerboundMovePlayerPacket.Rot(shot.yaw(), shot.pitch(), player.onGround(), player.horizontalCollision));
		boolean thrown = Tricks.use(client, slot, shot.yaw(), shot.pitch(), show);
		player.connection.send(new ServerboundMovePlayerPacket.Rot(realYaw, realPitch, player.onGround(), player.horizontalCollision));
		if (thrown && show) Visuals.flick(Mth.wrapDegrees(shot.yaw() - realYaw), shot.pitch() - realPitch, 3);
		return thrown;
	}
}
