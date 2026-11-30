package pl.vsake.pvptricks.mixin;

import net.minecraft.client.render.entity.EntityRenderer;
import net.minecraft.client.render.entity.state.EntityRenderState;
import net.minecraft.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import pl.vsake.pvptricks.Friends;
import pl.vsake.pvptricks.HealthTags;
import pl.vsake.pvptricks.PlayerEsp;

@Mixin(EntityRenderer.class)
public abstract class EntityRendererMixin {
	@Inject(method = "updateRenderState", at = @At("TAIL"))
	private void pvptricks$renderState(Entity entity, EntityRenderState state, float tickProgress, CallbackInfo ci) {
		if (state.displayName != null) {
			state.displayName = Friends.decorate(entity, HealthTags.decorate(entity, state.displayName));
		}
		// Obrys ESP w kolorze ESP (gra wpisała tu kolor drużyny).
		state.outlineColor = pl.vsake.pvptricks.HitFx.outlineColor(entity, PlayerEsp.outlineColor(entity, state.outlineColor));
	}
}
