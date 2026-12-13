//#if MC < 1.21.2
//$$ package gulliverblocks.mixin.client;
//$$
//$$ import com.mojang.blaze3d.vertex.PoseStack;
//$$ import com.mojang.blaze3d.vertex.VertexConsumer;
//$$ import gulliverblocks.client.ClientProjectiles;
//$$ import gulliverblocks.client.ItemCheck;
//$$ import gulliverblocks.client.ScaledFishingLine;
//$$ import net.minecraft.client.renderer.MultiBufferSource;
//$$ import net.minecraft.client.renderer.entity.FishingHookRenderer;
//$$ import net.minecraft.world.entity.projectile.FishingHook;
//$$ import org.spongepowered.asm.mixin.Mixin;
//$$ import org.spongepowered.asm.mixin.Unique;
//$$ import org.spongepowered.asm.mixin.injection.At;
//$$ import org.spongepowered.asm.mixin.injection.Inject;
//$$ import org.spongepowered.asm.mixin.injection.ModifyArg;
//$$ import org.spongepowered.asm.mixin.injection.Redirect;
//$$ import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
//$$
//$$ /** A scaled rod's bobber is drawn at its size (round 6, D348) before 1.21.2; the line still runs from the bobber to the rod. */
//$$ @Mixin(FishingHookRenderer.class)
//$$ public abstract class MixinFishingHookRendererClassic {
//$$     @Unique
//$$     private float gb$r6pBobber = 1.0F;
//$$
//$$     @Inject(method = "render(Lnet/minecraft/world/entity/projectile/FishingHook;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
//$$             at = @At("HEAD"))
//$$     private void gb$r6pBobberSize(FishingHook hook, float yaw, float partial, PoseStack poseStack, MultiBufferSource buffers, int light, CallbackInfo ci) {
//$$         gb$r6pBobber = ClientProjectiles.bobberScale(hook);
//$$     }
//$$
//$$     @Redirect(method = "render(Lnet/minecraft/world/entity/projectile/FishingHook;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
//$$             at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/PoseStack;scale(FFF)V", ordinal = 0))
//$$     private void gb$r6pBobberScale(PoseStack poseStack, float x, float y, float z) {
//$$         float f = gb$r6pBobber;
//$$         poseStack.scale(x * f, y * f, z * f);
//$$     }
//$$
//$$     @Unique
//$$     private FishingHook gb$r13cHook;
//$$     @Unique
//$$     private float gb$r13cPartial;
//$$
//$$     @Inject(method = "render(Lnet/minecraft/world/entity/projectile/FishingHook;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
//$$             at = @At("HEAD"))
//$$     private void gb$r13cStart(FishingHook hook, float yaw, float partial, PoseStack poseStack, MultiBufferSource buffers, int light, CallbackInfo ci) {
//$$         gb$r13cHook = hook;
//$$         gb$r13cPartial = partial;
//$$     }
//$$
//$$     /** The item check's probe of the line's start: each piece of the line is drawn towards it, from where it is tied to the bobber. */
//$$     @ModifyArg(method = "render(Lnet/minecraft/world/entity/projectile/FishingHook;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
//$$             at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/entity/FishingHookRenderer;stringVertex(FFFLcom/mojang/blaze3d/vertex/VertexConsumer;Lcom/mojang/blaze3d/vertex/PoseStack$Pose;FF)V"),
//$$             index = 2)
//$$     private float gb$r13cProbe(float x, float y, float z, VertexConsumer out, PoseStack.Pose pose, float from, float to) {
//$$         if (ItemCheck.ENABLED && from == 0.0F && gb$r13cHook.getPlayerOwner() != null)
//$$             ItemCheck.fishingLine(gb$r13cHook.getPosition(gb$r13cPartial).add(x, y + ScaledFishingLine.BOBBER_TOP, z),
//$$                     gb$r13cHook.getPlayerOwner().getEyePosition(gb$r13cPartial));
//$$         return z;
//$$     }
//$$ }
//#endif
