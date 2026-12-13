//#if MC >= 1.21.2
package gulliverblocks.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.pipeline.IndexType;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.textures.FilterMode;
//#if MC >= 1.21.11
import com.mojang.renderpearl.api.textures.GpuSampler;
//#endif
import com.mojang.renderpearl.api.textures.GpuTextureView;
import gulliverblocks.GulliverBlocks;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongLinkedOpenHashSet;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
//#if MC >= 26.3
import net.minecraft.client.renderer.DynamicGpuData;
import net.minecraft.client.renderer.DynamicGpuDataStorageMapped;
//#else
//$$ import net.minecraft.client.renderer.DynamicUniformStorage;
//$$ import net.minecraft.client.renderer.DynamicUniforms;
//#endif
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderDispatcher;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
import net.minecraft.client.renderer.chunk.ChunkSectionLayerGroup;
import net.minecraft.client.renderer.chunk.SectionCompiler;
import net.minecraft.client.renderer.culling.Frustum;
//#if MC >= 26.3
import net.minecraft.client.renderer.oit.OitRenderPassProvider;
import net.minecraft.client.renderer.oit.OitStage;
//#endif
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.jspecify.annotations.Nullable;

import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/**
 * Meshes and draws the client lattice levels (DESIGN.md 14.2). Dirty
 * sections are re-meshed on the client thread by {@link LatticeSectionCompiler}
 * (a budget per tick), uploaded into their own vertex buffers, and drawn in
 * vanilla's terrain passes (solid and cutout after the world's opaque
 * terrain, translucent after the world's translucent terrain) with the
 * lattice pipelines and a model matrix translate(origin) · scale(2^k) per
 * lattice level. Block entities of drawn sections are submitted with the
 * same pose, so their vanilla renderers draw them at their scale.
 */
public final class LatticeRenderer {
    /** Sections re-meshed per client tick. */
    static final int COMPILES_PER_TICK = 16;

    private static final Map<ClientLatticeLevel, Long2ObjectOpenHashMap<Mesh>> MESHES = new IdentityHashMap<>();
    private static final Map<ClientLatticeLevel, LongLinkedOpenHashSet> DIRTY = new IdentityHashMap<>();
    /** Lattice section of the camera when each level's translucent quads were last sorted. */
    private static final Map<ClientLatticeLevel, Long> SORTED_AT = new IdentityHashMap<>();
    private static @Nullable LatticeSectionCompiler compiler;
    //#if MC >= 26.3
    private static @Nullable DynamicGpuDataStorageMapped<DynamicGpuData.ChunkSectionInfo> sectionInfos;
    //#elif MC >= 1.21.11
    //$$ private static @Nullable DynamicUniformStorage<DynamicUniforms.ChunkSectionInfo> sectionInfos;
    //#endif
    //#if MC < 26.3
    //$$ /** The section uniforms written before the pass opens, in drawing order (D411). */
    //$$ private static final java.util.ArrayDeque<GpuBufferSlice> PREPARED = new java.util.ArrayDeque<>();
    //#endif
    private static Matrix4f modelView = new Matrix4f();
    /** Set when drawing failed once (logged); lattice content then stays invisible instead of crashing every frame. */
    private static boolean drawingOff;
    /** The frame's camera (position and culling frustum), from the block-entity submission that precedes the terrain passes. */
    private static @Nullable CameraRenderState frameCamera;
    //#if MC < 26.1
    //$$ /** Before 26.1 the camera's render state has no frustum: the main pass's own (MixinLevelRendererLattice, D417). */
    //$$ private static @Nullable Frustum frameFrustum;
    //$$
    //$$ public static void frameFrustum(@Nullable Frustum frustum) {
    //$$     frameFrustum = frustum;
    //$$ }
    //#endif
    /** Frames drawn and sections drawn in the last frame (self-test, debug). */
    static int sectionsDrawn;

    private LatticeRenderer() {}

    private record LayerMesh(GpuBuffer vertices, @Nullable GpuBuffer indices, IndexType indexType, int indexCount) {
        void close() {
            vertices.close();
            if (indices != null) indices.close();
        }
    }

    private static final class Mesh {
        final EnumMap<ChunkSectionLayer, LayerMesh> layers = new EnumMap<>(ChunkSectionLayer.class);
        final List<BlockEntity> blockEntities = new ArrayList<>();

        void close() {
            layers.values().forEach(LayerMesh::close);
            layers.clear();
        }
    }

    // ------------------------------------------------------------------ dirt

