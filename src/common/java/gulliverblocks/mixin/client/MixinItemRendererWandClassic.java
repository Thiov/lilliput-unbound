//#if MC < 1.21.2
//$$ package gulliverblocks.mixin.client;
//$$
//$$ import com.mojang.blaze3d.vertex.PoseStack;
//$$ import gulliverblocks.client.WandRendererClassic;
//$$ import gulliverblocks.item.WandItem;
//$$ import net.minecraft.client.renderer.MultiBufferSource;
//$$ import net.minecraft.client.renderer.entity.ItemRenderer;
//$$ import net.minecraft.client.resources.model.BakedModel;
//$$ import net.minecraft.world.item.ItemDisplayContext;
//$$ import net.minecraft.world.item.ItemStack;
//$$ import org.spongepowered.asm.mixin.Mixin;
//$$ import org.spongepowered.asm.mixin.injection.At;
//$$ import org.spongepowered.asm.mixin.injection.Inject;
//$$ import org.spongepowered.asm.mixin.injection.ModifyVariable;
//$$ import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
//$$
//$$ /** The Lattice Wand's look before 1.21.2 (D455, client/WandRendererClassic): its shaft for the context, then its floating layer. */
//$$ @Mixin(ItemRenderer.class)
//$$ public abstract class MixinItemRendererWandClassic {
//$$     private static final String RENDER = "render(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/item/ItemDisplayContext;ZLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;IILnet/minecraft/client/resources/model/BakedModel;)V";
//$$
//$$     @ModifyVariable(method = RENDER, at = @At("HEAD"), argsOnly = true)
//$$     private BakedModel gb$r6wShaft(BakedModel model, ItemStack stack, ItemDisplayContext context) {
//$$         return stack.getItem() instanceof WandItem ? WandRendererClassic.shaft(stack, context, model) : model;
//$$     }
//$$
//$$     @Inject(method = RENDER, at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/PoseStack;popPose()V"))
//$$     private void gb$r6wFloating(ItemStack stack, ItemDisplayContext context, boolean leftHand, PoseStack pose, MultiBufferSource buffers, int light,
//$$                                 int overlay, BakedModel model, CallbackInfo ci) {
//$$         if (stack.getItem() instanceof WandItem) WandRendererClassic.floating(stack, context, pose, buffers, light);
//$$     }
//$$ }
//#endif
