package pl.vsake.pvptricks;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RespawnAnchorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Anchor pod jednym klawiszem: postaw, naładuj glowstone, zdetonuj. Staje tam, gdzie patrzysz, a gdy
 * patrzysz w gracza albo w powietrze - obok przeciwnika. Istniejący anchor pod celownikiem też działa.
 */
public final class AnchorBomb {
	private static BlockPos pos;
	private static int wait;
	private static int age;

	private AnchorBomb() {
	}

	public static void start(Minecraft client) {
		LocalPlayer p = client.player;
		ClientLevel world = client.level;
		if (p == null || world == null || pos != null || p.isUsingItem() || client.gui.screen() != null) return;
		if (Blast.anchorSafeHere(client, p.blockPosition())) {
			message(p, "pvptricks.msg.anchor.nether");
			return;
		}
		// W kucaniu gra stawia blok zamiast klikać w anchor, a glowstone w lewej ręce blokuje detonację.
		if (p.isSecondaryUseActive()) {
			message(p, "pvptricks.msg.anchor.sneak");
			return;
		}
		if (p.getOffhandItem().is(Items.GLOWSTONE)) {
			message(p, "pvptricks.msg.anchor.offhand");
			return;
		}
		Inventory inv = p.getInventory();
		BlockHitResult look = client.hitResult instanceof BlockHitResult hit && hit.getType() == HitResult.Type.BLOCK ? hit : null;
		BlockPos spot;
		if (look != null && world.getBlockState(look.getBlockPos()).is(Blocks.RESPAWN_ANCHOR)) {
			spot = look.getBlockPos();
			if (world.getBlockState(spot).getValue(RespawnAnchorBlock.CHARGE) == 0 && glowstone(inv) < 0) {
				message(p, "pvptricks.msg.anchor.missing");
				return;
			}
			if (lethal(p, spot)) return;
		} else {
			int anchor = Tricks.findHotbar(inv, s -> s.is(Items.RESPAWN_ANCHOR));
			if (anchor < 0 || glowstone(inv) < 0) {
				message(p, "pvptricks.msg.anchor.missing");
				return;
			}
			if (look != null) {
				spot = world.getBlockState(look.getBlockPos()).canBeReplaced() ? look.getBlockPos() : look.getBlockPos().relative(look.getDirection());
				if (!Placing.free(world, spot)) spot = null;
			} else {
				Player target = Util.aimedEnemy(client, 8);
				spot = target == null ? null : Placing.besideTarget(world, p, target, false, 1f);
			}
			BlockHitResult support = spot == null ? null : Placing.support(world, p, spot);
			if (support == null) {
				message(p, "pvptricks.msg.anchor.nospot");
				return;
			}
			if (lethal(p, spot)) return;
			Placing.click(client, anchor, support, PvpTricksMod.config.anchorShow, true);
			if (!world.getBlockState(spot).is(Blocks.RESPAWN_ANCHOR)) {
				message(p, "pvptricks.msg.anchor.nospot");
				return;
			}
		}
		pos = spot.immutable();
		age = 0;
		wait = PvpTricksMod.config.anchorDelay;
		if (wait == 0) run(client);
	}

	private static int glowstone(Inventory inv) {
		return Tricks.findHotbar(inv, s -> s.is(Items.GLOWSTONE));
	}

	private static boolean lethal(LocalPlayer p, BlockPos spot) {
		if (!Blast.kills(p, Vec3.atCenterOf(spot), Blast.ANCHOR, spot, null)) return false;
		message(p, "pvptricks.msg.blast.lethal");
		return true;
	}

	public static void tick(Minecraft client) {
		if (pos == null) return;
		if (client.gui.screen() != null || ++age > 60) {
			pos = null;
			return;
		}
		if (--wait <= 0) run(client);
	}

	/** Kolejny krok; przy opóźnieniu 0 ładowanie i detonacja idą w tym samym ticku. */
	private static void run(Minecraft client) {
		LocalPlayer p = client.player;
		ClientLevel world = client.level;
		int delay = PvpTricksMod.config.anchorDelay;
		for (int step = 0; step < 2 && pos != null; step++) {
			BlockState state = world.getBlockState(pos);
			BlockHitResult hit = Placing.visibleFace(world, p, pos);
			// Serwer cofnął blok, wyszedłeś z zasięgu, kucnąłeś albo zmieniła się sytuacja.
			if (!state.is(Blocks.RESPAWN_ANCHOR) || hit == null || p.isSecondaryUseActive() || lethal(p, pos)) {
				pos = null;
				return;
			}
			Inventory inv = p.getInventory();
			if (state.getValue(RespawnAnchorBlock.CHARGE) == 0) {
				int glow = glowstone(inv);
				if (glow < 0 || !Placing.click(client, glow, hit, PvpTricksMod.config.anchorShow, false)) {
					pos = null;
					return;
				}
				wait = delay;
				if (delay > 0) return;
				continue;
			}
			// Detonacja: klik czymkolwiek, co nie jest glowstone (glowstone by tylko dalej ładował).
			int other = inv.getItem(inv.getSelectedSlot()).is(Items.GLOWSTONE)
					? Tricks.findHotbar(inv, s -> !s.is(Items.GLOWSTONE)) : inv.getSelectedSlot();
			if (other >= 0) {
				KillFx.onBlast(client, Vec3.atCenterOf(pos));
				Placing.click(client, other, hit, false, false);
			}
			pos = null;
		}
	}

	private static void message(LocalPlayer p, String key) {
		p.sendOverlayMessage(Component.translatable(key).withStyle(ChatFormatting.YELLOW));
	}

	public static void reset() {
		pos = null;
	}
}
