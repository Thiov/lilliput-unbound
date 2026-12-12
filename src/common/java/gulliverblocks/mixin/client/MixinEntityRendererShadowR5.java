//#if MC >= 1.21.2
package gulliverblocks.mixin.client;

import gulliverblocks.client.ScaledItems;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** A dropped item's shadow is as big as the drop (round 5, D260; the size is on the state before the shadow is extracted). */
@Mixin(EntityRenderer.class)
public abstract class MixinEntityRendererShadowR5 {
    @Inject(method = "getShadowRadius(Lnet/minecraft/client/renderer/entity/state/EntityRenderState;)F", at = @At("RETURN"), cancellable = true)
    private void gb$r5iDropShadow(EntityRenderState state, CallbackInfoReturnable<Float> cir) {
        if (state instanceof ScaledItems.Drop drop && drop.gb$r5iDropSize() != 1.0F) {
            cir.setReturnValue(cir.getReturnValueF() * drop.gb$r5iDropSize());
        }
    }
}
//#endif
