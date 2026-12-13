//#if MC < 1.21.2 && MC >= 1.20.5
//$$ package gulliverblocks.mixin.client;
//$$
//$$ import gulliverblocks.client.LatticeRendererClassic;
//$$ import gulliverblocks.client.LatticeTargeting;
//$$ import net.minecraft.client.Camera;
//$$ import net.minecraft.client.DeltaTracker;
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
//$$  * Lattice meshes, block entities, crumbling and outlines in vanilla's level rendering before 1.21.2 (D453): each
//$$  * terrain layer's lattice sections are drawn with the shader vanilla's sections of that layer were just drawn with;
//$$  * lattice block entities go into vanilla's buffers right after the world's, lattice crumbling into its crumbling
//$$  * buffers after the world's, and the outline of a lattice hit replaces the world block's.
//$$  */
//$$ @Mixin(LevelRenderer.class)
//$$ public abstract class MixinLevelRendererLatticeClassic {
//$$     @Shadow
//$$     private Frustum cullingFrustum;
//$$
//$$     @Inject(method = "renderLevel", at = @At("HEAD"))
//$$     private void gb$latticeFrame(DeltaTracker deltaTracker, boolean renderBlockOutline, Camera camera, GameRenderer gameRenderer,
//$$                                  LightTexture lightTexture, Matrix4f frustumMatrix, Matrix4f projectionMatrix, CallbackInfo ci) {
//$$         LatticeRendererClassic.beginFrame();
//$$     }
//$$
//$$     @Inject(method = "renderSectionLayer", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/ShaderInstance;clear()V"))
//$$     private void gb$latticeLayer(RenderType layer, double camX, double camY, double camZ, Matrix4f modelView, Matrix4f projection, CallbackInfo ci) {
//$$         LatticeRendererClassic.drawLayer(layer, camX, camY, camZ, cullingFrustum);
//$$     }
//$$
//$$     /** After the world's block entities, before their batches end (the second pose-stack check of renderLevel). */
//$$     @Inject(method = "renderLevel", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/LevelRenderer;checkPoseStack(Lcom/mojang/blaze3d/vertex/PoseStack;)V",
//$$             ordinal = 1))
//$$     private void gb$latticeBlockEntities(DeltaTracker deltaTracker, boolean renderBlockOutline, Camera camera, GameRenderer gameRenderer,
//$$                                          LightTexture lightTexture, Matrix4f frustumMatrix, Matrix4f projectionMatrix, CallbackInfo ci) {
//$$         LatticeRendererClassic.renderBlockEntities(camera, deltaTracker.getGameTimeDeltaPartialTick(false));
//$$     }
//$$
//$$     /** After the world's crumbling, before the crumbling buffers end (the third pose-stack check). */
//$$     @Inject(method = "renderLevel", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/LevelRenderer;checkPoseStack(Lcom/mojang/blaze3d/vertex/PoseStack;)V",
//$$             ordinal = 2))
//$$     private void gb$latticeBreaking(DeltaTracker deltaTracker, boolean renderBlockOutline, Camera camera, GameRenderer gameRenderer,
//$$                                     LightTexture lightTexture, Matrix4f frustumMatrix, Matrix4f projectionMatrix, CallbackInfo ci) {
//$$         LatticeRendererClassic.renderBreaking(camera);
//$$         if (renderBlockOutline) LatticeTargeting.renderOutline(camera);
//$$     }
//$$
//$$     /** The world block's outline gives way to the lattice outline drawn above. */
//$$     @Inject(method = "renderHitOutline", at = @At("HEAD"), cancellable = true)
//$$     private void gb$latticeOutline(com.mojang.blaze3d.vertex.PoseStack poseStack, com.mojang.blaze3d.vertex.VertexConsumer consumer,
//$$                                    net.minecraft.world.entity.Entity entity, double camX, double camY, double camZ, net.minecraft.core.BlockPos pos,
//$$                                    net.minecraft.world.level.block.state.BlockState state, CallbackInfo ci) {
//$$         if (LatticeTargeting.outlineTaken()) ci.cancel();
//$$     }
//$$ }
//#endif