    static void blockChanged(ClientLatticeLevel level, BlockPos pos) {
        int sx = SectionPos.blockToSectionCoord(pos.getX()), sy = SectionPos.blockToSectionCoord(pos.getY()),
                sz = SectionPos.blockToSectionCoord(pos.getZ());
        // Neighbouring sections too when the block is on a section edge (their culling and AO change).
        int x0 = (pos.getX() & 15) == 0 ? sx - 1 : sx, x1 = (pos.getX() & 15) == 15 ? sx + 1 : sx;
        int y0 = (pos.getY() & 15) == 0 ? sy - 1 : sy, y1 = (pos.getY() & 15) == 15 ? sy + 1 : sy;
        int z0 = (pos.getZ() & 15) == 0 ? sz - 1 : sz, z1 = (pos.getZ() & 15) == 15 ? sz + 1 : sz;
        sectionsDirty(level, x0, y0, z0, x1, y1, z1);
    }

    static void sectionsDirty(ClientLatticeLevel level, int x0, int y0, int z0, int x1, int y1, int z1) {
        LongLinkedOpenHashSet set = DIRTY.computeIfAbsent(level, l -> new LongLinkedOpenHashSet());
        int minY = level.getMinSectionY(), maxY = level.getMaxSectionY();
        for (int x = x0; x <= x1; x++)
            for (int z = z0; z <= z1; z++)
                for (int y = Math.max(y0, minY); y <= Math.min(y1, maxY); y++) set.add(SectionPos.asLong(x, y, z));
    }

    /** A lattice section's light changed (MixinClientChunkCacheLattice): its mesh carries that light, as in vanilla. */
    public static void lightChanged(ClientLatticeLevel level, SectionPos pos) {
        sectionsDirty(level, pos.x(), pos.y(), pos.z(), pos.x(), pos.y(), pos.z());
    }

    /**
     * A world section's light changed: lattice sections over it are drawn with
     * that light too (composed, 14.3), so they are meshed again; one lattice
     * cell of margin for smooth lighting at the edges.
     */
    public static void worldLightChanged(SectionPos pos) {
        if (MESHES.isEmpty()) return;
        double x0 = pos.minBlockX(), y0 = pos.minBlockY(), z0 = pos.minBlockZ();
        for (Map.Entry<ClientLatticeLevel, Long2ObjectOpenHashMap<Mesh>> e : MESHES.entrySet()) {
            Long2ObjectOpenHashMap<Mesh> meshes = e.getValue();
            if (meshes.isEmpty()) continue;
            LatticeTransform t = e.getKey().transform();
            int sx0 = ((int) Math.floor(t.toLevelX(x0)) - 1) >> 4, sx1 = ((int) Math.ceil(t.toLevelX(x0 + 16))) >> 4;
            int sy0 = ((int) Math.floor(t.toLevelY(y0)) - 1) >> 4, sy1 = ((int) Math.ceil(t.toLevelY(y0 + 16))) >> 4;
            int sz0 = ((int) Math.floor(t.toLevelZ(z0)) - 1) >> 4, sz1 = ((int) Math.ceil(t.toLevelZ(z0 + 16))) >> 4;
            long range = (long) (sx1 - sx0 + 1) * (sy1 - sy0 + 1) * (sz1 - sz0 + 1);
            LongLinkedOpenHashSet dirty = null;
            if (range <= meshes.size()) {
                for (int x = sx0; x <= sx1; x++)
                    for (int y = sy0; y <= sy1; y++)
                        for (int z = sz0; z <= sz1; z++) {
                            long node = SectionPos.asLong(x, y, z);
                            if (!meshes.containsKey(node)) continue;
                            if (dirty == null) dirty = DIRTY.computeIfAbsent(e.getKey(), l -> new LongLinkedOpenHashSet());
                            dirty.add(node);
                        }
            } else {
                for (long node : meshes.keySet()) {
                    int x = SectionPos.x(node), y = SectionPos.y(node), z = SectionPos.z(node);
                    if (x < sx0 || x > sx1 || y < sy0 || y > sy1 || z < sz0 || z > sz1) continue;
                    if (dirty == null) dirty = DIRTY.computeIfAbsent(e.getKey(), l -> new LongLinkedOpenHashSet());
                    dirty.add(node);
                }
            }
        }
    }

    static void dropChunk(ClientLatticeLevel level, int cx, int cz) {
        Long2ObjectOpenHashMap<Mesh> meshes = MESHES.get(level);
        if (meshes == null) return;
        for (int y = level.getMinSectionY(); y <= level.getMaxSectionY(); y++) {
            Mesh m = meshes.remove(SectionPos.asLong(cx, y, cz));
            if (m != null) m.close();
        }
    }

