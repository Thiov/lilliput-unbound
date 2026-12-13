//#if MC < 1.20.5
//$$ package gulliverblocks.mixin.client;
//$$
//$$ import com.mojang.blaze3d.vertex.PoseStack;
//$$ import gulliverblocks.client.LatticeRendererClassic;
//$$ import gulliverblocks.client.LatticeTargeting;
//$$ import net.minecraft.client.Camera;
//$$ import net.minecraft.client.renderer.GameRenderer;
//$$ import net.minecraft.client.renderer.LevelRenderer;
//$$ import net.minecraft.client.renderer.LightTexture;
//$$ import net.minecraft.client.renderer.RenderType;
//$$ import net.minecraft.client.renderer.culling.Frustum;
//$$ import org.joml.Matrix4f;
//$$ import org.spongepowered.asm.mixin.Mixin;
//$$ import org.spongepowered.asm.mixin.Shadow;
//$$ import org.spongepowered.asm.mixin.injection.At;
//$$ import org.spongepowered.asm.mixin.injection.Inject;
//$$ import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
//$$
//$$ /**
//$$  * {@code MixinLevelRendererLatticeClassic} before 1.20.5 (D473): the same four places; the view rotation is in the pose stack
//$$  * {@code renderLevel} is given, not in the render system's matrix, so the lattice draws start from that stack.
//$$  */
//$$ @Mixin(LevelRenderer.class)
//$$ public abstract class MixinLevelRendererLatticeNbtClassic {
//$$     @Shadow
//$$     private Frustum cullingFrustum;
//$$
//$$     @Inject(method = "renderLevel", at = @At("HEAD"))
//$$     private void gb$latticeFrame(PoseStack poseStack, float partialTick, long finishNanos, boolean renderBlockOutline, Camera camera, GameRenderer gameRenderer,
//$$                                  LightTexture lightTexture, Matrix4f projectionMatrix, CallbackInfo ci) {
//$$         LatticeRendererClassic.beginFrame();
//$$         LatticeRendererClassic.view = poseStack.last();
//$$     }
//$$
//$$     @Inject(method = "renderChunkLayer", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/ShaderInstance;clear()V"))
//$$     private void gb$latticeLayer(RenderType layer, PoseStack poseStack, double camX, double camY, double camZ, Matrix4f projection, CallbackInfo ci) {
//$$         LatticeRendererClassic.drawLayer(layer, camX, camY, camZ, cullingFrustum);
//$$     }
//$$
//$$     /** After the world's block entities, before their batches end (the second pose-stack check of renderLevel). */
//$$     @Inject(method = "renderLevel", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/LevelRenderer;checkPoseStack(Lcom/mojang/blaze3d/vertex/PoseStack;)V",
//$$             ordinal = 1))
//$$     private void gb$latticeBlockEntities(PoseStack poseStack, float partialTick, long finishNanos, boolean renderBlockOutline, Camera camera, GameRenderer gameRenderer,
//$$                                          LightTexture lightTexture, Matrix4f projectionMatrix, CallbackInfo ci) {
//$$         LatticeRendererClassic.renderBlockEntities(camera, partialTick);
//$$     }
//$$
//$$     /** After the world's crumbling, before the crumbling buffers end (the third pose-stack check). */
//$$     @Inject(method = "renderLevel", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/LevelRenderer;checkPoseStack(Lcom/mojang/blaze3d/vertex/PoseStack;)V",
//$$             ordinal = 2))
//$$     private void gb$latticeBreaking(PoseStack poseStack, float partialTick, long finishNanos, boolean renderBlockOutline, Camera camera, GameRenderer gameRenderer,
//$$                                     LightTexture lightTexture, Matrix4f projectionMatrix, CallbackInfo ci) {
//$$         LatticeRendererClassic.renderBreaking(camera);
//$$         if (renderBlockOutline) LatticeTargeting.renderOutline(camera);
//$$     }
//$$
//$$     /** The world block's outline gives way to the lattice outline drawn above. */
//$$     @Inject(method = "renderHitOutline", at = @At("HEAD"), cancellable = true)
//$$     private void gb$latticeOutline(PoseStack poseStack, com.mojang.blaze3d.vertex.VertexConsumer consumer,
//$$                                    net.minecraft.world.entity.Entity entity, double camX, double camY, double camZ, net.minecraft.core.BlockPos pos,
//$$                                    net.minecraft.world.level.block.state.BlockState state, CallbackInfo ci) {
//$$         if (LatticeTargeting.outlineTaken()) ci.cancel();
//$$     }
//$$ }
//#endif
