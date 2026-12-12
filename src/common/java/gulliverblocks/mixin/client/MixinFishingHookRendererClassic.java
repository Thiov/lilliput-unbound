//#if MC < 1.21.2
//$$ package gulliverblocks.mixin.client;
//$$
//$$ import com.mojang.blaze3d.vertex.PoseStack;
//$$ import gulliverblocks.client.ClientProjectiles;
//$$ import net.minecraft.client.renderer.MultiBufferSource;
//$$ import net.minecraft.client.renderer.entity.FishingHookRenderer;
//$$ import net.minecraft.world.entity.projectile.FishingHook;
//$$ import org.spongepowered.asm.mixin.Mixin;
//$$ import org.spongepowered.asm.mixin.Unique;
//$$ import org.spongepowered.asm.mixin.injection.At;
//$$ import org.spongepowered.asm.mixin.injection.Inject;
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
//$$ }
//#endif