    static void dropLevel(ClientLatticeLevel level) {
        Long2ObjectOpenHashMap<Mesh> meshes = MESHES.remove(level);
        if (meshes != null) meshes.values().forEach(Mesh::close);
        DIRTY.remove(level);
        SORTED_AT.remove(level);
    }

    static void clear() {
        for (Long2ObjectOpenHashMap<Mesh> meshes : MESHES.values()) meshes.values().forEach(Mesh::close);
        MESHES.clear();
        DIRTY.clear();
        SORTED_AT.clear();
        if (compiler != null) compiler.invalidate();
    }

    // ------------------------------------------------------------------ meshing

    /**
     * Translucent quads are sorted from the camera when a section is meshed;
     * when the camera enters another lattice section, sections with
     * translucent quads are meshed again (sorted from the new position).
     */
    private static void resortTranslucent(Vec3 camera) {
        for (Map.Entry<ClientLatticeLevel, Long2ObjectOpenHashMap<Mesh>> e : MESHES.entrySet()) {
            ClientLatticeLevel level = e.getKey();
            LatticeTransform t = level.transform();
            long here = SectionPos.asLong((int) Math.floor(t.toLevelX(camera.x)) >> 4, (int) Math.floor(t.toLevelY(camera.y)) >> 4,
                    (int) Math.floor(t.toLevelZ(camera.z)) >> 4);
            Long before = SORTED_AT.put(level, here);
            if (before == null || before == here) continue;
            for (var me : e.getValue().long2ObjectEntrySet()) {
                if (me.getValue().layers.containsKey(ChunkSectionLayer.TRANSLUCENT))
                    DIRTY.computeIfAbsent(level, l -> new LongLinkedOpenHashSet()).add(me.getLongKey());
            }
        }
    }

    /**
     * Re-meshes up to {@link #COMPILES_PER_TICK} dirty sections (client thread).
     * Empty sections, band sections and sections of chunks not received cost
     * nothing against the budget: a fresh 1/8 chunk column marks 3 x 192 x 3
     * sections, almost all of them empty.
     */
    static void compileDirty(Vec3 camera) {
        resortTranslucent(camera);
        if (DIRTY.isEmpty()) return;
        if (compiler == null) compiler = new LatticeSectionCompiler();
        int budget = COMPILES_PER_TICK;
        for (var it = DIRTY.entrySet().iterator(); it.hasNext() && budget > 0; ) {
            var e = it.next();
            ClientLatticeLevel level = e.getKey();
            LongLinkedOpenHashSet set = e.getValue();
            LatticeTransform t = level.transform();
            double cx = t.toLevelX(camera.x), cy = t.toLevelY(camera.y), cz = t.toLevelZ(camera.z);
            while (!set.isEmpty() && budget > 0) {
                long node = set.removeFirstLong();
                if (compileOne(level, SectionPos.of(node), cx, cy, cz)) budget--;
            }
            if (set.isEmpty()) it.remove();
        }
    }

    /** Meshes one section; false when there was nothing to mesh (no compiler run). */
    private static boolean compileOne(ClientLatticeLevel level, SectionPos pos, double cx, double cy, double cz) {
        Long2ObjectOpenHashMap<Mesh> meshes = MESHES.computeIfAbsent(level, l -> new Long2ObjectOpenHashMap<>());
        Mesh old = meshes.remove(pos.asLong());
        if (old != null) old.close();
        if (level.isBandChunk(pos.x(), pos.z())) return false; // bands are read for culling and AO, drawn by their own tile
        if (level.getChunkSource().getChunk(pos.x(), pos.z(), false) == null) return false;
        if (level.getChunk(pos.x(), pos.z()).getSection(level.getSectionIndexFromSectionY(pos.y())).hasOnlyAir()) return false;
        SectionCompiler.Results results;
        try {
            results = compiler.compile(level, pos, cx, cy, cz);
        } catch (RuntimeException ex) {
            GulliverBlocks.LOGGER.warn("Couldn't mesh lattice section {} of lattice {}: {}", pos, level.key(), ex.toString());
            return true;
        }
        Mesh mesh = new Mesh();
        try {
            for (Map.Entry<ChunkSectionLayer, MeshData> le : results.renderedLayers.entrySet()) {
                LayerMesh lm = upload(le.getKey(), le.getValue());
                if (lm != null) mesh.layers.put(le.getKey(), lm);
            }
            mesh.blockEntities.addAll(results.blockEntities);
        } catch (RuntimeException ex) {
            GulliverBlocks.LOGGER.warn("Couldn't upload lattice section {} of lattice {}: {}", pos, level.key(), ex.toString());
            mesh.close();
            return true;
        } finally {
            results.release();
        }
        if (!mesh.layers.isEmpty() || !mesh.blockEntities.isEmpty()) meshes.put(pos.asLong(), mesh);
        return true;
    }

