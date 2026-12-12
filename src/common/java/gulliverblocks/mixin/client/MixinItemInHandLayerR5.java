//#if MC >= 1.21.2
package gulliverblocks.mixin.client;

import com.mojang.blaze3d.vertex.PoseStack;
import gulliverblocks.client.ScaledItems;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.layers.ItemInHandLayer;
import net.minecraft.client.renderer.entity.state.ArmedEntityRenderState;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Third person (round 5, D261): Gulliver scales an item in a resized
 * humanoid's hand by 1/sqrt(size) on top of the size-scaled model, assuming
 * a normal item; held items are drawn at their true size here, so that
 * factor is undone for this arm's item (ScaledItems.thirdPersonUndo).
 */
@Mixin(ItemInHandLayer.class)
public abstract class MixinItemInHandLayerR5 {
    //#if MC >= 1.21.11
    @Inject(method = "submitArmWithItem(Lnet/minecraft/client/renderer/entity/state/ArmedEntityRenderState;Lnet/minecraft/client/renderer/item/ItemStackRenderState;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/entity/HumanoidArm;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;I)V",
            at = @At("HEAD"))
    private void gb$r5iUndoGulliver(ArmedEntityRenderState state, ItemStackRenderState item, ItemStack stack, HumanoidArm arm, PoseStack poseStack,
                                    SubmitNodeCollector collector, int light, CallbackInfo ci) {
        ((ScaledItems.State) item).gb$r5iSetUndo(ScaledItems.thirdPersonUndo(state));
    }
    //#else
    //$$ /** 1.21.10: the arm's item comes without its stack. */
    //$$ @Inject(method = "submitArmWithItem(Lnet/minecraft/client/renderer/entity/state/ArmedEntityRenderState;Lnet/minecraft/client/renderer/item/ItemStackRenderState;Lnet/minecraft/world/entity/HumanoidArm;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;I)V",
    //$$         at = @At("HEAD"))
    //$$ private void gb$r5iUndoGulliver(ArmedEntityRenderState state, ItemStackRenderState item, HumanoidArm arm, PoseStack poseStack,
    //$$                                 SubmitNodeCollector collector, int light, CallbackInfo ci) {
    //$$     ((ScaledItems.State) item).gb$r5iSetUndo(ScaledItems.thirdPersonUndo(state));
    //$$ }
    //#endif
}
//#endif
