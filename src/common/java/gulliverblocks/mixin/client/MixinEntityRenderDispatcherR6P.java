//#if MC >= 1.21.2
package gulliverblocks.mixin.client;

import com.mojang.blaze3d.vertex.PoseStack;
import gulliverblocks.client.ClientProjectiles;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.entity.state.FishingHookRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * A projectile of a scale is drawn at its size (round 6, D345): the whole model, its fire and its shadow are
 * scaled about its position, inside vanilla's own pose scope. A fishing hook scales only its bobber.
 */
@Mixin(EntityRenderDispatcher.class)
public abstract class MixinEntityRenderDispatcherR6P {
    @Inject(method = "extractEntity", at = @At("RETURN"))
    private void gb$r6pExtractScale(Entity entity, float partialTicks, CallbackInfoReturnable<EntityRenderState> cir) {
        EntityRenderState state = cir.getReturnValue();
        if (state instanceof ClientProjectiles.State s) {
            s.gb$r6pSetScale(state instanceof FishingHookRenderState ? ClientProjectiles.bobberScale(entity) : ClientProjectiles.renderScale(entity));
        }
    }

    @Inject(method = "submit", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/entity/EntityRenderer;submit(Lnet/minecraft/client/renderer/entity/state/EntityRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/renderer/state/level/CameraRenderState;)V"))
    private void gb$r6pSubmitScaled(EntityRenderState renderState, CameraRenderState camera, double x, double y, double z, PoseStack poseStack,
                                    SubmitNodeCollector collector, CallbackInfo ci) {
        if (renderState instanceof FishingHookRenderState || !(renderState instanceof ClientProjectiles.State s)) return;
        float f = s.gb$r6pScale();
        if (f != 1.0F) poseStack.scale(f, f, f);
    }
}
//#endif
