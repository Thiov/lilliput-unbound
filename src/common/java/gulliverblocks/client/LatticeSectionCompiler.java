//#if MC >= 1.20.5
package gulliverblocks.client;

import com.mojang.blaze3d.vertex.VertexSorting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SectionBufferBuilderPack;
import net.minecraft.client.renderer.chunk.SectionCompiler;
import net.minecraft.core.SectionPos;

/**
 * Meshes one lattice section (DESIGN.md 14.2) with vanilla's own section
 * compiler, so the block model renderer, the fluid renderer, models, tints,
 * AO and resource packs are vanilla's (R2 by construction). What differs is
 * only the region it reads: {@link LatticeRenderRegion}, the lattice level's
 * blocks with composed light and the world's tints. Positions come out in
 * lattice cells relative to the section origin; {@link LatticeRenderer}
 * places them with translate(origin) · scale(2^k).
 */
public final class LatticeSectionCompiler {
    private final SectionBufferBuilderPack buffers = new SectionBufferBuilderPack();
    private SectionCompiler compiler;
    private boolean ao, cutoutLeaves;

    public SectionCompiler.Results compile(ClientLatticeLevel level, SectionPos pos, double camLevelX, double camLevelY, double camLevelZ) {
        Minecraft mc = Minecraft.getInstance();
        boolean wantAo = mc.options.ambientOcclusion().get(), wantLeaves = mc.options.cutoutLeaves().get();
        if (compiler == null || ao != wantAo || cutoutLeaves != wantLeaves) {
            ao = wantAo;
            cutoutLeaves = wantLeaves;
            //#if MC >= 26.2
            compiler = new SectionCompiler(ao, cutoutLeaves, mc.getModelManager().getBlockStateModelSet(),
                    mc.getModelManager().getFluidStateModelSet(), mc.getBlockColors());
            //#elif MC >= 26.1
            //$$ compiler = new SectionCompiler(ao, cutoutLeaves, mc.getModelManager().getBlockStateModelSet(),
            //$$         mc.getModelManager().getFluidStateModelSet(), mc.getBlockColors(), mc.getBlockEntityRenderDispatcher());
            //#else
            //$$ // before 26.1 the block renderer reads both options itself
            //$$ compiler = new SectionCompiler(mc.getBlockRenderer(), mc.getBlockEntityRenderDispatcher());
            //#endif
        }
        buffers.clearAll();
        // Translucent quads are sorted back to front from the camera, in the section's own cells.
        VertexSorting sorting = VertexSorting.byDistance((float) (camLevelX - pos.minBlockX()), (float) (camLevelY - pos.minBlockY()),
                (float) (camLevelZ - pos.minBlockZ()));
        //#if MC >= 1.21.2
        return compiler.compile(pos, LatticeRenderRegion.create(level, pos), sorting, buffers);
        //#else
        //$$ // before 1.21.2 vanilla's region of an empty section is null: nothing to mesh
        //$$ net.minecraft.client.renderer.chunk.RenderChunkRegion region = LatticeRenderRegion.create(level, pos);
        //$$ return region == null ? null : compiler.compile(pos, region, sorting, buffers);
        //#endif
    }

    /** Models or options changed (resource reload): build a new vanilla compiler next time. */
    public void invalidate() {
        compiler = null;
    }
}
//#endif
