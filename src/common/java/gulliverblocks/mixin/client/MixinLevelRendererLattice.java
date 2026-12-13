//#if MC >= 1.21.2
package gulliverblocks.mixin.client;

import com.mojang.blaze3d.vertex.PoseStack;
//#if MC >= 26.3
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.textures.GpuSampler;
import com.mojang.renderpearl.api.textures.GpuTextureView;
//#endif
import gulliverblocks.client.LatticeRenderer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
//#if MC >= 26.3
import net.minecraft.client.renderer.chunk.ChunkSectionLayerGroup;
import net.minecraft.client.renderer.chunk.ChunkSectionsToRender;
import net.minecraft.client.renderer.feature.FeatureRenderDispatcher;
import net.minecraft.client.renderer.oit.OitRenderPassProvider;
import net.minecraft.client.renderer.oit.OitStage;
//#endif
import net.minecraft.client.renderer.state.level.LevelRenderState;
//#if MC >= 26.3
import org.joml.Vector4f;
import com.mojang.blaze3d.resource.GraphicsResourceAllocator;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import net.minecraft.client.renderer.state.level.CameraRenderState;
//#endif
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
//#if MC >= 26.3
import org.spongepowered.asm.mixin.injection.Redirect;
//#endif
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
//#if MC < 26.2
//$$ import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
//#endif

/**
 * Lattice meshes are drawn inside vanilla's terrain passes (DESIGN.md 14.2):
 * solid and cutout right after the world's opaque terrain, translucent right
 * after the world's translucent terrain (classic, or each OIT stage with
 * "improved transparency"), with the terrain samplers vanilla just bound;
 * lattice block entities are submitted with the world's. Before 26.3 the
 * terrain passes are drawn by MixinChunkSectionsToRenderLattice (D411).
 */
@Mixin(LevelRenderer.class)
public abstract class MixinLevelRendererLattice {
    @Shadow
    @Final
    private LevelRenderState levelRenderState;

    //#if MC >= 26.3
    @Shadow
    private GpuSampler chunkLayerSampler;
    //#endif

    /**
     * The lattice frame begins right before the main pass, with vanilla's
     * terrain matrix (a copy of the camera's view rotation, as {@code render}
     * hands it to {@code prepareChunkRenders}). Not at the head of
     * {@code prepareChunkRenders}: Sodium replaces that call, and the
     * lattice frame must begin with it or without it (D229).
     */
    //#if MC >= 26.3
    @Inject(method = "render", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/LevelRenderer;addMainPass(Lcom/mojang/blaze3d/framegraph/FrameGraphBuilder;Lnet/minecraft/client/renderer/feature/FeatureRenderDispatcher$PreparedFrame;Lcom/mojang/renderpearl/api/buffers/GpuBufferSlice;Lnet/minecraft/client/renderer/chunk/ChunkSectionsToRender;Z)V"))
    private void gb$latticeFrame(GraphicsResourceAllocator resourceAllocator, boolean renderOutline, CameraRenderState cameraState,
                                 GpuBufferSlice terrainFog, Vector4f fogColor, boolean shouldRenderSky, boolean consistentDepthRequired,
                                 CallbackInfo ci) {
        LatticeRenderer.beginFrame(levelRenderState.cameraRenderState.viewRotationMatrix);
    }
    //#elif MC >= 26.2 && (FABRIC || FORGE)
    //$$ @Inject(method = "render", at = @At(value = "INVOKE",
    //$$         target = "Lnet/minecraft/client/renderer/LevelRenderer;addMainPass(Lcom/mojang/blaze3d/framegraph/FrameGraphBuilder;Lnet/minecraft/client/renderer/feature/FeatureRenderDispatcher$PreparedFrame;Lcom/mojang/blaze3d/buffers/GpuBufferSlice;Lnet/minecraft/client/renderer/state/level/LevelRenderState;Lnet/minecraft/util/profiling/ProfilerFiller;Lnet/minecraft/client/renderer/chunk/ChunkSectionsToRender;)V"))
    //$$ private void gb$latticeFrame(CallbackInfo ci) {
    //$$     LatticeRenderer.beginFrame(levelRenderState.cameraRenderState.viewRotationMatrix);
    //$$ }
    //#elif MC >= 26.2
    //$$ @Inject(method = "render", at = @At(value = "INVOKE",
    //$$         // loader patch
    //$$         target = "Lnet/minecraft/client/renderer/LevelRenderer;addMainPass(Lcom/mojang/blaze3d/framegraph/FrameGraphBuilder;Lnet/minecraft/client/renderer/feature/FeatureRenderDispatcher$PreparedFrame;Lcom/mojang/blaze3d/buffers/GpuBufferSlice;Lnet/minecraft/client/renderer/state/level/LevelRenderState;Lnet/minecraft/util/profiling/ProfilerFiller;Lnet/minecraft/client/renderer/chunk/ChunkSectionsToRender;Lorg/joml/Matrix4fc;)V"))
    //$$ private void gb$latticeFrame(CallbackInfo ci) {
    //$$     LatticeRenderer.beginFrame(levelRenderState.cameraRenderState.viewRotationMatrix);
    //$$ }
    //#elif MC >= 26.1
    //$$ /** Before 26.2 the chunk draws are prepared while the level is extracted, with the view rotation as their matrix. */
    //$$ @Inject(method = "prepareChunkRenders", at = @At("HEAD"))
    //$$ private void gb$latticeFrame(org.joml.Matrix4fc modelViewMatrix, CallbackInfoReturnable<?> cir) {
    //$$     LatticeRenderer.beginFrame(modelViewMatrix);
    //$$ }
    //#else
    //$$ /** Before 26.1 the main pass prepares the chunk draws (with the view rotation and the camera) right before the opaque group. */
    //$$ @Inject(method = "prepareChunkRenders", at = @At("HEAD"))
    //$$ private void gb$latticeFrame(org.joml.Matrix4fc modelViewMatrix, double camX, double camY, double camZ, CallbackInfoReturnable<?> cir) {
    //$$     LatticeRenderer.beginFrame(modelViewMatrix);
    //$$ }
    //$$
    //$$ /** The main pass's culling frustum (the camera's render state has none before 26.1, D417). */
    //$$ @Inject(method = "addMainPass", at = @At("HEAD"))
    //$$ private void gb$latticeFrustum(com.mojang.blaze3d.framegraph.FrameGraphBuilder frameGraph, net.minecraft.client.renderer.culling.Frustum frustum,
    //$$                               org.joml.Matrix4f modelView, com.mojang.blaze3d.buffers.GpuBufferSlice terrainFog, boolean renderOutline,
    //$$                               LevelRenderState levelRenderState, net.minecraft.client.DeltaTracker deltaTracker,
    //$$                               net.minecraft.util.profiling.ProfilerFiller profiler, CallbackInfo ci) {
    //$$     LatticeRenderer.frameFrustum(frustum);
    //$$ }
    //#endif

    //#if MC >= 26.3
    @Inject(method = "executeSolid", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/chunk/ChunkSectionsToRender;renderGroup(Lnet/minecraft/client/renderer/chunk/ChunkSectionLayerGroup;Lcom/mojang/renderpearl/api/commands/RenderPass;Lcom/mojang/renderpearl/api/textures/GpuSampler;Lcom/mojang/renderpearl/api/textures/GpuTextureView;Z)V",
            shift = At.Shift.AFTER))
    private void gb$latticeSolid(ChunkSectionsToRender sections, FeatureRenderDispatcher.PreparedFrame frame, RenderPass renderPass,
                                 CallbackInfo ci) {
        LatticeRenderer.draw(ChunkSectionLayerGroup.OPAQUE, renderPass, chunkLayerSampler);
    }

