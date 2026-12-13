//#if MC < 1.20.5
//$$ package gulliverblocks.mixin.client;
//$$
//$$ import gulliverblocks.block.LatticeMarkerBlock;
//$$ import net.minecraft.world.level.block.state.BlockState;
//$$ import net.minecraft.world.level.material.FluidState;
//$$ import net.minecraft.world.level.material.Fluids;
//$$ import org.spongepowered.asm.mixin.Mixin;
//$$ import org.spongepowered.asm.mixin.injection.At;
//$$ import org.spongepowered.asm.mixin.injection.Redirect;
//$$
//$$ /** {@code MixinSectionCompilerMarkers} before 1.20.5, where a chunk's sections are meshed by the dispatcher's rebuild task (D164). */
//$$ @Mixin(targets = "net.minecraft.client.renderer.chunk.ChunkRenderDispatcher$RenderChunk$RebuildTask")
//$$ public abstract class MixinChunkRebuildMarkersClassic {
//$$     @Redirect(method = "compile", at = @At(value = "INVOKE",
//$$             target = "Lnet/minecraft/world/level/block/state/BlockState;getFluidState()Lnet/minecraft/world/level/material/FluidState;"))
//$$     private FluidState gb$r3cNoMarkerFluid(BlockState state) {
//$$         return LatticeMarkerBlock.is(state) ? Fluids.EMPTY.defaultFluidState() : state.getFluidState();
//$$     }
//$$ }
//#endif
