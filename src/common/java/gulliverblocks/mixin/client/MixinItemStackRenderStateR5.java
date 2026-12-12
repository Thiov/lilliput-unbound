//#if MC >= 1.21.2
package gulliverblocks.mixin.client;

import com.mojang.blaze3d.vertex.PoseStack;
import gulliverblocks.client.ItemCheck;
import gulliverblocks.client.ScaledItems;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.world.item.ItemDisplayContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * A scaled item is drawn at its scale (DESIGN.md 10.1; round 5, D260): the
 * factor set when the state was filled (ScaledItems.factor) scales the whole
 * item about the point vanilla anchors it at (the hand, the frame's centre),
 * before the model's display transform, inside its own pose scope.
 */
@Mixin(ItemStackRenderState.class)
public abstract class MixinItemStackRenderStateR5 implements ScaledItems.State {
    @Shadow
    ItemDisplayContext displayContext;

    @Unique
    private float gb$r5iScale = 1.0F;
    @Unique
    private float gb$r5iUndo = 1.0F;
    @Unique
    private boolean gb$r5iPushed;

    @Override
    public float gb$r5iScale() {
        return gb$r5iScale;
    }

    @Override
    public void gb$r5iSetScale(float scale) {
        gb$r5iScale = scale;
    }

    @Override
    public void gb$r5iSetUndo(float undo) {
        gb$r5iUndo = undo;
    }

    @Inject(method = "clear", at = @At("TAIL"))
    private void gb$r5iClear(CallbackInfo ci) {
        gb$r5iScale = 1.0F;
        gb$r5iUndo = 1.0F;
    }

    @Inject(method = "submit", at = @At("HEAD"))
    private void gb$r5iSubmitScaled(PoseStack poseStack, SubmitNodeCollector collector, int light, int overlay, int outline, CallbackInfo ci) {
        float s = gb$r5iScale * gb$r5iUndo;
        if (ItemCheck.ENABLED) ItemCheck.submitted(displayContext, gb$r5iScale, gb$r5iUndo, poseStack.last().pose());
        gb$r5iPushed = s != 1.0F;
        if (!gb$r5iPushed) return;
        poseStack.pushPose();
        poseStack.scale(s, s, s);
    }

    @Inject(method = "submit", at = @At("RETURN"))
    private void gb$r5iSubmitScaledEnd(PoseStack poseStack, SubmitNodeCollector collector, int light, int overlay, int outline, CallbackInfo ci) {
        if (!gb$r5iPushed) return;
        gb$r5iPushed = false;
        poseStack.popPose();
    }
}
//#endif
