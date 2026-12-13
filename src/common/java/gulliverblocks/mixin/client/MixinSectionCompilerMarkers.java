//#if MC >= 1.20.5
package gulliverblocks.mixin.client;

import gulliverblocks.block.LatticeMarkerBlock;
import net.minecraft.client.renderer.chunk.SectionCompiler;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Markers are never drawn (DESIGN.md 14.2), and that includes the fluid
 * they present (D164): a cover of a 2x water source would otherwise be
 * meshed as normal-size water blocks on top of the one big water block the
 * lattice draws, and a split cell as a full block of its children's fluid.
 * Neighbouring fluid still sees the marker's fluid (face culling, heights).
 */
@Mixin(SectionCompiler.class)
public abstract class MixinSectionCompilerMarkers {
    //#if NEOFORGE
    // loader patch: NeoForge's own overload (the vanilla one only delegates to it)
    @Redirect(method = "compile(Lnet/minecraft/core/SectionPos;Lnet/minecraft/client/renderer/chunk/RenderSectionRegion;Lcom/mojang/blaze3d/vertex/VertexSorting;Lnet/minecraft/client/renderer/SectionBufferBuilderPack;Ljava/util/List;)Lnet/minecraft/client/renderer/chunk/SectionCompiler$Results;", at = @At(value = "INVOKE",
    //#else
    //$$ @Redirect(method = "compile", at = @At(value = "INVOKE",
    //#endif
            target = "Lnet/minecraft/world/level/block/state/BlockState;getFluidState()Lnet/minecraft/world/level/material/FluidState;"))
    private FluidState gb$r3cNoMarkerFluid(BlockState state) {
        return LatticeMarkerBlock.is(state) ? Fluids.EMPTY.defaultFluidState() : state.getFluidState();
    }
}
//#endif
