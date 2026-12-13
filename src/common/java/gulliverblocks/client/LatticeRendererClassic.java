//#if MC < 1.21.2
//$$ package gulliverblocks.client;
//$$
//$$ import com.mojang.blaze3d.systems.RenderSystem;
//#if MC >= 1.20.5
//$$ import com.mojang.blaze3d.vertex.MeshData;
//#else
//$$ import com.mojang.blaze3d.vertex.BufferBuilder;
//#endif
//$$ import com.mojang.blaze3d.vertex.PoseStack;
//$$ import com.mojang.blaze3d.vertex.SheetedDecalTextureGenerator;
//$$ import com.mojang.blaze3d.vertex.VertexBuffer;
//$$ import com.mojang.blaze3d.vertex.VertexConsumer;
//$$ import com.mojang.blaze3d.vertex.VertexFormat;
//#if MC >= 1.20.5
//$$ import com.mojang.blaze3d.vertex.VertexFormatElement;
//#endif
//$$ import com.mojang.blaze3d.vertex.VertexMultiConsumer;
//$$ import gulliverblocks.GulliverBlocks;
//$$ import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
//$$ import it.unimi.dsi.fastutil.longs.LongLinkedOpenHashSet;
//$$ import net.minecraft.client.Camera;
//$$ import net.minecraft.client.Minecraft;
//$$ import net.minecraft.client.multiplayer.ClientLevel;
//$$ import net.minecraft.client.renderer.LevelRenderer;
//$$ import net.minecraft.client.renderer.LightTexture;
//$$ import net.minecraft.client.renderer.MultiBufferSource;
//$$ import net.minecraft.client.renderer.RenderType;
//$$ import net.minecraft.client.renderer.ShaderInstance;
//$$ import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
//#if MC >= 1.20.5
//$$ import net.minecraft.client.renderer.chunk.SectionCompiler;
//#endif
//$$ import net.minecraft.client.renderer.culling.Frustum;
//$$ import net.minecraft.client.renderer.texture.OverlayTexture;
//$$ import net.minecraft.client.resources.model.ModelBakery;
//$$ import net.minecraft.core.BlockPos;
//$$ import net.minecraft.core.SectionPos;
//$$ import net.minecraft.world.level.LightLayer;
//$$ import net.minecraft.world.level.block.RenderShape;
//$$ import net.minecraft.world.level.block.entity.BlockEntity;
//$$ import net.minecraft.world.level.block.state.BlockState;
//$$ import net.minecraft.world.phys.AABB;
//$$ import net.minecraft.world.phys.Vec3;
//$$ import org.joml.Matrix4f;
//$$ import org.jspecify.annotations.Nullable;
//$$
//$$ import java.nio.ByteBuffer;
//$$ import java.util.ArrayList;
//$$ import java.util.IdentityHashMap;
//$$ import java.util.List;
//$$ import java.util.Map;
//$$
//$$ /**
//$$  * Meshes and draws the client lattice levels (DESIGN.md 14.2) before 1.21.2, which has no GPU device, render passes
//$$  * or submit nodes (D453): LatticeRenderer's work on that version's own buffer and shader API. Dirty sections are
//$$  * meshed by vanilla's section compiler as on the newer versions; a mesh is scaled to world blocks when it is
//$$  * uploaded (its vertex positions are section-relative cells: times 2^k), so it draws with vanilla's own terrain shader
//$$  * of its layer, after vanilla's sections of that layer (MixinLevelRendererLatticeClassic), at its world offset from
//$$  * the camera: fog, lighting and every shader setting are vanilla's, and fog distances are world distances. Block
//$$  * entities are drawn by their renderers with the lattice pose and composed light, crumbling with vanilla's decal.
//$$  * The remap calls this class LatticeRenderer on that version.
//$$  */
//$$ public final class LatticeRendererClassic {
//$$     /** Sections re-meshed per client tick. */
//$$     static final int COMPILES_PER_TICK = 16;
//$$
//$$     private static final Map<ClientLatticeLevel, Long2ObjectOpenHashMap<Mesh>> MESHES = new IdentityHashMap<>();
//$$     private static final Map<ClientLatticeLevel, LongLinkedOpenHashSet> DIRTY = new IdentityHashMap<>();
//$$     /** Lattice section of the camera when each level's translucent quads were last sorted. */
//$$     private static final Map<ClientLatticeLevel, Long> SORTED_AT = new IdentityHashMap<>();
//#if MC >= 1.20.5
//$$     private static @Nullable LatticeSectionCompiler compiler;
//#else
//$$     private static @Nullable LatticeSectionMesherClassic compiler;
//#endif
//$$     /** Set when drawing failed once (logged); lattice content then stays invisible instead of crashing every frame. */
//$$     private static boolean drawingOff;
//$$     /** Sections drawn in the last frame (self-test, debug). */
//$$     static int sectionsDrawn;
//$$
//$$     private LatticeRendererClassic() {}
//$$
//$$     private static final class Mesh {
//$$         final Map<RenderType, VertexBuffer> layers = new IdentityHashMap<>();
//$$         final List<BlockEntity> blockEntities = new ArrayList<>();
//$$
//$$         void close() {
//$$             layers.values().forEach(VertexBuffer::close);
//$$             layers.clear();
//$$         }
//$$     }
//$$
//$$     // ------------------------------------------------------------------ dirt
//$$
//$$     static void blockChanged(ClientLatticeLevel level, BlockPos pos) {
//$$         int sx = SectionPos.blockToSectionCoord(pos.getX()), sy = SectionPos.blockToSectionCoord(pos.getY()),
//$$                 sz = SectionPos.blockToSectionCoord(pos.getZ());
//$$         // Neighbouring sections too when the block is on a section edge (their culling and AO change).
//$$         int x0 = (pos.getX() & 15) == 0 ? sx - 1 : sx, x1 = (pos.getX() & 15) == 15 ? sx + 1 : sx;
//$$         int y0 = (pos.getY() & 15) == 0 ? sy - 1 : sy, y1 = (pos.getY() & 15) == 15 ? sy + 1 : sy;
//$$         int z0 = (pos.getZ() & 15) == 0 ? sz - 1 : sz, z1 = (pos.getZ() & 15) == 15 ? sz + 1 : sz;
//$$         sectionsDirty(level, x0, y0, z0, x1, y1, z1);
//$$     }
//$$
//$$     static void sectionsDirty(ClientLatticeLevel level, int x0, int y0, int z0, int x1, int y1, int z1) {
//$$         LongLinkedOpenHashSet set = DIRTY.computeIfAbsent(level, l -> new LongLinkedOpenHashSet());
//$$         int minY = level.getMinSection(), maxY = level.getMaxSection() - 1;
//$$         for (int x = x0; x <= x1; x++)
//$$             for (int z = z0; z <= z1; z++)
//$$                 for (int y = Math.max(y0, minY); y <= Math.min(y1, maxY); y++) set.add(SectionPos.asLong(x, y, z));
//$$     }
//$$
//$$     /** A lattice section's light changed (MixinClientChunkCacheLattice): its mesh carries that light, as in vanilla. */
//$$     public static void lightChanged(ClientLatticeLevel level, SectionPos pos) {
//$$         sectionsDirty(level, pos.x(), pos.y(), pos.z(), pos.x(), pos.y(), pos.z());
//$$     }
//$$
//$$     /** A world section's light changed: lattice sections over it are meshed again (composed light, 14.3). */
//$$     public static void worldLightChanged(SectionPos pos) {
//$$         if (MESHES.isEmpty()) return;
//$$         double x0 = pos.minBlockX(), y0 = pos.minBlockY(), z0 = pos.minBlockZ();
//$$         for (Map.Entry<ClientLatticeLevel, Long2ObjectOpenHashMap<Mesh>> e : MESHES.entrySet()) {
//$$             Long2ObjectOpenHashMap<Mesh> meshes = e.getValue();
//$$             if (meshes.isEmpty()) continue;
//$$             LatticeTransform t = e.getKey().transform();
//$$             int sx0 = ((int) Math.floor(t.toLevelX(x0)) - 1) >> 4, sx1 = ((int) Math.ceil(t.toLevelX(x0 + 16))) >> 4;
//$$             int sy0 = ((int) Math.floor(t.toLevelY(y0)) - 1) >> 4, sy1 = ((int) Math.ceil(t.toLevelY(y0 + 16))) >> 4;
//$$             int sz0 = ((int) Math.floor(t.toLevelZ(z0)) - 1) >> 4, sz1 = ((int) Math.ceil(t.toLevelZ(z0 + 16))) >> 4;
//$$             long range = (long) (sx1 - sx0 + 1) * (sy1 - sy0 + 1) * (sz1 - sz0 + 1);
//$$             LongLinkedOpenHashSet dirty = null;
//$$             if (range <= meshes.size()) {
//$$                 for (int x = sx0; x <= sx1; x++)
//$$                     for (int y = sy0; y <= sy1; y++)
//$$                         for (int z = sz0; z <= sz1; z++) {
//$$                             long node = SectionPos.asLong(x, y, z);
//$$                             if (!meshes.containsKey(node)) continue;
//$$                             if (dirty == null) dirty = DIRTY.computeIfAbsent(e.getKey(), l -> new LongLinkedOpenHashSet());
//$$                             dirty.add(node);
//$$                         }
//$$             } else {
//$$                 for (long node : meshes.keySet()) {
//$$                     int x = SectionPos.x(node), y = SectionPos.y(node), z = SectionPos.z(node);
//$$                     if (x < sx0 || x > sx1 || y < sy0 || y > sy1 || z < sz0 || z > sz1) continue;
//$$                     if (dirty == null) dirty = DIRTY.computeIfAbsent(e.getKey(), l -> new LongLinkedOpenHashSet());
//$$                     dirty.add(node);
//$$                 }
//$$             }
//$$         }
//$$     }
//$$
//$$     static void dropChunk(ClientLatticeLevel level, int cx, int cz) {
//$$         Long2ObjectOpenHashMap<Mesh> meshes = MESHES.get(level);
//$$         if (meshes == null) return;
//$$         for (int y = level.getMinSection(); y < level.getMaxSection(); y++) {
//$$             Mesh m = meshes.remove(SectionPos.asLong(cx, y, cz));
//$$             if (m != null) m.close();
//$$         }
//$$     }
//$$
//$$     static void dropLevel(ClientLatticeLevel level) {
//$$         Long2ObjectOpenHashMap<Mesh> meshes = MESHES.remove(level);
//$$         if (meshes != null) meshes.values().forEach(Mesh::close);
//$$         DIRTY.remove(level);
//$$         SORTED_AT.remove(level);
//$$     }
//$$
//$$     static void clear() {
//$$         for (Long2ObjectOpenHashMap<Mesh> meshes : MESHES.values()) meshes.values().forEach(Mesh::close);
//$$         MESHES.clear();
//$$         DIRTY.clear();
//$$         SORTED_AT.clear();
//$$         if (compiler != null) compiler.invalidate();
//$$     }
//$$
//$$     // ------------------------------------------------------------------ meshing
//$$
//$$     /** Translucent quads are sorted from the camera when a section is meshed; a new camera section meshes them again. */
//$$     private static void resortTranslucent(Vec3 camera) {
//$$         for (Map.Entry<ClientLatticeLevel, Long2ObjectOpenHashMap<Mesh>> e : MESHES.entrySet()) {
//$$             ClientLatticeLevel level = e.getKey();
//$$             LatticeTransform t = level.transform();
//$$             long here = SectionPos.asLong((int) Math.floor(t.toLevelX(camera.x)) >> 4, (int) Math.floor(t.toLevelY(camera.y)) >> 4,
//$$                     (int) Math.floor(t.toLevelZ(camera.z)) >> 4);
//$$             Long before = SORTED_AT.put(level, here);
//$$             if (before == null || before == here) continue;
//$$             for (var me : e.getValue().long2ObjectEntrySet()) {
//$$                 if (me.getValue().layers.containsKey(RenderType.translucent()))
//$$                     DIRTY.computeIfAbsent(level, l -> new LongLinkedOpenHashSet()).add(me.getLongKey());
//$$             }
//$$         }
//$$     }
//$$
//$$     /** Re-meshes up to {@link #COMPILES_PER_TICK} dirty sections (client thread); empty and unloaded sections cost nothing. */
//$$     static void compileDirty(Vec3 camera) {
//$$         resortTranslucent(camera);
//$$         if (DIRTY.isEmpty()) return;
//#if MC >= 1.20.5
//$$         if (compiler == null) compiler = new LatticeSectionCompiler();
//#else
//$$         if (compiler == null) compiler = new LatticeSectionMesherClassic();
//#endif
//$$         int budget = COMPILES_PER_TICK;
//$$         for (var it = DIRTY.entrySet().iterator(); it.hasNext() && budget > 0; ) {
//$$             var e = it.next();
//$$             ClientLatticeLevel level = e.getKey();
//$$             LongLinkedOpenHashSet set = e.getValue();
//$$             LatticeTransform t = level.transform();
//$$             double cx = t.toLevelX(camera.x), cy = t.toLevelY(camera.y), cz = t.toLevelZ(camera.z);
//$$             while (!set.isEmpty() && budget > 0) {
//$$                 long node = set.removeFirstLong();
//$$                 if (compileOne(level, SectionPos.of(node), cx, cy, cz)) budget--;
//$$             }
//$$             if (set.isEmpty()) it.remove();
//$$         }
//$$     }
//$$
//$$     /** Meshes one section; false when there was nothing to mesh (no compiler run). */
//$$     private static boolean compileOne(ClientLatticeLevel level, SectionPos pos, double cx, double cy, double cz) {
//$$         Long2ObjectOpenHashMap<Mesh> meshes = MESHES.computeIfAbsent(level, l -> new Long2ObjectOpenHashMap<>());
//$$         Mesh old = meshes.remove(pos.asLong());
//$$         if (old != null) old.close();
//$$         if (level.isBandChunk(pos.x(), pos.z())) return false; // bands are read for culling and AO, drawn by their own tile
//$$         if (level.getChunkSource().getChunk(pos.x(), pos.z(), false) == null) return false;
//$$         if (level.getChunk(pos.x(), pos.z()).getSection(level.getSectionIndexFromSectionY(pos.y())).hasOnlyAir()) return false;
//#if MC >= 1.20.5
//$$         SectionCompiler.Results results;
//#else
//$$         LatticeSectionMesherClassic.Results results;
//#endif
//$$         try {
//$$             results = compiler.compile(level, pos, cx, cy, cz);
//$$         } catch (RuntimeException ex) {
//$$             GulliverBlocks.LOGGER.warn("Couldn't mesh lattice section {} of lattice {}: {}", pos, level.key(), ex.toString());
//$$             return true;
//$$         }
//$$         if (results == null) return true;
//$$         Mesh mesh = new Mesh();
//$$         float s = (float) level.transform().scale();
//$$         try {
//#if MC >= 1.20.5
//$$             for (Map.Entry<RenderType, MeshData> le : results.renderedLayers.entrySet()) {
//#else
//$$             for (Map.Entry<RenderType, BufferBuilder.RenderedBuffer> le : results.renderedLayers.entrySet()) {
//#endif
//$$                 VertexBuffer vb = upload(le.getValue(), s);
//$$                 if (vb != null) mesh.layers.put(le.getKey(), vb);
//$$             }
//#if MC < 1.20.5
//$$             results.renderedLayers.clear(); // each buffer went with its upload
//#endif
//$$             mesh.blockEntities.addAll(results.blockEntities);
//$$         } catch (RuntimeException ex) {
//$$             GulliverBlocks.LOGGER.warn("Couldn't upload lattice section {} of lattice {}: {}", pos, level.key(), ex.toString());
//$$             mesh.close();
//$$             return true;
//$$         } finally {
//$$             results.release();
//$$         }
//$$         if (!mesh.layers.isEmpty() || !mesh.blockEntities.isEmpty()) meshes.put(pos.asLong(), mesh);
//$$         return true;
//$$     }
//$$
//$$     /** Scales the section-relative positions (cells) to world blocks and uploads the mesh into a vertex buffer of its own. */
//#if MC >= 1.20.5
//$$     private static @Nullable VertexBuffer upload(MeshData data, float s) {
//$$         MeshData.DrawState state = data.drawState();
//$$         if (state.indexCount() == 0) {
//$$             data.close();
//#else
//$$     private static @Nullable VertexBuffer upload(BufferBuilder.RenderedBuffer data, float s) {
//$$         BufferBuilder.DrawState state = data.drawState();
//$$         if (state.indexCount() == 0) {
//$$             data.release();
//#endif
//$$             return null;
//$$         }
//$$         if (s != 1.0F) {
//$$             VertexFormat format = state.format();
//$$             ByteBuffer buf = data.vertexBuffer();
//#if MC >= 1.20.5
//$$             int stride = format.getVertexSize(), at = format.getOffset(VertexFormatElement.POSITION);
//#else
//$$             int stride = format.getVertexSize(), at = 0; // the chunk format starts with the position
//#endif
//$$             for (int i = 0; i < state.vertexCount(); i++) {
//$$                 int b = i * stride + at;
//$$                 buf.putFloat(b, buf.getFloat(b) * s);
//$$                 buf.putFloat(b + 4, buf.getFloat(b + 4) * s);
//$$                 buf.putFloat(b + 8, buf.getFloat(b + 8) * s);
//$$             }
//$$         }
//$$         VertexBuffer vb = new VertexBuffer(VertexBuffer.Usage.STATIC);
//$$         vb.bind();
//$$         vb.upload(data);
//$$         VertexBuffer.unbind();
//$$         return vb;
//$$     }
//$$
//$$     // ------------------------------------------------------------------ drawing
//$$
//$$     /**
//$$      * Draws every lattice section's mesh of this layer right after vanilla's call that draws the layer
//$$      * (MixinLevelRendererLatticeClassic), each at its world offset from the camera in the shader's chunk offset. It sets
//$$      * up the layer's render state and vanilla's shader with its uniforms itself and puts back what it changed: with
//$$      * Sodium or Embeddium vanilla's own layer method never ran (D541). A failure is logged once and turns lattice
//$$      * drawing off for the session.
//$$      */
//$$     public static void drawLayer(RenderType layer, Vec3 cam, @Nullable Frustum frustum, Matrix4f modelView, Matrix4f projection) {
//$$         if (MESHES.isEmpty() || drawingOff) return;
//$$         ShaderInstance shader = null; // set up with the first section that is drawn
//$$         ShaderInstance shaderBefore = RenderSystem.getShader();
//$$         int texture0 = RenderSystem.getShaderTexture(0), texture2 = RenderSystem.getShaderTexture(2);
//$$         boolean setUp = false;
//$$         try {
//$$             for (Map.Entry<ClientLatticeLevel, Long2ObjectOpenHashMap<Mesh>> e : MESHES.entrySet()) {
//$$                 Long2ObjectOpenHashMap<Mesh> meshes = e.getValue();
//$$                 if (meshes.isEmpty()) continue;
//$$                 LatticeTransform t = e.getKey().transform();
//$$                 for (var me : meshes.long2ObjectEntrySet()) {
//$$                     VertexBuffer vb = me.getValue().layers.get(layer);
//$$                     if (vb == null) continue;
//$$                     long node = me.getLongKey();
//$$                     AABB box = sectionBox(t, node);
//$$                     if (frustum != null && !frustum.isVisible(box)) continue;
//$$                     // The config's latticeRenderDistance (19): fine lattices beyond it aren't drawn.
//$$                     if (LatticeRenderDistance.beyond(e.getKey().key().lattice(), box, cam.x, cam.z)) continue;
//$$                     if (!setUp) {
//$$                         setUp = true;
//$$                         layer.setupRenderState();
//$$                         ShaderInstance own = RenderSystem.getShader();
//$$                         if (own == null || own.CHUNK_OFFSET == null) return;
//$$                         shader = own;
//$$                         setUniforms(own, modelView, projection);
//$$                         own.apply();
//$$                     }
//$$                     com.mojang.blaze3d.shaders.Uniform offset = shader.CHUNK_OFFSET;
//$$                     offset.set((float) (t.toWorldX(SectionPos.x(node) << 4) - cam.x), (float) (t.toWorldY(SectionPos.y(node) << 4) - cam.y),
//$$                             (float) (t.toWorldZ(SectionPos.z(node) << 4) - cam.z));
//$$                     offset.upload();
//$$                     vb.bind();
//$$                     vb.draw();
//$$                     sectionsDrawn++;
//$$                 }
//$$             }
//$$         } catch (RuntimeException ex) {
//$$             drawingOff = true;
//$$             GulliverBlocks.LOGGER.error("Lattice drawing failed and is off for this session", ex);
//$$         } finally {
//$$             if (shader != null) {
//$$                 shader.CHUNK_OFFSET.set(0.0F, 0.0F, 0.0F);
//$$                 shader.clear();
//$$                 VertexBuffer.unbind();
//$$             }
//$$             if (setUp) {
//$$                 layer.clearRenderState();
//$$                 RenderSystem.setShader(() -> shaderBefore);
//$$                 RenderSystem.setShaderTexture(0, texture0);
//$$                 RenderSystem.setShaderTexture(2, texture2);
//$$             }
//$$         }
//$$     }
//$$
//$$     /** Vanilla's uniforms of a terrain layer: samplers, matrices, colour, fog, game time, lights. */
//$$     private static void setUniforms(ShaderInstance shader, Matrix4f modelView, Matrix4f projection) {
//#if MC >= 1.20.5
//$$         shader.setDefaultUniforms(VertexFormat.Mode.QUADS, modelView, projection, Minecraft.getInstance().getWindow());
//#else
//$$         for (int i = 0; i < 12; i++) shader.setSampler("Sampler" + i, RenderSystem.getShaderTexture(i));
//$$         if (shader.MODEL_VIEW_MATRIX != null) shader.MODEL_VIEW_MATRIX.set(modelView);
//$$         if (shader.PROJECTION_MATRIX != null) shader.PROJECTION_MATRIX.set(projection);
//$$         if (shader.COLOR_MODULATOR != null) shader.COLOR_MODULATOR.set(RenderSystem.getShaderColor());
//$$         if (shader.GLINT_ALPHA != null) shader.GLINT_ALPHA.set(RenderSystem.getShaderGlintAlpha());
//$$         if (shader.FOG_START != null) shader.FOG_START.set(RenderSystem.getShaderFogStart());
//$$         if (shader.FOG_END != null) shader.FOG_END.set(RenderSystem.getShaderFogEnd());
//$$         if (shader.FOG_COLOR != null) shader.FOG_COLOR.set(RenderSystem.getShaderFogColor());
//$$         if (shader.FOG_SHAPE != null) shader.FOG_SHAPE.set(RenderSystem.getShaderFogShape().getIndex());
//$$         if (shader.TEXTURE_MATRIX != null) shader.TEXTURE_MATRIX.set(RenderSystem.getTextureMatrix());
//$$         if (shader.GAME_TIME != null) shader.GAME_TIME.set(RenderSystem.getShaderGameTime());
//$$         RenderSystem.setupShaderLights(shader);
//#endif
//$$     }
//$$
//$$     /** The pose lattice things are drawn from, relative to the camera. */
//$$     static PoseStack basePose() {
//$$         PoseStack pose = new PoseStack();
//#if MC < 1.20.5
//$$         // before 1.20.5 the view's rotation is in renderLevel's pose stack, not in the render system's matrix
//$$         if (view != null) {
//$$             pose.last().pose().set(view.pose());
//$$             pose.last().normal().set(view.normal());
//$$         }
//#endif
//$$         return pose;
//$$     }
//#if MC < 1.20.5
//$$
//$$     /** The frame's base pose (MixinLevelRendererLatticeNbtClassic). */
//$$     public static PoseStack.@Nullable Pose view;
//#endif
//$$
//$$     /** A new frame (MixinLevelRendererLatticeClassic). */
//$$     public static void beginFrame() {
//$$         sectionsDrawn = 0;
//$$     }
//$$
//$$     /**
//$$      * Block entities of the meshed lattice sections, with the lattice pose and composed light, into vanilla's buffers
//$$      * right after the world's (MixinLevelRendererLatticeClassic); one being mined gets vanilla's crumbling decal.
//$$      */
//$$     public static void renderBlockEntities(Camera camera, float partial) {
//$$         if (MESHES.isEmpty() || drawingOff) return;
//$$         Minecraft mc = Minecraft.getInstance();
//$$         var dispatcher = mc.getBlockEntityRenderDispatcher();
//$$         MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
//$$         Vec3 cam = camera.getPosition();
//$$         PoseStack pose = basePose();
//$$         for (Map.Entry<ClientLatticeLevel, Long2ObjectOpenHashMap<Mesh>> e : MESHES.entrySet()) {
//$$             ClientLatticeLevel level = e.getKey();
//$$             LatticeTransform t = level.transform();
//$$             float s = (float) t.scale();
//$$             for (Mesh mesh : e.getValue().values()) {
//$$                 for (BlockEntity be : mesh.blockEntities) {
//$$                     if (be.isRemoved() || !be.hasLevel() || !be.getType().isValid(be.getBlockState())) continue;
//$$                     BlockEntityRenderer<BlockEntity> renderer = dispatcher.getRenderer(be);
//$$                     if (renderer == null) continue;
//$$                     BlockPos p = be.getBlockPos();
//$$                     double wx = t.toWorldX(p.getX()), wy = t.toWorldY(p.getY()), wz = t.toWorldZ(p.getZ());
//$$                     double dx = wx - cam.x, dy = wy - cam.y, dz = wz - cam.z, view = renderer.getViewDistance();
//$$                     if (dx * dx + dy * dy + dz * dz > view * view) continue;
//$$                     int light = composedLight(level, LevelRenderer.getLightColor(level, p), t.cellCentre(p.getX(), p.getY(), p.getZ()));
//$$                     pose.pushPose();
//$$                     pose.translate(dx, dy, dz);
//$$                     pose.scale(s, s, s);
//$$                     MultiBufferSource out = buffers;
//$$                     int progress = level.breakingAt(p.asLong());
//$$                     if (progress >= 0) {
//$$                         VertexConsumer decal = new SheetedDecalTextureGenerator(
//$$                                 mc.renderBuffers().crumblingBufferSource().getBuffer(ModelBakery.DESTROY_TYPES.get(progress)), pose.last(), 1.0F);
//$$                         out = type -> {
//$$                             VertexConsumer own = buffers.getBuffer(type);
//$$                             return type.affectsCrumbling() ? VertexMultiConsumer.create(decal, own) : own;
//$$                         };
//$$                     }
//$$                     try {
//$$                         renderer.render(be, partial, pose, out, light, OverlayTexture.NO_OVERLAY);
//$$                     } catch (RuntimeException ex) {
//$$                         // a renderer that can't draw this block entity draws nothing, as it would off screen
//$$                     }
//$$                     pose.popPose();
//$$                 }
//$$             }
//$$         }
//$$     }
//$$
//$$     /** Crumbling of lattice blocks being broken (14.5): vanilla's breaking decal over the block's model, with the lattice pose. */
//$$     public static void renderBreaking(Camera camera) {
//$$         if (MESHES.isEmpty() || drawingOff) return;
//$$         Minecraft mc = Minecraft.getInstance();
//$$         Vec3 cam = camera.getPosition();
//$$         PoseStack pose = basePose();
//$$         for (ClientLatticeLevel level : MESHES.keySet()) {
//$$             if (level.breaking().isEmpty()) continue;
//$$             LatticeTransform t = level.transform();
//$$             float s = (float) t.scale();
//$$             for (ClientLatticeLevel.Breaking b : level.breaking()) {
//$$                 BlockPos p = BlockPos.of(b.pos());
//$$                 BlockState state = level.getBlockState(p);
//$$                 if (state.isAir() || gulliverblocks.block.LatticeMarkerBlock.is(state)) {
//$$                     // A piece being chipped off a coarser block (D243): the coarse block's model at the piece's size.
//$$                     ClientSeams.Owner o = ClientSeams.owner(Outlines.cell(t, p.getX(), p.getY(), p.getZ()));
//$$                     if (o == null) continue;
//$$                     state = o.where().state();
//$$                 }
//$$                 if (state.getRenderShape() != RenderShape.MODEL) continue;
//$$                 pose.pushPose();
//$$                 pose.translate(t.toWorldX(p.getX()) - cam.x, t.toWorldY(p.getY()) - cam.y, t.toWorldZ(p.getZ()) - cam.z);
//$$                 pose.scale(s, s, s);
//$$                 VertexConsumer decal = new SheetedDecalTextureGenerator(
//$$                         mc.renderBuffers().crumblingBufferSource().getBuffer(ModelBakery.DESTROY_TYPES.get(b.progress())), pose.last(), 1.0F);
//$$                 mc.getBlockRenderer().renderBreakingTexture(state, p, level, pose, decal);
//$$                 pose.popPose();
//$$             }
//$$         }
//$$     }
//$$
//$$     /** World box of a lattice section. */
//$$     private static AABB sectionBox(LatticeTransform t, long node) {
//$$         double x = SectionPos.x(node) << 4, y = SectionPos.y(node) << 4, z = SectionPos.z(node) << 4;
//$$         return new AABB(t.toWorldX(x), t.toWorldY(y), t.toWorldZ(z), t.toWorldX(x + 16), t.toWorldY(y + 16), t.toWorldZ(z + 16));
//$$     }
//$$
//$$     /** A block entity's light composed with the world's at its cell centre (14.3, D38), like the meshes'. */
//$$     private static int composedLight(ClientLatticeLevel level, int own, double[] centre) {
//$$         if (own == LightTexture.FULL_BRIGHT) return own;
//$$         BlockPos at = BlockPos.containing(centre[0], centre[1], centre[2]);
//$$         ClientLevel world = level.parent();
//$$         return LightTexture.pack(ComposedLight.block(LightTexture.block(own), world.getBrightness(LightLayer.BLOCK, at)),
//$$                 ComposedLight.sky(LightTexture.sky(own), world.getBrightness(LightLayer.SKY, at)));
//$$     }
//$$
//$$     /** Lattice sections with a mesh (self-test, debug). */
//$$     public static int meshedSections() {
//$$         int n = 0;
//$$         for (Long2ObjectOpenHashMap<Mesh> m : MESHES.values()) n += m.size();
//$$         return n;
//$$     }
//$$ }
//#endif
