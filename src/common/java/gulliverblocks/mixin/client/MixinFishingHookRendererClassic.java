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
//$$ /**
//$$  * A scaled rod's bobber is drawn at its size (round 6, D348) before 1.21.2, and its line runs from the top of the bobber
//$$  * as it is drawn (D444) to the tip of the rod as it is drawn (D442): the rod end on 1.21.1 is MixinFishingHookRendererR12F's
//$$  * (vanilla's getPlayerHandPos, as on the newer versions); 1.20.1 works it out inside render, so it is moved here (D466).
//$$  */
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
//$$     /** The line is drawn from 0.25 above the hook, the top of a normal bobber: lowered to the top of this one (D444) ... */
//$$     @Inject(method = "render(Lnet/minecraft/world/entity/projectile/FishingHook;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
//$$             at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/PoseStack;popPose()V", ordinal = 0, shift = At.Shift.AFTER))
//$$     private void gb$r13cLineAtBobber(FishingHook hook, float yaw, float partial, PoseStack poseStack, MultiBufferSource buffers, int light, CallbackInfo ci) {
//$$         if (gb$r6pBobber != 1.0F) poseStack.translate(0.0F, ScaledFishingLine.BOBBER_TOP * (gb$r6pBobber - 1.0F), 0.0F);
//$$     }
//$$
//#if MC >= 1.20.5
//$$     /** ... and measured from there, so the rod end stays where it is. */
//$$     @ModifyArg(method = "render(Lnet/minecraft/world/entity/projectile/FishingHook;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
//$$             at = @At(value = "INVOKE", target = "Lnet/minecraft/world/phys/Vec3;add(DDD)Lnet/minecraft/world/phys/Vec3;"), index = 1)
//$$     private double gb$r13cBobberTop(double y) {
//$$         return y * gb$r6pBobber;
//$$     }
//#else
//$$     /** This hook's shift: third person (world x, y, z), first person (screen across, up). */
//$$     @Unique
//$$     private double[] gb$r13cMove = new double[5];
//$$
//$$     @Inject(method = "render(Lnet/minecraft/world/entity/projectile/FishingHook;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
//$$             at = @At("HEAD"))
//$$     private void gb$r13cShift(FishingHook hook, float yaw, float partial, PoseStack poseStack, MultiBufferSource buffers, int light, CallbackInfo ci) {
//$$         net.minecraft.world.entity.player.Player owner = hook.getPlayerOwner();
//$$         gb$r13cMove = owner == null ? new double[5] : gulliverblocks.client.ScaledItems.lineShift(owner, partial);
//$$     }
//$$
//$$     @ModifyArg(method = "render(Lnet/minecraft/world/entity/projectile/FishingHook;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
//$$             at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Camera$NearPlane;getPointOnPlane(FF)Lnet/minecraft/world/phys/Vec3;"), index = 0)
//$$     private float gb$r13cFirstX(float x) {
//$$         return (float) (x + gb$r13cMove[3]);
//$$     }
//$$
//$$     @ModifyArg(method = "render(Lnet/minecraft/world/entity/projectile/FishingHook;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
//$$             at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Camera$NearPlane;getPointOnPlane(FF)Lnet/minecraft/world/phys/Vec3;"), index = 1)
//$$     private float gb$r13cFirstY(float y) {
//$$         return (float) (y + gb$r13cMove[4]);
//$$     }
//$$
//$$     @ModifyArg(method = "render(Lnet/minecraft/world/entity/projectile/FishingHook;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
//$$             at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/entity/FishingHookRenderer;stringVertex(FFFLcom/mojang/blaze3d/vertex/VertexConsumer;Lcom/mojang/blaze3d/vertex/PoseStack$Pose;FF)V"),
//$$             index = 0)
//$$     private float gb$r13cThirdX(float x) {
//$$         return (float) (x + gb$r13cMove[0]);
//$$     }
//$$
//$$     /** The line's height is measured from the top of this bobber (D444), as on 1.21.1, with the rod's part of the third-person start. */
//$$     @ModifyArg(method = "render(Lnet/minecraft/world/entity/projectile/FishingHook;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
//$$             at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/entity/FishingHookRenderer;stringVertex(FFFLcom/mojang/blaze3d/vertex/VertexConsumer;Lcom/mojang/blaze3d/vertex/PoseStack$Pose;FF)V"),
//$$             index = 1)
//$$     private float gb$r13cThirdY(float y) {
//$$         return (float) (y + gb$r13cMove[1] - ScaledFishingLine.BOBBER_TOP * (gb$r6pBobber - 1.0F));
//$$     }
//$$
//$$     @ModifyArg(method = "render(Lnet/minecraft/world/entity/projectile/FishingHook;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
//$$             at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/entity/FishingHookRenderer;stringVertex(FFFLcom/mojang/blaze3d/vertex/VertexConsumer;Lcom/mojang/blaze3d/vertex/PoseStack$Pose;FF)V"),
//$$             index = 2)
//$$     private float gb$r13cThirdZ(float z) {
//$$         return (float) (z + gb$r13cMove[2]);
//$$     }
//#endif
//$$
//$$     /** The item check's probe of the line's start: each piece of the line is drawn towards it, from where it is tied to the bobber. */
//$$     @ModifyArg(method = "render(Lnet/minecraft/world/entity/projectile/FishingHook;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
//$$             at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/entity/FishingHookRenderer;stringVertex(FFFLcom/mojang/blaze3d/vertex/VertexConsumer;Lcom/mojang/blaze3d/vertex/PoseStack$Pose;FF)V"),
//$$             index = 2)
//$$     private float gb$r13cProbe(float x, float y, float z, VertexConsumer out, PoseStack.Pose pose, float from, float to) {
//$$         if (ItemCheck.ENABLED && from == 0.0F && gb$r13cHook.getPlayerOwner() != null)
//$$             ItemCheck.fishingLine(gb$r13cHook.getPosition(gb$r13cPartial).add(x, y + ScaledFishingLine.BOBBER_TOP * gb$r6pBobber, z),
//$$                     gb$r13cHook.getPlayerOwner().getEyePosition(gb$r13cPartial));
//$$         return z;
//$$     }
//$$ }
//#endif
