//#if MC >= 1.21.2
package gulliverblocks.mixin.client;

import gulliverblocks.client.ScaledThings;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** A scaled thing's draw size goes onto its render state before the shadow is extracted; its shadow is that much smaller (D343). */
@Mixin(EntityRenderer.class)
public abstract class MixinEntityRendererR6E {
    @Inject(method = "extractRenderState(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/client/renderer/entity/state/EntityRenderState;F)V",
            at = @At("HEAD"))
    private void gb$r6eDrawnSize(Entity entity, EntityRenderState state, float partialTicks, CallbackInfo ci) {
        ((ScaledThings.Drawn) state).gb$r6eSetDrawnSize(ScaledThings.size(entity));
    }

    @Inject(method = "getShadowRadius(Lnet/minecraft/client/renderer/entity/state/EntityRenderState;)F", at = @At("RETURN"), cancellable = true)
    private void gb$r6eShadow(EntityRenderState state, CallbackInfoReturnable<Float> cir) {
        float s = ((ScaledThings.Drawn) state).gb$r6eDrawnSize();
        if (s != 1.0F) cir.setReturnValue(cir.getReturnValueF() * s);
    }
}
//#endif
