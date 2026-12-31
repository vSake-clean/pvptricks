package pl.vsake.pvptricks.mixin;

import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(Minecraft.class)
public interface MinecraftClientAccessor {
	@Invoker("startAttack")
	boolean pvptricks$doAttack();

	/** Blokada ataku po chybionym kliknięciu (10 ticków). */
	@Accessor("missTime")
	void pvptricks$setMissTime(int ticks);
}
