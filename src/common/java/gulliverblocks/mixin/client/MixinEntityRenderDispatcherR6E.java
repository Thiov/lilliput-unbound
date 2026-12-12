//#if MC >= 1.21.2
package gulliverblocks.mixin.client;

import com.mojang.blaze3d.vertex.PoseStack;
import gulliverblocks.client.ScaledThings;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * A scaled thing's model is drawn at its size (D343), scaled about the entity's position: the dispatcher has already
 * moved to position + render offset, and the renderer moves back by its offset inside the scaled pose (an item frame's
 * 0.3-block offset is 0.3 lattice blocks).
 */
@Mixin(EntityRenderDispatcher.class)
public abstract class MixinEntityRenderDispatcherR6E {
    @Inject(method = "submit", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/entity/EntityRenderer;submit(Lnet/minecraft/client/renderer/entity/state/EntityRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/renderer/state/level/CameraRenderState;)V"))
    private void gb$r6eScaleThing(EntityRenderState state, CameraRenderState camera, double x, double y, double z, PoseStack pose,
                                  SubmitNodeCollector collector, CallbackInfo ci) {
        float s = ((ScaledThings.Drawn) state).gb$r6eDrawnSize();
        pose.pushPose();
        if (s == 1.0F) return;
        EntityRenderer<?, ? super EntityRenderState> renderer = ((EntityRenderDispatcher) (Object) this).getRenderer(state);
        Vec3 off = renderer.getRenderOffset(state);
        pose.translate(-off.x, -off.y, -off.z);
        pose.scale(s, s, s);
        pose.translate(off.x, off.y, off.z);
    }

    @Inject(method = "submit", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/entity/EntityRenderer;submit(Lnet/minecraft/client/renderer/entity/state/EntityRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/renderer/state/level/CameraRenderState;)V",
            shift = At.Shift.AFTER))
    private void gb$r6eUnscaleThing(EntityRenderState state, CameraRenderState camera, double x, double y, double z, PoseStack pose,
                                    SubmitNodeCollector collector, CallbackInfo ci) {
        pose.popPose();
    }
}
//#endif
