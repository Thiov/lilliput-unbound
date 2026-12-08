package gulliverblocks.mixin.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.textures.GpuSampler;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import gulliverblocks.client.LatticeRenderer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.chunk.ChunkSectionLayerGroup;
import net.minecraft.client.renderer.chunk.ChunkSectionsToRender;
import net.minecraft.client.renderer.feature.FeatureRenderDispatcher;
import net.minecraft.client.renderer.oit.OitRenderPassProvider;
import net.minecraft.client.renderer.oit.OitStage;
import net.minecraft.client.renderer.state.level.LevelRenderState;
import org.joml.Vector4f;
import com.mojang.blaze3d.resource.GraphicsResourceAllocator;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Lattice meshes are drawn inside vanilla's terrain passes (DESIGN.md 14.2):
 * solid and cutout right after the world's opaque terrain, translucent right
 * after the world's translucent terrain (classic, or each OIT stage with
 * "improved transparency"), with the terrain samplers vanilla just bound;
 * lattice block entities are submitted with the world's.
 */
@Mixin(LevelRenderer.class)
public abstract class MixinLevelRendererLattice {
    @Shadow
    @Final
    private LevelRenderState levelRenderState;

    @Shadow
    private GpuSampler chunkLayerSampler;

    /**
     * The lattice frame begins right before the main pass, with vanilla's
     * terrain matrix (a copy of the camera's view rotation, as {@code render}
     * hands it to {@code prepareChunkRenders}). Not at the head of
     * {@code prepareChunkRenders}: Sodium replaces that call, and the
     * lattice frame must begin with it or without it (D229).
     */
    @Inject(method = "render", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/LevelRenderer;addMainPass(Lcom/mojang/blaze3d/framegraph/FrameGraphBuilder;Lnet/minecraft/client/renderer/feature/FeatureRenderDispatcher$PreparedFrame;Lcom/mojang/renderpearl/api/buffers/GpuBufferSlice;Lnet/minecraft/client/renderer/chunk/ChunkSectionsToRender;Z)V"))
    private void gb$latticeFrame(GraphicsResourceAllocator resourceAllocator, boolean renderOutline, CameraRenderState cameraState,
                                 GpuBufferSlice terrainFog, Vector4f fogColor, boolean shouldRenderSky, boolean consistentDepthRequired,
                                 CallbackInfo ci) {
        LatticeRenderer.beginFrame(levelRenderState.cameraRenderState.viewRotationMatrix);
    }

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

    @Inject(method = "submitBlockEntities", at = @At("TAIL"))
    private void gb$latticeBlockEntities(PoseStack poseStack, LevelRenderState levelRenderState, SubmitNodeCollector collector,
                                         CallbackInfo ci) {
        LatticeRenderer.submitBlockEntities(poseStack, levelRenderState.cameraRenderState, collector);
    }
}
