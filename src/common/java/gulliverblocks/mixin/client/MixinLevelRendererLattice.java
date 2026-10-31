package gulliverblocks.mixin.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.renderpearl.api.commands.RenderPass;
import gulliverblocks.client.LatticeRenderer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.chunk.ChunkSectionLayerGroup;
import net.minecraft.client.renderer.chunk.ChunkSectionsToRender;
import net.minecraft.client.renderer.feature.FeatureRenderDispatcher;
import net.minecraft.client.renderer.state.level.LevelRenderState;
import org.joml.Matrix4fc;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Lattice meshes are drawn inside vanilla's terrain passes (DESIGN.md 14.2):
 * solid and cutout right after the world's opaque terrain, translucent right
 * after the world's translucent terrain, with the terrain samplers vanilla
 * just bound; lattice block entities are submitted with the world's.
 */
@Mixin(LevelRenderer.class)
public abstract class MixinLevelRendererLattice {
    @Inject(method = "prepareChunkRenders", at = @At("HEAD"))
    private void gb$latticeFrame(Matrix4fc modelViewMatrix, boolean respectTranslucentOrder,
                                 CallbackInfoReturnable<ChunkSectionsToRender> cir) {
        LatticeRenderer.beginFrame(modelViewMatrix);
    }

    @Inject(method = "prepareChunkRendersIndirect", at = @At("HEAD"))
    private void gb$latticeFrameIndirect(Matrix4fc modelViewMatrix, boolean respectTranslucentOrder,
                                         CallbackInfoReturnable<ChunkSectionsToRender> cir) {
        LatticeRenderer.beginFrame(modelViewMatrix);
    }

    @Inject(method = "executeSolid", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/chunk/ChunkSectionsToRender;renderGroup(Lnet/minecraft/client/renderer/chunk/ChunkSectionLayerGroup;Lcom/mojang/renderpearl/api/commands/RenderPass;Lcom/mojang/renderpearl/api/textures/GpuSampler;Lcom/mojang/renderpearl/api/textures/GpuTextureView;Z)V",
            shift = At.Shift.AFTER))
    private void gb$latticeSolid(ChunkSectionsToRender sections, FeatureRenderDispatcher.PreparedFrame frame, RenderPass renderPass,
                                 CallbackInfo ci) {
        LatticeRenderer.draw(ChunkSectionLayerGroup.OPAQUE, renderPass);
    }

    @Inject(method = "executeClassicTransparency", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/chunk/ChunkSectionsToRender;renderGroup(Lnet/minecraft/client/renderer/chunk/ChunkSectionLayerGroup;Lcom/mojang/renderpearl/api/commands/RenderPass;Lcom/mojang/renderpearl/api/textures/GpuSampler;Lcom/mojang/renderpearl/api/textures/GpuTextureView;Z)V",
            shift = At.Shift.AFTER))
    private void gb$latticeTranslucent(ChunkSectionsToRender sections, FeatureRenderDispatcher.PreparedFrame frame, RenderPass renderPass,
                                       CallbackInfo ci) {
        LatticeRenderer.draw(ChunkSectionLayerGroup.TRANSLUCENT, renderPass);
    }

    @Inject(method = "submitBlockEntities", at = @At("TAIL"))
    private void gb$latticeBlockEntities(PoseStack poseStack, LevelRenderState levelRenderState, SubmitNodeCollector collector,
                                         CallbackInfo ci) {
        LatticeRenderer.submitBlockEntities(poseStack, levelRenderState.cameraRenderState, collector);
    }
}