    private static @Nullable LayerMesh upload(ChunkSectionLayer layer, MeshData data) {
        MeshData.DrawState state = data.drawState();
        if (state.indexCount() == 0) return null;
        String label = "Lilliput Unbound lattice " + layer.label();
        GpuBuffer vertices = RenderSystem.getDevice().createBuffer(() -> label + " vertices", GpuBuffer.USAGE_VERTEX, data.vertexBuffer());
        ByteBuffer sorted = data.indexBuffer();
        GpuBuffer indices = sorted == null ? null
                : RenderSystem.getDevice().createBuffer(() -> label + " indices", GpuBuffer.USAGE_INDEX, sorted);
        return new LayerMesh(vertices, indices, state.indexType(), state.indexCount());
    }

    // ------------------------------------------------------------------ drawing

    /** The frame's terrain model-view matrix and a fresh frame for the section UBOs (MixinLevelRendererLattice). */
    public static void beginFrame(Matrix4fc terrainModelView) {
        modelView = new Matrix4f(terrainModelView);
        frameCamera = null;
        //#if MC >= 1.21.11
        if (sectionInfos != null) sectionInfos.endFrame();
        //#endif
        sectionsDrawn = 0;
    }

    /**
     * Draws every lattice section's layers of {@code group} into vanilla's
     * terrain pass (MixinLevelRendererLattice). A failure (a lattice pipeline
     * that doesn't compile on this driver, say) is logged once and turns
     * lattice drawing off for the session instead of crashing the game.
     */
    //#if MC >= 26.3
    public static void draw(ChunkSectionLayerGroup group, RenderPass pass, GpuSampler sampler) {
        if (MESHES.isEmpty() || drawingOff) return;
        try {
            // Bind the atlas and lightmap the way vanilla's renderGroup does: a renderer that replaces
            // vanilla's terrain drawing (Sodium) leaves other bindings on the pass (D229).
            Minecraft mc = Minecraft.getInstance();
            if (sampler != null) {
                pass.setUniform("Sampler0", mc.getTextureManager().getTexture(TextureAtlas.LOCATION_BLOCKS).getTextureView(), sampler);
                pass.setUniform("Sampler2", mc.gameRenderer.lightmap(), RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR));
            }
            drawLayers(group, pass);
        } catch (RuntimeException ex) {
            drawingOff = true;
            GulliverBlocks.LOGGER.error("Lattice drawing failed and is off for this session", ex);
        }
    }
    //#else
    //$$ /**
    //$$  * Before 26.3 (D411): vanilla's {@code ChunkSectionsToRender.renderGroup} opens and closes its own pass, so the
    //$$  * lattice layers of {@code group} are drawn in a pass of their own right after it, into the same target, with
    //$$  * the bindings vanilla's pass had (MixinChunkSectionsToRenderLattice).
    //$$  */
    //#if MC >= 1.21.11
    //$$ public static void draw(ChunkSectionLayerGroup group, GpuSampler sampler) {
    //#else
    //$$ /** 1.21.10: the group has no sampler of its own; each layer binds its atlas view (D419). */
    //$$ public static void draw(ChunkSectionLayerGroup group) {
    //#endif
    //$$     if (MESHES.isEmpty() || drawingOff) return;
    //$$     com.mojang.blaze3d.pipeline.RenderTarget target = group.outputTarget();
    //$$     Minecraft mc = Minecraft.getInstance();
    //$$     // 26.1 maps no buffer while a pass is open: the section uniforms (and the quad index buffer's size) first
    //$$     PREPARED.clear();
    //$$     try {
    //$$         drawLayers(group, null);
    //$$     } catch (RuntimeException ex) {
    //$$         drawingOff = true;
    //$$         GulliverBlocks.LOGGER.error("Lattice drawing failed and is off for this session", ex);
    //$$         return;
    //$$     }
    //$$     try (RenderPass pass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(() -> "Lilliput Unbound lattice " + group.label(),
    //#if MC >= 26.2
    //$$             target.getColorTextureView(), java.util.Optional.empty(), target.getDepthTextureView(), java.util.OptionalDouble.empty())) {
    //#else
    //$$             target.getColorTextureView(), java.util.OptionalInt.empty(), target.getDepthTextureView(), java.util.OptionalDouble.empty())) {
    //#endif
    //$$         RenderSystem.bindDefaultUniforms(pass);
    //#if MC >= 1.21.11
    //$$         pass.bindTexture("Sampler0", mc.getTextureManager().getTexture(TextureAtlas.LOCATION_BLOCKS).getTextureView(), sampler);
    //$$         pass.bindTexture("Sampler2", mc.gameRenderer.lightmap(), RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR));
    //#else
    //$$         pass.bindSampler("Sampler2", mc.gameRenderer.lightTexture().getTextureView());
    //#endif
    //$$         drawLayers(group, pass);
    //$$     } catch (RuntimeException ex) {
    //$$         drawingOff = true;
    //$$         GulliverBlocks.LOGGER.error("Lattice drawing failed and is off for this session", ex);
    //$$     }
    //$$ }
    //#endif

    /**
     * The translucent lattice layer in one stage of "improved transparency"
     * (OIT), in its own pass of that stage right after the world's
     * translucent terrain (MixinLevelRendererLattice).
     */
    //#if MC >= 26.3
    public static void drawOit(GpuSampler sampler, OitStage stage, OitRenderPassProvider.Parameters params, GpuTextureView atlas,
                               GpuTextureView lightmap) {
        if (MESHES.isEmpty() || drawingOff) return;
        try (RenderPass pass = OitRenderPassProvider.createRenderPass(stage, () -> "Lilliput Unbound lattice terrain", params)) {
            pass.setUniform("Sampler0", atlas, sampler);
            pass.setUniform("Sampler2", lightmap, RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR));
            drawLayers(ChunkSectionLayerGroup.TRANSLUCENT, pass, layer -> LatticePipelines.oit().getPipeline(stage));
        } catch (RuntimeException ex) {
            drawingOff = true;
            GulliverBlocks.LOGGER.error("Lattice drawing (improved transparency) failed and is off for this session", ex);
        }
    }
    //#endif

    private static void drawLayers(ChunkSectionLayerGroup group, RenderPass pass) {
        drawLayers(group, pass, LatticePipelines::of);
    }

    private static void drawLayers(ChunkSectionLayerGroup group, RenderPass pass,
                                   java.util.function.Function<ChunkSectionLayer, com.mojang.renderpearl.api.pipeline.RenderPipeline> pipelines) {
        Minecraft mc = Minecraft.getInstance();
        CameraRenderState frame = frameCamera;
        Vec3 cam = frame != null ? frame.pos : mc.gameRenderer.mainCamera().position();
        //#if MC >= 26.1
        Frustum frustum = frame != null ? frame.cullFrustum : null;
        //#else
        //$$ Frustum frustum = frameFrustum;
        //#endif
        BlockPos camBlock = BlockPos.containing(cam);
        GpuTextureView atlas = mc.getTextureManager().getTexture(TextureAtlas.LOCATION_BLOCKS).getTextureView();
        //#if MC >= 1.21.11
        if (sectionInfos == null) {
            //#if MC >= 26.3
            sectionInfos = new DynamicGpuDataStorageMapped<>("Lilliput Unbound lattice sections", DynamicGpuData.CHUNK_SECTION_UBO_SIZE,
                    GpuBuffer.USAGE_UNIFORM, 8);
            //#else
            //$$ sectionInfos = new DynamicUniformStorage<>("Lilliput Unbound lattice sections", DynamicUniforms.CHUNK_SECTION_UBO_SIZE, 8);
            //#endif
        }
        //#endif
        RenderSystem.AutoStorageIndexBuffer quads = RenderSystem.getSequentialBuffer(PrimitiveTopology.QUADS);
        for (Map.Entry<ClientLatticeLevel, Long2ObjectOpenHashMap<Mesh>> e : MESHES.entrySet()) {
            Long2ObjectOpenHashMap<Mesh> meshes = e.getValue();
            if (meshes.isEmpty()) continue;
            LatticeTransform t = e.getKey().transform();
            LatticeTransform.Camera c = t.camera(cam.x, cam.y, cam.z);
            Matrix4f mv = new Matrix4f(modelView).translate(c.rx(), c.ry(), c.rz());
            //#if MC >= 26.3
            pass.setUniform("TerrainUniform", RenderSystem.getDynamicUniforms().writeTerrainTransform(mv, atlas.getWidth(0), atlas.getHeight(0)));
            //#else
            //$$ // the section UBO carries the model-view: the lattice scale goes into it, the shader reads it back (D411)
            //$$ mv.scale((float) t.scale());
            //#endif
            for (ChunkSectionLayer layer : group.layers()) {
                boolean pipelineSet = false;
                for (var me : meshes.long2ObjectEntrySet()) {
                    LayerMesh lm = me.getValue().layers.get(layer);
                    if (lm == null) continue;
                    if (!pipelineSet) {
                        //#if MC >= 26.3
                        var pipeline = RenderSystem.getCompiledPipelineNullable(pipelines.apply(layer));
                        if (pipeline == null) throw new IllegalStateException("lattice pipeline for " + layer.label() + " didn't compile");
                        pass.setPipeline(pipeline);
                        //#elif MC >= 1.21.11
                        //$$ if (pass != null) pass.setPipeline(pipelines.apply(layer));
                        //#else
                        //$$ if (pass != null) {
                        //$$     pass.setPipeline(pipelines.apply(layer));
                        //$$     pass.bindSampler("Sampler0", layer.textureView()); // the layer's mipmap setting, as vanilla's renderGroup
                        //$$ }
                        //#endif
                        pipelineSet = true;
                    }
                    long node = me.getLongKey();
                    if (frustum != null && !frustum.isVisible(sectionBox(t, node))) continue;
                    // The config's latticeRenderDistance (19): fine lattices beyond it aren't drawn.
                    if (LatticeRenderDistance.beyond(e.getKey().key().lattice(), sectionBox(t, node), cam.x, cam.z)) continue;
                    // ChunkPosition - CameraBlockPos = section origin - camera cell (lattice cells, exact ints).
                    //#if MC >= 26.3
                    GpuBufferSlice info = sectionInfos.writeData(new DynamicGpuData.ChunkSectionInfo(
                            (SectionPos.x(node) << 4) - c.qx() + camBlock.getX(),
                            (SectionPos.y(node) << 4) - c.qy() + camBlock.getY(),
                            (SectionPos.z(node) << 4) - c.qz() + camBlock.getZ(),
                            (float) t.scale()));
                    //#else
                    //$$ if (pass == null) {
                    //#if MC >= 1.21.11
                    //$$     PREPARED.add(sectionInfos.writeUniform(new DynamicUniforms.ChunkSectionInfo(mv,
                    //$$             (SectionPos.x(node) << 4) - c.qx() + camBlock.getX(),
                    //$$             (SectionPos.y(node) << 4) - c.qy() + camBlock.getY(),
                    //$$             (SectionPos.z(node) << 4) - c.qz() + camBlock.getZ(),
                    //$$             1.0F, atlas.getWidth(0), atlas.getHeight(0))));
                    //#else
                    //$$     // 1.21.10 (D419): the section's transform UBO, its model offset the section origin minus the camera cell (lattice cells)
                    //$$     PREPARED.add(RenderSystem.getDynamicUniforms().writeTransform(mv, new org.joml.Vector4f(1.0F, 1.0F, 1.0F, 1.0F),
                    //$$             new org.joml.Vector3f((SectionPos.x(node) << 4) - c.qx(), (SectionPos.y(node) << 4) - c.qy(), (SectionPos.z(node) << 4) - c.qz()),
                    //$$             new Matrix4f(), 1.0F));
                    //#endif
                    //$$     if (lm.indices() == null) quads.getBuffer(lm.indexCount());
                    //$$     continue;
                    //$$ }
                    //$$ GpuBufferSlice info = PREPARED.poll();
                    //#endif
                    //#if MC >= 1.21.11
                    pass.setUniform("ChunkSection", info);
                    //#else
                    //$$ pass.setUniform("DynamicTransforms", info);
                    //#endif
                    pass.setVertexBuffer(0, lm.vertices().slice());
                    if (lm.indices() != null) pass.setIndexBuffer(lm.indices(), lm.indexType());
                    else pass.setIndexBuffer(quads.getBuffer(lm.indexCount()), quads.type());
                    //#if MC >= 26.2
                    pass.drawIndexed(lm.indexCount(), 1, 0, 0, 0);
                    //#else
                    //$$ pass.drawIndexed(0, 0, lm.indexCount(), 1);
                    //#endif
                    sectionsDrawn++;
                }
            }
        }
    }

    /** Block entities of the drawn lattice sections, with the lattice pose (MixinLevelRendererLattice). */
    public static void submitBlockEntities(PoseStack poseStack, CameraRenderState camera, SubmitNodeCollector collector) {
        frameCamera = camera;
        if (MESHES.isEmpty()) return;
        Minecraft mc = Minecraft.getInstance();
        BlockEntityRenderDispatcher dispatcher = mc.levelRenderer.blockEntityRenderDispatcher();
        float partial = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
        Vec3 cam = camera.pos;
        for (Map.Entry<ClientLatticeLevel, Long2ObjectOpenHashMap<Mesh>> e : MESHES.entrySet()) {
            LatticeTransform t = e.getKey().transform();
            Vec3 camLevel = new Vec3(t.toLevelX(cam.x), t.toLevelY(cam.y), t.toLevelZ(cam.z));
            float s = (float) t.scale();
            for (Mesh mesh : e.getValue().values()) {
                for (BlockEntity be : mesh.blockEntities) {
                    if (be.isRemoved()) continue;
                    BlockPos p = be.getBlockPos();
                    double wx = t.toWorldX(p.getX()), wy = t.toWorldY(p.getY()), wz = t.toWorldZ(p.getZ());
                    BlockEntityRenderState state;
                    try {
                        // Crumbling of a block-entity block (a chest being mined): the renderer draws the overlay itself.
                        net.minecraft.client.renderer.feature.ModelFeatureRenderer.CrumblingOverlay crumbling = null;
                        int progress = e.getKey().breakingAt(p.asLong());
                        if (progress >= 0) {
                            PoseStack at = new PoseStack();
                            at.translate(wx - cam.x, wy - cam.y, wz - cam.z);
                            at.scale(s, s, s);
                            crumbling = new net.minecraft.client.renderer.feature.ModelFeatureRenderer.CrumblingOverlay(progress, at.last());
                        }
                        state = extract(dispatcher, be, partial, camLevel, wx, wy, wz, cam, crumbling);
                    } catch (RuntimeException ex) {
                        continue; // a renderer that can't extract this block entity draws nothing, as it would off screen
                    }
                    if (state == null) continue;
                    state.lightCoords = composedLight(e.getKey(), state.lightCoords, t.cellCentre(p.getX(), p.getY(), p.getZ()));
                    poseStack.pushPose();
                    poseStack.translate(wx - cam.x, wy - cam.y, wz - cam.z);
                    poseStack.scale(s, s, s);
                    dispatcher.submit(state, poseStack, collector, camera);
                    poseStack.popPose();
                }
            }
            submitBreaking(mc, e.getKey(), t, cam, s, poseStack, collector);
        }
    }

    /** Crumbling of lattice blocks being broken (14.5): vanilla's breaking overlay with the lattice pose. */
    private static void submitBreaking(Minecraft mc, ClientLatticeLevel level, LatticeTransform t, Vec3 cam, float s, PoseStack poseStack,
                                       SubmitNodeCollector collector) {
        if (level.breaking().isEmpty()) return;
        RandomSource random = RandomSource.createThreadLocalInstance();
        for (ClientLatticeLevel.Breaking b : level.breaking()) {
            BlockPos p = BlockPos.of(b.pos());
            BlockState state = level.getBlockState(p);
            if (state.isAir() || gulliverblocks.block.LatticeMarkerBlock.is(state)) {
                // A piece being chipped off a coarser block (D243): the coarse block's model at the piece's size.
                ClientSeams.Owner o = ClientSeams.owner(Outlines.cell(t, p.getX(), p.getY(), p.getZ()));
                if (o == null) continue;
                state = o.where().state();
            }
            if (state.getRenderShape() != RenderShape.MODEL) continue;
            poseStack.pushPose();
            poseStack.translate(t.toWorldX(p.getX()) - cam.x, t.toWorldY(p.getY()) - cam.y, t.toWorldZ(p.getZ()) - cam.z);
            poseStack.scale(s, s, s);
            poseStack.translate(state.getOffset(p));
            BlockStateModel model = mc.getModelManager().getBlockStateModelSet().get(state);
            random.setSeed(state.getSeed(p));
            List<BlockStateModelPart> parts = new ArrayList<>();
            model.collectParts(random, parts); // vanilla's overload (NeoForge's context-aware one is not on Fabric)
            //#if MC >= 26.3
            collector.submitBreakingBlockModel(poseStack, List.copyOf(parts), b.progress(), model.hasMaterialFlag(1));
            //#elif MC >= 26.2
            //$$ collector.submitBreakingBlockModel(poseStack, List.copyOf(parts), b.progress());
            //#elif MC >= 26.1
            //$$ collector.submitBreakingBlockModel(poseStack, model, state.getSeed(p), b.progress());
            //#else
            //$$ submitBreakingLegacy(collector, poseStack, List.copyOf(parts), b.progress());
            //#endif
            poseStack.popPose();
        }
    }

    //#if MC < 26.1
    //$$ /**
    //$$  * Before 26.1 the collector has no breaking model (vanilla draws crumbling straight into its buffers, D417): the
    //$$  * crumbling texture over the model's quads as custom geometry of the progress's destroy type, projected in the
    //$$  * block's own (scaled) space as vanilla's decal generator does.
    //$$  */
    //$$ private static void submitBreakingLegacy(SubmitNodeCollector collector, PoseStack poseStack, List<BlockStateModelPart> parts, int progress) {
    //$$     collector.submitCustomGeometry(poseStack, net.minecraft.client.resources.model.ModelBakery.DESTROY_TYPES.get(progress), (pose, buffer) -> {
    //$$         com.mojang.blaze3d.vertex.VertexConsumer decal = new com.mojang.blaze3d.vertex.SheetedDecalTextureGenerator(buffer, pose, 1.0F);
    //$$         for (BlockStateModelPart part : parts) {
    //$$             for (net.minecraft.core.Direction d : net.minecraft.core.Direction.values()) quads(decal, pose, part.getQuads(d));
    //$$             quads(decal, pose, part.getQuads(null));
    //$$         }
    //$$     });
    //$$ }
    //$$
    //$$ private static void quads(com.mojang.blaze3d.vertex.VertexConsumer decal, PoseStack.Pose pose,
    //$$                           List<net.minecraft.client.renderer.block.model.BakedQuad> quads) {
    //$$     for (net.minecraft.client.renderer.block.model.BakedQuad q : quads)
    //$$         decal.putBulkData(pose, q, 1.0F, 1.0F, 1.0F, 1.0F, LightCoordsUtil.FULL_BRIGHT, net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY);
    //$$ }
    //$$
    //#endif

    /**
     * The renderer's own extraction, with the camera in lattice cells (where
     * the block entity is) and the view distance checked in world blocks.
     */
    private static <E extends BlockEntity, S extends BlockEntityRenderState> @Nullable S extract(
            BlockEntityRenderDispatcher dispatcher, E be, float partial, Vec3 camLevel, double wx, double wy, double wz, Vec3 cam,
            net.minecraft.client.renderer.feature.ModelFeatureRenderer.@Nullable CrumblingOverlay crumbling) {
        BlockEntityRenderer<E, S> renderer = dispatcher.getRenderer(be);
        if (renderer == null || !be.hasLevel() || !be.getType().isValid(be.getBlockState())) return null;
        double dx = wx - cam.x, dy = wy - cam.y, dz = wz - cam.z;
        double view = renderer.getViewDistance();
        if (dx * dx + dy * dy + dz * dz > view * view) return null;
        S state = renderer.createRenderState();
        renderer.extractRenderState(be, state, partial, camLevel, crumbling);
        return state;
    }

    /** World box of a lattice section. */
    private static AABB sectionBox(LatticeTransform t, long node) {
        double x = SectionPos.x(node) << 4, y = SectionPos.y(node) << 4, z = SectionPos.z(node) << 4;
        return new AABB(t.toWorldX(x), t.toWorldY(y), t.toWorldZ(z), t.toWorldX(x + 16), t.toWorldY(y + 16), t.toWorldZ(z + 16));
    }

    /** A block entity's light composed with the world's at its cell centre (14.3, D38), like the meshes'. */
    private static int composedLight(ClientLatticeLevel level, int own, double[] centre) {
        if (own == LightCoordsUtil.FULL_BRIGHT) return own;
        BlockPos at = BlockPos.containing(centre[0], centre[1], centre[2]);
        ClientLevel world = level.parent();
        return LightCoordsUtil.pack(ComposedLight.block(LightCoordsUtil.block(own), world.getBrightness(LightLayer.BLOCK, at)),
                ComposedLight.sky(LightCoordsUtil.sky(own), world.getBrightness(LightLayer.SKY, at)));
    }

    /** Lattice sections with a mesh (self-test, debug). */
    public static int meshedSections() {
        int n = 0;
        for (Long2ObjectOpenHashMap<Mesh> m : MESHES.values()) n += m.size();
        return n;
    }
}
//#endif
