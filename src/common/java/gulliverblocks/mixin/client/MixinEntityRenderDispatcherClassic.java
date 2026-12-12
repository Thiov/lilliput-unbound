//#if MC < 1.21.2
//$$ package gulliverblocks.mixin.client;
//$$
//$$ import com.mojang.blaze3d.vertex.PoseStack;
//$$ import gulliverblocks.client.ClientProjectiles;
//$$ import gulliverblocks.client.ScaledThings;
//$$ import net.minecraft.client.renderer.MultiBufferSource;
//$$ import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
//$$ import net.minecraft.client.renderer.entity.EntityRenderer;
//$$ import net.minecraft.world.entity.Entity;
//$$ import net.minecraft.world.entity.projectile.FishingHook;
//$$ import net.minecraft.world.phys.Vec3;
//$$ import org.spongepowered.asm.mixin.Mixin;
//$$ import org.spongepowered.asm.mixin.injection.At;
//$$ import org.spongepowered.asm.mixin.injection.Inject;
//$$ import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
//$$
//$$ /**
//$$  * Things and projectiles of a scale drawn at their size before 1.21.2, which has no render states (D343, D345; the
//$$  * newer MixinEntityRenderDispatcherR6E/R6P): the renderer's call is scaled about the entity's position, a thing's
//$$  * about its render offset; the shadow shrinks with it (MixinEntityRendererShadowClassic). A fishing hook scales only
//$$  * its bobber (MixinFishingHookRendererClassic).
//$$  */
//$$ @Mixin(EntityRenderDispatcher.class)
//$$ public abstract class MixinEntityRenderDispatcherClassic {
//$$     private static final String RENDER = "Lnet/minecraft/client/renderer/entity/EntityRenderer;render(Lnet/minecraft/world/entity/Entity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V";
//$$
//$$     @Inject(method = "render", at = @At(value = "INVOKE", target = RENDER))
//$$     private <E extends Entity> void gb$scaled(E entity, double x, double y, double z, float yaw, float partial, PoseStack pose, MultiBufferSource buffers,
//$$                                               int light, CallbackInfo ci) {
//$$         pose.pushPose();
//$$         float thing = ScaledThings.size(entity);
//$$         if (thing != 1.0F) {
//$$             EntityRenderer<? super E> renderer = ((EntityRenderDispatcher) (Object) this).getRenderer(entity);
//$$             Vec3 off = renderer.getRenderOffset(entity, partial);
//$$             pose.translate(-off.x, -off.y, -off.z);
//$$             pose.scale(thing, thing, thing);
//$$             pose.translate(off.x, off.y, off.z);
//$$         }
//$$         float projectile = entity instanceof FishingHook ? 1.0F : ClientProjectiles.renderScale(entity);
//$$         if (projectile != 1.0F) pose.scale(projectile, projectile, projectile);
//$$     }
//$$
//$$     @Inject(method = "render", at = @At(value = "INVOKE", target = RENDER, shift = At.Shift.AFTER))
//$$     private <E extends Entity> void gb$unscaled(E entity, double x, double y, double z, float yaw, float partial, PoseStack pose,
//$$                                                 MultiBufferSource buffers, int light, CallbackInfo ci) {
//$$         pose.popPose();
//$$     }
//$$ }
//#endif
