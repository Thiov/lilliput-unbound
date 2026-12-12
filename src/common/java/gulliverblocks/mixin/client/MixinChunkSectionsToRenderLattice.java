//#if MC < 26.3 && MC >= 1.21.2
//$$ package gulliverblocks.mixin.client;
//$$
//#if MC >= 1.21.11
//$$ import com.mojang.blaze3d.textures.GpuSampler;
//#endif
//$$ import gulliverblocks.client.LatticeRenderer;
//$$ import net.minecraft.client.renderer.chunk.ChunkSectionLayerGroup;
//$$ import net.minecraft.client.renderer.chunk.ChunkSectionsToRender;
//$$ import org.spongepowered.asm.mixin.Mixin;
//$$ import org.spongepowered.asm.mixin.injection.At;
//$$ import org.spongepowered.asm.mixin.injection.Inject;
//$$ import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
//$$
//$$ /**
//$$  * Lattice meshes in vanilla's terrain passes before 26.3 (DESIGN.md 14.2, D411): a terrain group is drawn by
//$$  * {@code renderGroup}, which opens and closes its own pass; the lattice layers of the group follow in a pass of
//$$  * their own (opaque after the world's opaque terrain, translucent after its translucent terrain), into the
//$$  * group's target and with vanilla's sampler. There is no "improved transparency" before 26.3.
//$$  */
//$$ @Mixin(ChunkSectionsToRender.class)
//$$ public abstract class MixinChunkSectionsToRenderLattice {
//#if MC >= 1.21.11
//$$     @Inject(method = "renderGroup", at = @At("TAIL"))
//$$     private void gb$latticeGroup(ChunkSectionLayerGroup group, GpuSampler sampler, CallbackInfo ci) {
//$$         LatticeRenderer.draw(group, sampler);
//$$     }
//#else
//$$     @Inject(method = "renderGroup", at = @At("TAIL"))
//$$     private void gb$latticeGroup(ChunkSectionLayerGroup group, CallbackInfo ci) {
//$$         LatticeRenderer.draw(group);
//$$     }
//#endif
//$$ }
//#endif
