package pl.vsake.pvptricks;

import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.text.MutableText;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;

import java.util.Locale;

/** Dopisuje HP (i absorpcję) do nazwy nad głową innych graczy. */
public final class HealthTags {
	private HealthTags() {
	}

	public static Text decorate(Entity entity, Text name) {
		if (!PvpTricksMod.config.healthTags) return name;
		if (!(entity instanceof PlayerEntity player) || player == MinecraftClient.getInstance().player) return name;

		float health = player.getHealth();
		float max = Math.max(1f, player.getMaxHealth());
		float ratio = health / max;
		Formatting color = ratio > 0.66f ? Formatting.GREEN : ratio > 0.33f ? Formatting.YELLOW : Formatting.RED;

		MutableText text = Text.empty().append(name).append(" ")
				.append(Text.literal(number(health) + "❤").formatted(color));
		float absorption = player.getAbsorptionAmount();
		if (absorption > 0f) {
			text.append(Text.literal(" +" + number(absorption)).formatted(Formatting.GOLD));
		}
		return text;
	}

	static String number(float value) {
		float rounded = Math.round(value * 2f) / 2f; // do pół punktu
		return rounded == (int) rounded ? String.valueOf((int) rounded) : String.format(Locale.ROOT, "%.1f", rounded);
	}
}
