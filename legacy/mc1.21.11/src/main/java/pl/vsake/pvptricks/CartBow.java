package pl.vsake.pvptricks;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.network.ClientPlayerInteractionManager;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.enchantment.Enchantments;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.BowItem;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.registry.tag.BlockTags;
import net.minecraft.registry.tag.ItemTags;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;
import pl.vsake.pvptricks.mixin.InteractionManagerAccessor;

import java.util.function.Predicate;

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
	public static void beforeRelease(PlayerEntity player) {
		pending = false;
		if (!PvpTricksMod.config.cartBow) return;
		ItemStack active = player.getActiveItem();
		if (!(active.getItem() instanceof BowItem) || !Util.hasEnchantment(active, Enchantments.FLAME)) return;
		useTicks = player.getItemUseTime();
		pending = true;
	}

	/** Na końcu stopUsingItem - pakiet wystrzału już poszedł, strzała powstanie przed naszym torem. */
	public static void afterRelease(MinecraftClient client) {
		if (!pending) return;
		pending = false;
		ClientPlayerEntity player = client.player;
		ClientWorld world = client.world;
		ClientPlayerInteractionManager manager = client.interactionManager;
		if (player == null || world == null || manager == null) return;

		float pull = BowItem.getPullProgress(useTicks);
		if (pull < 0.1f) return; // za słaby naciąg, serwer nie wystrzeli

		PlayerInventory inv = player.getInventory();
		int cartSlot = findHotbar(inv, stack -> stack.isOf(Items.TNT_MINECART));
		if (cartSlot < 0) return;

		BlockHitResult landing = simulateArrow(player, world, pull * 3.0f);
		if (landing == null) return;
		BlockPos ground = landing.getBlockPos();
		BlockPos railPos = ground.up();

		boolean railExists = world.getBlockState(railPos).isIn(BlockTags.RAILS);
		int railSlot = -1;
		if (!railExists) {
			railSlot = findHotbar(inv, stack -> stack.isIn(ItemTags.RAILS));
			if (railSlot < 0 || landing.getSide() != Direction.UP || !world.getBlockState(railPos).isReplaceable()) return;
		}
		if (!player.canInteractWithBlockAt(ground, 0.5)) {
			player.sendMessage(Text.translatable("pvptricks.msg.cart.far").formatted(Formatting.YELLOW), true);
			return;
		}

		int previous = inv.getSelectedSlot();
		if (PvpTricksMod.config.cartShow) Visuals.showSlot(cartSlot);
		if (!railExists) {
			inv.setSelectedSlot(railSlot);
			manager.interactBlock(player, Hand.MAIN_HAND, new BlockHitResult(landing.getPos(), Direction.UP, ground, false));
		}
		if (world.getBlockState(railPos).isIn(BlockTags.RAILS)) {
			inv.setSelectedSlot(cartSlot);
			Vec3d onRail = new Vec3d(railPos.getX() + 0.5, railPos.getY() + 0.0625, railPos.getZ() + 0.5);
			manager.interactBlock(player, Hand.MAIN_HAND, new BlockHitResult(onRail, Direction.UP, railPos, false));
		}
		inv.setSelectedSlot(previous);
		((InteractionManagerAccessor) manager).pvptricks$syncSelectedSlot();
	}

	private static int findHotbar(PlayerInventory inv, Predicate<ItemStack> predicate) {
		for (int i = 0; i < PlayerInventory.getHotbarSize(); i++) {
			if (predicate.test(inv.getStack(i))) return i;
		}
		return -1;
	}

	/** Ten sam ruch co PersistentProjectileEntity: przesunięcie, opór 0.99, grawitacja 0.05. */
	private static BlockHitResult simulateArrow(ClientPlayerEntity player, ClientWorld world, float speed) {
		float yaw = player.getYaw();
		float pitch = player.getPitch();
		Vec3d velocity = new Vec3d(
				-MathHelper.sin(yaw * RAD) * MathHelper.cos(pitch * RAD),
				-MathHelper.sin(pitch * RAD),
				MathHelper.cos(yaw * RAD) * MathHelper.cos(pitch * RAD)).normalize().multiply(speed);
		// Serwer dolicza ruch strzelca (w pionie tylko w powietrzu).
		velocity = velocity.add(
				player.getX() - player.lastX,
				player.isOnGround() ? 0.0 : player.getY() - player.lastY,
				player.getZ() - player.lastZ);

		Vec3d eye = player.getEyePos();
		Vec3d pos = new Vec3d(player.getX(), player.getEyeY() - 0.1, player.getZ());
		for (int i = 0; i < 40; i++) {
			Vec3d next = pos.add(velocity);
			BlockHitResult hit = world.raycast(new RaycastContext(
					pos, next, RaycastContext.ShapeType.COLLIDER, RaycastContext.FluidHandling.NONE, player));
			if (hit.getType() != HitResult.Type.MISS) return hit;
			if (next.squaredDistanceTo(eye) > 12.0 * 12.0) return null; // i tak poza zasięgiem stawiania
			pos = next;
			velocity = velocity.multiply(0.99).add(0.0, -0.05, 0.0);
		}
		return null;
	}
}
