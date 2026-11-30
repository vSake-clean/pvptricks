package pl.vsake.pvptricks;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Locale;
import java.util.Map;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundAddEntityPacket;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

/**
 * Pościg perłą: gdy przeciwnik rzuci perłę, mod z pakietu jej pojawienia się zna dokładny start
 * i prędkość (już z rozrzutem serwera), liczy, dokąd go przeniesie, i od razu rzuca twoją perłę tak,
 * żeby wylądować jak najbliżej tego miejsca.
 */
public final class PearlFollow {
	/** Perła, która czeka na prędkość (serwer 1.8 wysyła ją osobnym pakietem) albo na opóźnienie. */
	private static final class Pending {
		final Vec3 spawn;
		final String owner;
		Vec3 velocity;
		int age;

		Pending(Vec3 spawn, String owner, Vec3 velocity) {
			this.spawn = spawn;
			this.owner = owner;
			this.velocity = velocity;
		}
	}

	private static final Map<Integer, Pending> PENDING = new HashMap<>();
	/** Bliżej niż tyle od ciebie: przeciwnik rzuca na ciebie, nie ma za czym lecieć. */
	private static final double MIN_DISTANCE = 4.0;

	private PearlFollow() {
	}

	public static void onSpawn(ClientboundAddEntityPacket packet) {
		if (packet.getType() != EntityTypes.ENDER_PEARL || !PvpTricksMod.config.pearlFollow) return;
		Minecraft client = Minecraft.getInstance();
		LocalPlayer me = client.player;
		if (me == null || client.level == null) return;
		int ownerId = packet.getData();
		if (ownerId == 0 || ownerId == me.getId()) return;
		Entity owner = client.level.getEntity(ownerId);
		if (!(owner instanceof Player enemy) || Friends.is(enemy) || me.isAlliedTo(enemy) || enemy.isSpectator()) return;
		Vec3 v = packet.getMovement();
		PENDING.put(packet.getId(), new Pending(new Vec3(packet.getX(), packet.getY(), packet.getZ()),
				enemy.getScoreboardName(), v.lengthSqr() > 1.0e-4 ? v : null));
	}

	public static void onVelocity(int entityId, Vec3 velocity) {
		Pending p = PENDING.get(entityId);
		if (p != null && p.velocity == null && velocity.lengthSqr() > 1.0e-4) p.velocity = velocity;
	}

	public static void tick(Minecraft client) {
		if (PENDING.isEmpty()) return;
		Config cfg = PvpTricksMod.config;
		LocalPlayer me = client.player;
		ClientLevel world = client.level;
		if (!cfg.pearlFollow || me == null || world == null) {
			PENDING.clear();
			return;
		}
		Iterator<Pending> it = PENDING.values().iterator();
		while (it.hasNext()) {
			Pending p = it.next();
			p.age++;
			if (p.velocity == null) {
				if (p.age > 3) it.remove();
				continue;
			}
			if (p.age <= cfg.pearlFollowDelay) continue;
			it.remove();
			follow(client, me, world, p, cfg);
		}
	}

	private static void follow(Minecraft client, LocalPlayer me, ClientLevel world, Pending p, Config cfg) {
		PearlAim.Flight his = PearlAim.fly(world, me, p.spawn, p.velocity, world.getMinY() - 8.0);
		if (his == null) return;
		Vec3 goal = his.teleport();
		double distance = Math.sqrt(me.distanceToSqr(goal));
		if (distance < MIN_DISTANCE || distance > cfg.pearlFollowRange) return;
		if (client.gui.screen() != null || me.isUsingItem() || me.isSpectator()) return;
		int slot = Tricks.findHotbar(me.getInventory(), s -> s.is(Items.ENDER_PEARL));
		if (slot < 0 || me.getCooldowns().isOnCooldown(me.getInventory().getItem(slot))) return;

		PearlAim.Shot shot = PearlAim.solve(world, me, goal, 0.01);
		if (shot == null || shot.error() > cfg.pearlFollowError) {
			me.sendOverlayMessage(Component.translatable("pvptricks.msg.pearlfollow.far", p.owner).withStyle(ChatFormatting.YELLOW));
			return;
		}
		if (!PearlAim.throwShot(client, slot, shot, cfg.pearlFollowShow)) return;
		me.sendOverlayMessage(Component.translatable("pvptricks.msg.pearlfollow.thrown", p.owner,
				String.format(Locale.ROOT, "%.1f", shot.error())).withStyle(ChatFormatting.GREEN));
	}

	public static void reset() {
		PENDING.clear();
	}
}
