//#if MC < 1.20.5
//$$ package gulliverblocks.client;
//$$
//$$ import com.mojang.blaze3d.vertex.BufferBuilder;
//$$ import com.mojang.blaze3d.vertex.DefaultVertexFormat;
//$$ import com.mojang.blaze3d.vertex.PoseStack;
//$$ import com.mojang.blaze3d.vertex.VertexFormat;
//$$ import com.mojang.blaze3d.vertex.VertexSorting;
//$$ import gulliverblocks.block.LatticeMarkerBlock;
//$$ import net.minecraft.client.Minecraft;
//$$ import net.minecraft.client.renderer.ChunkBufferBuilderPack;
//$$ import net.minecraft.client.renderer.ItemBlockRenderTypes;
//$$ import net.minecraft.client.renderer.RenderType;
//$$ import net.minecraft.client.renderer.block.BlockRenderDispatcher;
//$$ import net.minecraft.client.renderer.block.ModelBlockRenderer;
//$$ import net.minecraft.client.renderer.chunk.RenderChunkRegion;
//$$ import net.minecraft.core.BlockPos;
//$$ import net.minecraft.core.SectionPos;
//$$ import net.minecraft.util.RandomSource;
//$$ import net.minecraft.world.level.block.RenderShape;
//$$ import net.minecraft.world.level.block.entity.BlockEntity;
//$$ import net.minecraft.world.level.block.state.BlockState;
//$$ import net.minecraft.world.level.material.FluidState;
//$$ import org.jspecify.annotations.Nullable;
//$$
//$$ import java.util.ArrayList;
//$$ import java.util.IdentityHashMap;
//$$ import java.util.List;
//$$ import java.util.Map;
//$$
//$$ /**
//$$  * Meshes one lattice section before 1.20.5 (D473), where vanilla's section compiler is a private part of its chunk render
//$$  * dispatcher: the same loop (vanilla's {@code RebuildTask.compile}) over the lattice region, with vanilla's block and fluid
//$$  * renderers, one buffer per chunk layer and the translucent layer sorted from the camera.
//$$  */
//$$ public final class LatticeSectionMesherClassic {
//$$     /** What a section came out as: one built buffer per layer, and its block entities with a renderer. */
//$$     public static final class Results {
//$$         public final Map<RenderType, BufferBuilder.RenderedBuffer> renderedLayers = new IdentityHashMap<>();
//$$         public final List<BlockEntity> blockEntities = new ArrayList<>();
//$$
//$$         public void release() {
//$$             renderedLayers.values().forEach(BufferBuilder.RenderedBuffer::release);
//$$             renderedLayers.clear();
//$$         }
//$$     }
//$$
//$$     private final ChunkBufferBuilderPack buffers = new ChunkBufferBuilderPack();
//$$
//$$     /** Null for an empty section. */
//$$     public @Nullable Results compile(ClientLatticeLevel level, SectionPos pos, double camLevelX, double camLevelY, double camLevelZ) {
//$$         RenderChunkRegion region = LatticeRenderRegion.create(level, pos);
//$$         if (region == null) return null;
//$$         Minecraft mc = Minecraft.getInstance();
//$$         BlockRenderDispatcher renderer = mc.getBlockRenderer();
//$$         buffers.discardAll();
//$$         Results out = new Results();
//$$         Map<RenderType, BufferBuilder> begun = new IdentityHashMap<>();
//$$         PoseStack pose = new PoseStack();
//$$         RandomSource random = RandomSource.create();
//$$         BlockPos from = pos.origin();
//$$         ModelBlockRenderer.enableCaching();
//$$         try {
//$$             for (BlockPos p : BlockPos.betweenClosed(from, from.offset(15, 15, 15))) {
//$$                 BlockState state = region.getBlockState(p);
//$$                 if (state.isAir()) continue;
//$$                 if (state.hasBlockEntity()) {
//$$                     BlockEntity be = region.getBlockEntity(p);
//$$                     if (be != null && mc.getBlockEntityRenderDispatcher().getRenderer(be) != null) out.blockEntities.add(be);
//$$                 }
//$$                 // a marker's fluid is never drawn (D164)
//$$                 FluidState fluid = state.getFluidState();
//$$                 if (!fluid.isEmpty() && !LatticeMarkerBlock.is(state))
//$$                     renderer.renderLiquid(p, region, begin(begun, ItemBlockRenderTypes.getRenderLayer(fluid)), state, fluid);
//$$                 if (state.getRenderShape() == RenderShape.INVISIBLE) continue;
//$$                 pose.pushPose();
//$$                 pose.translate(p.getX() & 15, p.getY() & 15, p.getZ() & 15);
                //#if FORGE
//$$                 var model = renderer.getBlockModel(state);
//$$                 var data = model.getModelData(region, p, state, net.minecraftforge.client.model.data.ModelData.EMPTY);
//$$                 random.setSeed(state.getSeed(p));
//$$                 for (RenderType type : model.getRenderTypes(state, random, data))
//$$                     renderer.renderBatched(state, p, region, pose, begin(begun, type), true, random, data, type);
                //#else
//$$                 renderer.renderBatched(state, p, region, pose, begin(begun, ItemBlockRenderTypes.getChunkRenderType(state)), true, random);
                //#endif
//$$                 pose.popPose();
//$$             }
//$$             BufferBuilder translucent = begun.get(RenderType.translucent());
//$$             if (translucent != null && !translucent.isCurrentBatchEmpty())
//$$                 translucent.setQuadSorting(VertexSorting.byDistance((float) (camLevelX - from.getX()), (float) (camLevelY - from.getY()), (float) (camLevelZ - from.getZ())));
//$$         } finally {
//$$             ModelBlockRenderer.clearCache();
//$$             for (Map.Entry<RenderType, BufferBuilder> e : begun.entrySet()) {
//$$                 BufferBuilder.RenderedBuffer built = e.getValue().endOrDiscardIfEmpty();
//$$                 if (built != null) out.renderedLayers.put(e.getKey(), built);
//$$             }
//$$         }
//$$         return out;
//$$     }
//$$
//$$     private BufferBuilder begin(Map<RenderType, BufferBuilder> begun, RenderType type) {
//$$         return begun.computeIfAbsent(type, t -> {
//$$             BufferBuilder b = buffers.builder(t);
//$$             b.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.BLOCK);
//$$             return b;
//$$         });
//$$     }
//$$
//$$     /** Vanilla's renderers read models and options themselves: nothing is kept between sections. */
//$$     public void invalidate() {
//$$     }
//$$ }
//#endif
