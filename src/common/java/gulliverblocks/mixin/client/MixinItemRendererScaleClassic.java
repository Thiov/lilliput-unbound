//#if MC < 1.21.2
//$$ package gulliverblocks.mixin.client;
//$$
//$$ import com.mojang.blaze3d.vertex.PoseStack;
//$$ import gulliverblocks.client.ItemCheck;
//$$ import gulliverblocks.client.ScaledItems;
//$$ import net.minecraft.client.renderer.MultiBufferSource;
//$$ import net.minecraft.client.renderer.entity.ItemRenderer;
//$$ import net.minecraft.client.resources.model.BakedModel;
//$$ import net.minecraft.world.entity.LivingEntity;
//$$ import net.minecraft.world.item.ItemDisplayContext;
//$$ import net.minecraft.world.item.ItemStack;
//$$ import net.minecraft.world.level.Level;
//$$ import org.spongepowered.asm.mixin.Mixin;
//$$ import org.spongepowered.asm.mixin.injection.At;
//$$ import org.spongepowered.asm.mixin.injection.Inject;
//$$ import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
//$$
//$$ /**
//$$  * A scaled item is drawn at its scale before 1.21.2, which has no item render states (DESIGN.md 10.1; round 5, D260;
//$$  * the newer MixinItemStackRenderStateR5): every item passes ItemRenderer.render, where the factor of its context and
//$$  * holder (ScaledItems.factor; the holder from renderStatic, the drop from its renderer) scales the whole item about
//$$  * the point vanilla anchors it at, before the model's display transform, inside its own pose scope.
//$$  */
//$$ @Mixin(ItemRenderer.class)
//$$ public abstract class MixinItemRendererScaleClassic {
//$$     @Inject(method = "renderStatic(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/item/ItemDisplayContext;ZLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;Lnet/minecraft/world/level/Level;III)V",
//$$             at = @At("HEAD"))
//$$     private void gb$r5iHolder(LivingEntity holder, ItemStack stack, ItemDisplayContext context, boolean leftHand, PoseStack pose, MultiBufferSource buffers,
//$$                               Level level, int light, int overlay, int seed, CallbackInfo ci) {
//$$         ScaledItems.owner(holder);
//$$     }
//$$
//$$     @Inject(method = "renderStatic(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/item/ItemDisplayContext;ZLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;Lnet/minecraft/world/level/Level;III)V",
//$$             at = @At("RETURN"))
//$$     private void gb$r5iHolderDone(LivingEntity holder, ItemStack stack, ItemDisplayContext context, boolean leftHand, PoseStack pose,
//$$                                   MultiBufferSource buffers, Level level, int light, int overlay, int seed, CallbackInfo ci) {
//$$         ScaledItems.owner(null);
//$$     }
//$$
//$$     @Inject(method = "render", at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/PoseStack;pushPose()V", ordinal = 0, shift = At.Shift.AFTER))
//$$     private void gb$r5iScaled(ItemStack stack, ItemDisplayContext context, boolean leftHand, PoseStack pose, MultiBufferSource buffers, int light,
//$$                               int overlay, BakedModel model, CallbackInfo ci) {
//$$         float s = ScaledItems.factor(context, stack, ScaledItems.owner()), undo = ScaledItems.thirdPersonUndo(context, ScaledItems.owner());
//$$         if (ItemCheck.ENABLED) ItemCheck.submitted(context, s, undo, pose.last().pose());
//$$         s *= undo;
//$$         if (s != 1.0F) pose.scale(s, s, s);
//$$     }
//$$
//$$     /** The item check's probe of where the item's quads are drawn (round 13; MixinSubmitNodeCollectionR12F on 1.21.2+). */
//$$     @Inject(method = "render", at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/PoseStack;translate(FFF)V", ordinal = 0, shift = At.Shift.AFTER))
//$$     private void gb$r13cItemPose(ItemStack stack, ItemDisplayContext context, boolean leftHand, PoseStack pose, MultiBufferSource buffers, int light,
//$$                                  int overlay, BakedModel model, CallbackInfo ci) {
//$$         if (ItemCheck.ENABLED) ItemCheck.itemPose(context, pose.last().pose());
//$$     }
//$$ }
//#endif
