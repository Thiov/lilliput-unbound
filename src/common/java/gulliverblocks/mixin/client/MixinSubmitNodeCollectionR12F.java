//#if MC >= 1.21.2
package gulliverblocks.mixin.client;

import com.mojang.blaze3d.vertex.PoseStack;
import gulliverblocks.client.ItemCheck;
import net.minecraft.client.renderer.SubmitNodeCollection;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.world.item.ItemDisplayContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * The item check's probe of where an item's quads are drawn (round 12, the fishing line stations, R12-fishline.md):
 * the whole pose an item model is submitted with (the holder's hand, the scale Lilliput and Gulliver put on it and
 * the model's display transform), so the check can find the drawn rod tip. Does nothing outside the item check.
 */
@Mixin(SubmitNodeCollection.class)
public abstract class MixinSubmitNodeCollectionR12F {
    //#if MC >= 26.3
    @Inject(method = "submitItem", at = @At("HEAD"))
    private void gb$r12fItemPose(PoseStack poseStack, ItemDisplayContext displayContext, int lightCoords, int overlayCoords, int outlineColor,
                                 int[] tintLayers, net.minecraft.client.resources.model.geometry.ItemQuads quads, ItemStackRenderState.FoilType foilType,
                                 CallbackInfo ci) {
        if (ItemCheck.ENABLED) ItemCheck.itemPose(displayContext, poseStack.last().pose());
    }
    //#elif MC >= 26.1
    //$$ @Inject(method = "submitItem", at = @At("HEAD"))
    //$$ private void gb$r12fItemPose(PoseStack poseStack, ItemDisplayContext displayContext, int lightCoords, int overlayCoords, int outlineColor,
    //$$                              int[] tintLayers, java.util.List<net.minecraft.client.resources.model.geometry.BakedQuad> quads,
    //$$                              ItemStackRenderState.FoilType foilType, CallbackInfo ci) {
    //$$     if (ItemCheck.ENABLED) ItemCheck.itemPose(displayContext, poseStack.last().pose());
    //$$ }
    //#elif MC >= 1.21.11
    //$$ @Inject(method = "submitItem", at = @At("HEAD"))
    //$$ private void gb$r12fItemPose(PoseStack poseStack, ItemDisplayContext displayContext, int lightCoords, int overlayCoords, int outlineColor,
    //$$                              int[] tintLayers, java.util.List<net.minecraft.client.resources.model.geometry.BakedQuad> quads,
    //$$                              net.minecraft.client.renderer.rendertype.RenderType renderType, ItemStackRenderState.FoilType foilType,
    //$$                              CallbackInfo ci) {
    //$$     if (ItemCheck.ENABLED) ItemCheck.itemPose(displayContext, poseStack.last().pose());
    //$$ }
    //#else
    //$$ @Inject(method = "submitItem", at = @At("HEAD"))
    //$$ private void gb$r12fItemPose(PoseStack poseStack, ItemDisplayContext displayContext, int lightCoords, int overlayCoords, int outlineColor,
    //$$                              int[] tintLayers, java.util.List<net.minecraft.client.resources.model.geometry.BakedQuad> quads,
    //$$                              net.minecraft.client.renderer.RenderType renderType, ItemStackRenderState.FoilType foilType,
    //$$                              CallbackInfo ci) {
    //$$     if (ItemCheck.ENABLED) ItemCheck.itemPose(displayContext, poseStack.last().pose());
    //$$ }
    //#endif
}
//#endif
