package gulliverblocks.mixin.client;

import com.mojang.blaze3d.vertex.PoseStack;
import gulliverblocks.client.ScaledTntRenderState;
import gulliverblocks.common.ScaledTnt;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.TntRenderer;
import net.minecraft.client.renderer.entity.state.TntRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.world.entity.item.PrimedTnt;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Renders a scaled TNT at its block size (a giant blinking cube for 8x, a tiny
 *  one for 1/8x) by scaling the render pose about the entity origin. */
@Mixin(TntRenderer.class)
public abstract class MixinTntRenderer {

    @Inject(method = "extractRenderState(Lnet/minecraft/world/entity/item/PrimedTnt;Lnet/minecraft/client/renderer/entity/state/TntRenderState;F)V",
            at = @At("TAIL"))
    private void gulliverblocks$extractScale(PrimedTnt tnt, TntRenderState state, float partial,
                                             CallbackInfo ci) {
        ((ScaledTntRenderState) state).gulliverblocks$scale(((ScaledTnt) tnt).gulliverblocks$getScale());
    }

    @Inject(method = "submit(Lnet/minecraft/client/renderer/entity/state/TntRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/renderer/state/level/CameraRenderState;)V",
            at = @At("HEAD"))
    private void gulliverblocks$pushScale(TntRenderState state, PoseStack poseStack,
                                          SubmitNodeCollector collector, CameraRenderState camera,
                                          CallbackInfo ci) {
        float s = ((ScaledTntRenderState) state).gulliverblocks$scale();
        if (s != 1.0F) {
            poseStack.pushPose();
            poseStack.scale(s, s, s);
        }
    }

    @Inject(method = "submit(Lnet/minecraft/client/renderer/entity/state/TntRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/renderer/state/level/CameraRenderState;)V",
            at = @At("RETURN"))
    private void gulliverblocks$popScale(TntRenderState state, PoseStack poseStack,
                                         SubmitNodeCollector collector, CameraRenderState camera,
                                         CallbackInfo ci) {
        if (((ScaledTntRenderState) state).gulliverblocks$scale() != 1.0F) {
            poseStack.popPose();
        }
    }
}
