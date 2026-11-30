package pl.vsake.pvptricks;

import java.util.Locale;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;

/** Dopisuje HP (i absorpcję) do nazwy nad głową innych graczy. */
public final class HealthTags {
	private HealthTags() {
	}

	public static Component decorate(Entity entity, Component name) {
		if (!PvpTricksMod.config.healthTags) return name;
		if (!(entity instanceof Player player) || player == Minecraft.getInstance().player) return name;

		float health = player.getHealth();
		float max = Math.max(1f, player.getMaxHealth());
		float ratio = health / max;
		ChatFormatting color = ratio > 0.66f ? ChatFormatting.GREEN : ratio > 0.33f ? ChatFormatting.YELLOW : ChatFormatting.RED;

		MutableComponent text = Component.empty().append(name).append(" ")
				.append(Component.literal(number(health) + "❤").withStyle(color));
		float absorption = player.getAbsorptionAmount();
		if (absorption > 0f) {
			text.append(Component.literal(" +" + number(absorption)).withStyle(ChatFormatting.GOLD));
		}
		return text;
	}

	static String number(float value) {
		float rounded = Math.round(value * 2f) / 2f; // do pół punktu
		return rounded == (int) rounded ? String.valueOf((int) rounded) : String.format(Locale.ROOT, "%.1f", rounded);
	}
}
