package pl.vsake.pvptricks;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.EntityHitResult;

/** Auto gapple: je zwykłe złote jabłko poniżej progu HP, a enchantowane dopiero przy bardzo niskim. */
public final class AutoGapple {
	/** Najdłużej tyle ticków czeka z jedzeniem na twój hit. */
	private static final int MAX_WAIT = 10;
	private static int waited;

	private AutoGapple() {
	}

	public static void tick(Minecraft client) {
		Config cfg = PvpTricksMod.config;
		LocalPlayer p = client.player;
		boolean eating = UseHold.owner() == UseHold.Owner.APPLE;
		if (!cfg.autoGapple || p == null || client.gui.screen() != null || p.isCreative() || p.isSpectator() || !p.isAlive()) {
			if (eating) UseHold.stop(client);
			return;
		}
		if (eating || UseHold.owner() != null || p.isUsingItem()) return;
		float hp = p.getHealth() + p.getAbsorptionAmount();
		boolean emergency = hp <= cfg.autoGappleNotch;
		if (hp > cfg.autoGappleHealth && !emergency) {
			waited = 0;
			return;
		}
		// Regeneracja z poprzedniego jabłka jeszcze działa: drugie byłoby zmarnowane.
		MobEffectInstance regen = p.getEffect(MobEffects.REGENERATION);
		if (!emergency && regen != null && regen.getAmplifier() >= 1) return;
		int slot = emergency ? find(p, Items.ENCHANTED_GOLDEN_APPLE) : Integer.MIN_VALUE;
		if (slot == Integer.MIN_VALUE) slot = find(p, Items.GOLDEN_APPLE);
		if (slot == Integer.MIN_VALUE) return;
		if (!emergency && hitComing(client, p) && ++waited <= MAX_WAIT) return;
		waited = 0;
		UseHold.start(client, UseHold.Owner.APPLE, slot);
	}

	/** Celownik jest na przeciwniku, a cios prawie naładowany. */
	private static boolean hitComing(Minecraft client, LocalPlayer p) {
		return client.hitResult instanceof EntityHitResult hit && hit.getEntity() instanceof LivingEntity target && target.isAlive()
				&& !Friends.is(target) && p.getAttackStrengthScale(0.5f) > 0.7f;
	}

	/** -1 lewa ręka, 0-8 hotbar, MIN_VALUE brak. */
	private static int find(LocalPlayer p, Item item) {
		if (p.getOffhandItem().is(item)) return -1;
		int slot = Tricks.findHotbar(p.getInventory(), s -> s.is(item));
		return slot >= 0 ? slot : Integer.MIN_VALUE;
	}

	public static void reset() {
		waited = 0;
	}
}