    @Inject(method = "executeClassicTransparency", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/chunk/ChunkSectionsToRender;renderGroup(Lnet/minecraft/client/renderer/chunk/ChunkSectionLayerGroup;Lcom/mojang/renderpearl/api/commands/RenderPass;Lcom/mojang/renderpearl/api/textures/GpuSampler;Lcom/mojang/renderpearl/api/textures/GpuTextureView;Z)V",
            shift = At.Shift.AFTER))
    private void gb$latticeTranslucent(ChunkSectionsToRender sections, FeatureRenderDispatcher.PreparedFrame frame, RenderPass renderPass,
                                       CallbackInfo ci) {
        LatticeRenderer.draw(ChunkSectionLayerGroup.TRANSLUCENT, renderPass, chunkLayerSampler);
    }

    @Redirect(method = "executeOit", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/chunk/ChunkSectionsToRender;renderOit(Lcom/mojang/renderpearl/api/textures/GpuSampler;Lnet/minecraft/client/renderer/oit/OitStage;Lnet/minecraft/client/renderer/oit/OitRenderPassProvider$Parameters;Lcom/mojang/renderpearl/api/textures/GpuTextureView;Lcom/mojang/renderpearl/api/textures/GpuTextureView;)V"))
    private void gb$latticeOit(ChunkSectionsToRender sections, GpuSampler sampler, OitStage stage, OitRenderPassProvider.Parameters params,
                               GpuTextureView atlas, GpuTextureView lightmap) {
        sections.renderOit(sampler, stage, params, atlas, lightmap);
        LatticeRenderer.drawOit(sampler, stage, params, atlas, lightmap);
    }
    //#endif

    @Inject(method = "submitBlockEntities", at = @At("TAIL"))
    //#if MC >= 26.2
    private void gb$latticeBlockEntities(PoseStack poseStack, LevelRenderState levelRenderState, SubmitNodeCollector collector,
                                         CallbackInfo ci) {
    //#else
    //$$ private void gb$latticeBlockEntities(PoseStack poseStack, LevelRenderState levelRenderState, net.minecraft.client.renderer.SubmitNodeStorage collector,
    //$$                                      CallbackInfo ci) {
    //#endif
        LatticeRenderer.submitBlockEntities(poseStack, levelRenderState.cameraRenderState, collector);
    }
}
//#endif
