//#if MC < 1.21.2
//$$ package gulliverblocks.mixin.client;
//$$
//$$ import com.mojang.blaze3d.vertex.PoseStack;
//$$ import gulliverblocks.client.ClientProjectiles;
//$$ import net.minecraft.client.renderer.MultiBufferSource;
//$$ import net.minecraft.client.renderer.entity.layers.ArrowLayer;
//$$ import net.minecraft.client.renderer.entity.layers.StuckInBodyLayer;
//$$ import net.minecraft.world.entity.LivingEntity;
//$$ import org.spongepowered.asm.mixin.Mixin;
//$$ import org.spongepowered.asm.mixin.Unique;
//$$ import org.spongepowered.asm.mixin.injection.At;
//$$ import org.spongepowered.asm.mixin.injection.Inject;
//$$ import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
//$$
//$$ /** Each arrow stuck in a player is drawn at its own size (play-test 7, D406), before 1.21.2: the i-th one drawn is the i-th that stuck. */
//$$ @Mixin(StuckInBodyLayer.class)
//$$ public abstract class MixinStuckInBodyLayerClassicR9 {
//$$     @Unique
//$$     private int gb$r9Index;
//$$
//$$     private static final String RENDER = "render(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;ILnet/minecraft/world/entity/LivingEntity;FFFFFF)V";
//$$
//$$     @Inject(method = RENDER, at = @At("HEAD"))
//$$     private void gb$r9StuckStart(PoseStack pose, MultiBufferSource buffers, int light, LivingEntity entity, float limbSwing, float limbSwingAmount,
//$$                                  float partial, float age, float yaw, float pitch, CallbackInfo ci) {
//$$         gb$r9Index = 0;
//$$     }
//$$
//$$     @Inject(method = RENDER, at = @At(value = "INVOKE",
//$$             target = "Lnet/minecraft/client/renderer/entity/layers/StuckInBodyLayer;renderStuckItem(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;ILnet/minecraft/world/entity/Entity;FFFF)V"))
//$$     private void gb$r9StuckSize(PoseStack pose, MultiBufferSource buffers, int light, LivingEntity entity, float limbSwing, float limbSwingAmount,
//$$                                 float partial, float age, float yaw, float pitch, CallbackInfo ci) {
//$$         int i = gb$r9Index++;
//$$         if (!((Object) this instanceof ArrowLayer<?, ?>)) return;
//$$         float f = ClientProjectiles.stuckFactor(entity.getId(), i);
//$$         if (f != 1.0F) pose.scale(f, f, f);
//$$     }
//$$ }
//#endif
