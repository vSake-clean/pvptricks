package pl.vsake.pvptricks;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/** Pajęczyna pod nogi celu: tam, gdzie będzie za chwilę (ruch celu + ping). Pod klawisz albo sama po hicie. */
public final class WebTrap {
	private static final int AUTO_COOLDOWN = 20;
	private static final double RANGE = 7;

	private static int pendingId = -1;
	private static int pendingTicks;
	private static int cooldown;

	private WebTrap() {
	}

	/** Czy hitbox dotyka pajęczyny. */
	static boolean inWeb(ClientLevel world, AABB box) {
		for (BlockPos pos : BlockPos.betweenClosed(BlockPos.containing(box.minX, box.minY, box.minZ), BlockPos.containing(box.maxX, box.maxY, box.maxZ))) {
			if (world.getBlockState(pos).is(Blocks.COBWEB)) return true;
		}
		return false;
	}

	/** Z attack: tryb "po hicie" zapamiętuje cel na kilka ticków. */
	public static void onAttack(Entity target) {
		if (!PvpTricksMod.config.webAuto || !(target instanceof Player)) return;
		pendingId = target.getId();
		pendingTicks = 5;
	}

	public static void key(Minecraft client) {
		LocalPlayer p = client.player;
		if (p == null || client.level == null || client.gui.screen() != null) return;
		if (slot(p) < 0) {
			message(p, "pvptricks.msg.web.missing");
			return;
		}
		Player target = Util.aimedEnemy(client, RANGE);
		if (target == null) message(p, "pvptricks.msg.strike.notarget");
		else if (!place(client, client.level, p, target)) message(p, "pvptricks.msg.web.nospot");
	}

	public static void tick(Minecraft client) {
		if (cooldown > 0) cooldown--;
		if (pendingId < 0) return;
		LocalPlayer p = client.player;
		if (--pendingTicks < 0 || p == null || client.level == null || !PvpTricksMod.config.webAuto) {
			pendingId = -1;
			return;
		}
		if (cooldown > 0 || client.gui.screen() != null || slot(p) < 0) return;
		if (!(client.level.getEntity(pendingId) instanceof Player target) || !Util.isEnemy(p, target)) return;
		if (inWeb(client.level, target.getBoundingBox())) return;
		if (place(client, client.level, p, target)) {
			pendingId = -1;
			cooldown = AUTO_COOLDOWN;
		}
	}

	private static int slot(LocalPlayer p) {
		return Tricks.findHotbar(p.getInventory(), s -> s.is(Items.COBWEB));
	}

	private static boolean place(Minecraft client, ClientLevel world, LocalPlayer p, Player target) {
		int lead = PvpTricksMod.config.webLead + Util.rttTicks(client);
		Vec3 now = target.position(), v = Util.motion(target);
		Vec3 soon = now.add(v.x * lead, target.onGround() ? 0 : Math.max(-3, v.y * lead), v.z * lead);
		BlockPos ahead = BlockPos.containing(soon.x, soon.y + 0.1, soon.z);
		BlockPos feet = BlockPos.containing(now.x, now.y + 0.1, now.z);
		for (BlockPos pos : new BlockPos[] {ahead, feet, ahead.above(), feet.above()}) {
			// Nie w siebie: pajęczyna trzyma też ciebie i zeruje upadek pod mace.
			if (!world.getBlockState(pos).canBeReplaced() || new AABB(pos).intersects(p.getBoundingBox())) continue;
			BlockHitResult hit = Placing.support(world, p, pos);
			if (hit != null && Placing.click(client, slot(p), hit, PvpTricksMod.config.webShow, true)) return true;
		}
		return false;
	}

	private static void message(LocalPlayer p, String key) {
		p.sendOverlayMessage(Component.translatable(key).withStyle(ChatFormatting.YELLOW));
	}

	public static void reset() {
		pendingId = -1;
		cooldown = 0;
	}
}
