package pl.vsake.pvptricks;

import pl.vsake.pvptricks.mixin.InteractionManagerAccessor;

import java.util.function.Predicate;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Po wystrzale z łuku z Flame stawia tor i wagonik z TNT w miejscu, gdzie spadnie strzała.
 * Płonąca strzała trafiająca wagonik z TNT detonuje go natychmiast.
 */
public final class CartBow {
	private static final float RAD = (float) (Math.PI / 180.0);

	private static boolean pending;
	private static int useTicks;

	private CartBow() {
	}

	/** Na początku stopUsingItem - łuk jest jeszcze "w użyciu", więc znamy naciąg. */
	public static void beforeRelease(Player player) {
		pending = false;
		if (!PvpTricksMod.config.cartBow) return;
		ItemStack active = player.getUseItem();
		if (!(active.getItem() instanceof BowItem) || !Util.hasEnchantment(active, Enchantments.FLAME)) return;
		useTicks = player.getTicksUsingItem();
		pending = true;
	}

	/** Na końcu stopUsingItem - pakiet wystrzału już poszedł, strzała powstanie przed naszym torem. */
	public static void afterRelease(Minecraft client) {
		if (!pending) return;
		pending = false;
		LocalPlayer player = client.player;
		ClientLevel world = client.level;
		MultiPlayerGameMode manager = client.gameMode;
		if (player == null || world == null || manager == null) return;

		float pull = BowItem.getPowerForTime(useTicks);
		if (pull < 0.1f) return; // za słaby naciąg, serwer nie wystrzeli

		Inventory inv = player.getInventory();
		int cartSlot = findHotbar(inv, stack -> stack.is(Items.TNT_MINECART));
		if (cartSlot < 0) return;

		BlockHitResult landing = simulateArrow(player, world, pull * 3.0f);
		if (landing == null) return;
		BlockPos ground = landing.getBlockPos();
		BlockPos railPos = ground.above();

		boolean railExists = world.getBlockState(railPos).is(BlockTags.RAILS);
		int railSlot = -1;
		if (!railExists) {
			railSlot = findHotbar(inv, stack -> stack.is(ItemTags.RAILS));
			if (railSlot < 0 || landing.getDirection() != Direction.UP || !world.getBlockState(railPos).canBeReplaced()) return;
		}
		if (!player.isWithinBlockInteractionRange(ground, 0.5)) {
			player.sendOverlayMessage(Component.translatable("pvptricks.msg.cart.far").withStyle(ChatFormatting.YELLOW));
			return;
		}

		int previous = inv.getSelectedSlot();
		if (PvpTricksMod.config.cartShow) Visuals.showSlot(cartSlot);
		if (!railExists) {
			inv.setSelectedSlot(railSlot);
			manager.useItemOn(player, InteractionHand.MAIN_HAND, new BlockHitResult(landing.getLocation(), Direction.UP, ground, false));
		}
		if (world.getBlockState(railPos).is(BlockTags.RAILS)) {
			inv.setSelectedSlot(cartSlot);
			Vec3 onRail = new Vec3(railPos.getX() + 0.5, railPos.getY() + 0.0625, railPos.getZ() + 0.5);
			manager.useItemOn(player, InteractionHand.MAIN_HAND, new BlockHitResult(onRail, Direction.UP, railPos, false));
		}
		inv.setSelectedSlot(previous);
		((InteractionManagerAccessor) manager).pvptricks$syncSelectedSlot();
	}

	private static int findHotbar(Inventory inv, Predicate<ItemStack> predicate) {
		for (int i = 0; i < Inventory.getSelectionSize(); i++) {
			if (predicate.test(inv.getItem(i))) return i;
		}
		return -1;
	}

	/** Ten sam ruch co PersistentProjectileEntity: przesunięcie, opór 0.99, grawitacja 0.05. */
	private static BlockHitResult simulateArrow(LocalPlayer player, ClientLevel world, float speed) {
		float yaw = player.getYRot();
		float pitch = player.getXRot();
		Vec3 velocity = new Vec3(
				-Mth.sin(yaw * RAD) * Mth.cos(pitch * RAD),
				-Mth.sin(pitch * RAD),
				Mth.cos(yaw * RAD) * Mth.cos(pitch * RAD)).normalize().scale(speed);
		// Serwer dolicza ruch strzelca (w pionie tylko w powietrzu).
		velocity = velocity.add(
				player.getX() - player.xo,
				player.onGround() ? 0.0 : player.getY() - player.yo,
				player.getZ() - player.zo);

		Vec3 eye = player.getEyePosition();
		Vec3 pos = new Vec3(player.getX(), player.getEyeY() - 0.1, player.getZ());
		for (int i = 0; i < 40; i++) {
			Vec3 next = pos.add(velocity);
			BlockHitResult hit = world.clip(new ClipContext(
					pos, next, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
			if (hit.getType() != HitResult.Type.MISS) return hit;
			if (next.distanceToSqr(eye) > 12.0 * 12.0) return null; // i tak poza zasięgiem stawiania
			pos = next;
			velocity = velocity.scale(0.99).add(0.0, -0.05, 0.0);
		}
		return null;
	}
}
