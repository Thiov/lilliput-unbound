//#if MC >= 1.21.2
package gulliverblocks.client;

import com.mojang.renderpearl.api.pipeline.BlendFunction;
//#if MC >= 26.1
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
//#endif
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import gulliverblocks.GulliverBlocks;
//#if MC >= 26.3
import net.minecraft.client.renderer.BindGroupLayouts;
//#endif
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
//#if MC >= 26.3
import net.minecraft.client.renderer.oit.OitPipelineSet;
//#endif

import java.util.EnumMap;
import java.util.Map;

/**
 * The terrain pipelines for lattice meshes (D61): vanilla's solid, cutout
 * and translucent terrain pipelines (same snippet, defines and blending)
 * with one change, the vertex shader {@code lilliput_unbound:core/lattice_terrain},
 * which multiplies the section-relative position by the lattice scale
 * before fog and projection (the scale travels in the ChunkSection UBO's
 * visibility slot; lattice sections are drawn fully visible). Fog distances
 * are therefore world distances, so 1/8 content fogs exactly like normal
 * content at the same spot; textures, alpha cutout, blending, the lightmap
 * and the fragment shader are vanilla's.
 */
public final class LatticePipelines {
    private static final Map<ChunkSectionLayer, RenderPipeline> PIPELINES = new EnumMap<>(ChunkSectionLayer.class);

    //#if MC >= 26.3
    private static OitPipelineSet oit;
    //#endif

    private LatticePipelines() {}

    //#if MC >= 26.3
    /**
     * The translucent lattice pipelines for "improved transparency" (OIT):
     * vanilla's OIT terrain set with the lattice vertex shader.
     */
    public static OitPipelineSet oit() {
        if (oit == null) {
            oit = OitPipelineSet.builder("lilliput_unbound_lattice_terrain", RenderPipeline.builder(RenderPipelines.GENERIC_BLOCKS_SNIPPET)
                            .withVertexShader(GulliverBlocks.id("core/lattice_terrain"))
                            .withFragmentShader("core/terrain")
                            .withBindGroupLayout(BindGroupLayouts.CHUNK_SECTION)
                            .withBindGroupLayout(BindGroupLayouts.TERRAIN_INFO)
                            .withShaderDefine("ALPHA_CUTOUT", 0.1F))
                    .withAccumulateModifier(accumulate -> accumulate.withBindGroupLayout(BindGroupLayouts.SAMPLER2))
                    .build();
        }
        return oit;
    }
    //#endif

    public static RenderPipeline of(ChunkSectionLayer layer) {
        return PIPELINES.computeIfAbsent(layer, LatticePipelines::build);
    }

    private static RenderPipeline build(ChunkSectionLayer layer) {
        RenderPipeline.Builder b = RenderPipeline.builder(RenderPipelines.TERRAIN_SNIPPET)
                .withLocation(GulliverBlocks.id("pipeline/lattice_" + layer.name().toLowerCase(java.util.Locale.ROOT)))
                .withVertexShader(GulliverBlocks.id("core/lattice_terrain"));
        //#if MC >= 26.1
        return switch (layer) {
            case SOLID -> b.withColorTargetState(ColorTargetState.DEFAULT).build();
            case CUTOUT -> b.withShaderDefine("ALPHA_CUTOUT", 0.5F).withColorTargetState(ColorTargetState.DEFAULT).build();
            //#if MC >= 26.2
            case TRANSLUCENT -> b.withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT)).withShaderDefine("ALPHA_CUTOUT", 0.1F).build();
            //#else
            //$$ case TRANSLUCENT -> b.withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT)).withShaderDefine("ALPHA_CUTOUT", 0.01F).build(); // vanilla's before 26.2
            //#endif
        };
        //#elif MC >= 1.21.11
        //$$ // before 26.1: blending is the pipeline's own, and tripwire has a layer (and a group) of its own (vanilla's pipelines)
        //$$ return switch (layer) {
        //$$     case SOLID -> b.build();
        //$$     case CUTOUT -> b.withShaderDefine("ALPHA_CUTOUT", 0.5F).build();
        //$$     case TRANSLUCENT -> b.withBlend(BlendFunction.TRANSLUCENT).withShaderDefine("ALPHA_CUTOUT", 0.01F).build();
        //$$     case TRIPWIRE -> b.withShaderDefine("ALPHA_CUTOUT", 0.1F).withBlend(BlendFunction.TRANSLUCENT).build();
        //$$ };
        //#else
        //$$ // 1.21.10: mipped and unmipped cutout are layers of their own, translucent cuts nothing (vanilla's pipelines, D419)
        //$$ return switch (layer) {
        //$$     case SOLID -> b.build();
        //$$     case CUTOUT_MIPPED -> b.withShaderDefine("ALPHA_CUTOUT", 0.5F).build();
        //$$     case CUTOUT -> b.withShaderDefine("ALPHA_CUTOUT", 0.1F).build();
        //$$     case TRANSLUCENT -> b.withBlend(BlendFunction.TRANSLUCENT).build();
        //$$     case TRIPWIRE -> b.withShaderDefine("ALPHA_CUTOUT", 0.1F).withBlend(BlendFunction.TRANSLUCENT).build();
        //$$ };
        //#endif
    }
}
//#endif
