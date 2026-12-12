//#if MC < 1.21.2
//$$ package gulliverblocks.mixin.client;
//$$
//$$ import com.mojang.blaze3d.vertex.PoseStack;
//$$ import gulliverblocks.client.ItemCheck;
//$$ import gulliverblocks.client.ScaledItems;
//$$ import net.minecraft.client.renderer.MultiBufferSource;
//$$ import net.minecraft.client.renderer.entity.ItemEntityRenderer;
//$$ import net.minecraft.world.entity.item.ItemEntity;
//$$ import org.spongepowered.asm.mixin.Mixin;
//$$ import org.spongepowered.asm.mixin.injection.At;
//$$ import org.spongepowered.asm.mixin.injection.Inject;
//$$ import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
//$$
//$$ /**
//$$  * A dropped item is drawn at its scale before 1.21.2 (DESIGN.md 10.1; round 5, D260): the whole drop is scaled about
//$$  * the entity's position (model, hover, bob, a stack's copies; the shadow in MixinEntityRendererShadowClassic), and its
//$$  * items are drawn with the drop as their holder (ScaledItems.factor leaves them to this scale).
//$$  */
//$$ @Mixin(ItemEntityRenderer.class)
//$$ public abstract class MixinItemEntityRendererClassic {
//$$     private static final String RENDER = "render(Lnet/minecraft/world/entity/item/ItemEntity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V";
//$$
//$$     @Inject(method = RENDER, at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/PoseStack;pushPose()V", ordinal = 0, shift = At.Shift.AFTER))
//$$     private void gb$r5iScaleDrop(ItemEntity entity, float yaw, float partial, PoseStack pose, MultiBufferSource buffers, int light, CallbackInfo ci) {
//$$         ScaledItems.owner(entity);
//$$         float s = ScaledItems.dropSize(entity);
//$$         if (ItemCheck.ENABLED) ItemCheck.dropSubmitted(entity, s);
//$$         if (s != 1.0F) pose.scale(s, s, s);
//$$     }
//$$
//$$     @Inject(method = RENDER, at = @At("RETURN"))
//$$     private void gb$r5iDropDone(ItemEntity entity, float yaw, float partial, PoseStack pose, MultiBufferSource buffers, int light, CallbackInfo ci) {
//$$         ScaledItems.owner(null);
//$$     }
//$$ }
//#endif
