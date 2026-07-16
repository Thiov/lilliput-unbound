package gulliverblocks.mixin.client;

import gulliverblocks.client.ScaledTntRenderState;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * A scaled primed TNT must cast a scaled ground shadow — the renderer's shadow
 * radius is a fixed per-renderer value, so a 8x TNT would otherwise drop a
 * normal-size shadow. Only our scaled TNT's render state implements
 * ScaledTntRenderState, so every other entity is untouched.
 */
@Mixin(EntityRenderer.class)
public abstract class MixinEntityRendererShadow {

    @Inject(method = "getShadowRadius(Lnet/minecraft/client/renderer/entity/state/EntityRenderState;)F",
            at = @At("RETURN"), cancellable = true)
    private void gulliverblocks$scaleShadow(EntityRenderState state,
                                            CallbackInfoReturnable<Float> cir) {
        if (state instanceof ScaledTntRenderState scaled) {
            float s = scaled.gulliverblocks$scale();
            if (s != 1.0F) cir.setReturnValue(cir.getReturnValueF() * s);
        }
    }
}
