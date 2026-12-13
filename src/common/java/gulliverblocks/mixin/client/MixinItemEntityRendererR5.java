//#if MC >= 1.21.2
package gulliverblocks.mixin.client;

import com.mojang.blaze3d.vertex.PoseStack;
import gulliverblocks.client.ItemCheck;
import gulliverblocks.client.ScaledItems;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.ItemEntityRenderer;
import net.minecraft.client.renderer.entity.state.ItemEntityRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.world.entity.item.ItemEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * A dropped item is drawn at its scale (DESIGN.md 10.1; round 5, D260): the
 * whole drop is scaled about the entity's position, so the model, the hover
 * above the ground, the bob, the spread of a stack's copies and (with
 * MixinEntityRendererShadowR5) the shadow shrink together, matching the item
 * entity's box, which the frame already scales by 2^k (D110).
 */
@Mixin(ItemEntityRenderer.class)
public abstract class MixinItemEntityRendererR5 {
    @Inject(method = "extractRenderState(Lnet/minecraft/world/entity/item/ItemEntity;Lnet/minecraft/client/renderer/entity/state/ItemEntityRenderState;F)V",
            at = @At("HEAD"))
    private void gb$r5iDropSize(ItemEntity entity, ItemEntityRenderState state, float partialTicks, CallbackInfo ci) {
        ((ScaledItems.Drop) state).gb$r5iSetDropSize(ScaledItems.dropSize(entity));
    }

    /**
     * The drop is scaled as a whole, so its item is not scaled again. From 26.1 on the item's state is filled with the drop
     * as its owner and ScaledItems.factor says so; 1.21.10 and 1.21.11 fill it without one, and a 2x drop came out at 4x.
     */
    @Inject(method = "extractRenderState(Lnet/minecraft/world/entity/item/ItemEntity;Lnet/minecraft/client/renderer/entity/state/ItemEntityRenderState;F)V",
            at = @At("TAIL"))
    private void gb$r13cItemOnce(ItemEntity entity, ItemEntityRenderState state, float partialTicks, CallbackInfo ci) {
        ((ScaledItems.State) state.item).gb$r5iSetScale(1.0F);
    }

    @Inject(method = "submit(Lnet/minecraft/client/renderer/entity/state/ItemEntityRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/renderer/state/level/CameraRenderState;)V",
            at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/PoseStack;pushPose()V", ordinal = 0, shift = At.Shift.AFTER))
    private void gb$r5iScaleDrop(ItemEntityRenderState state, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState camera, CallbackInfo ci) {
        float s = ((ScaledItems.Drop) state).gb$r5iDropSize();
        if (ItemCheck.ENABLED) ItemCheck.dropSubmitted(state, s);
        if (s != 1.0F) poseStack.scale(s, s, s);
    }
}
//#endif
