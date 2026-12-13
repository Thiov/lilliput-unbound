package gulliverblocks.client;

import gulliverblocks.GulliverBlocks;
import gulliverblocks.network.ChunkCodec;
import gulliverblocks.network.GBNetwork;
import gulliverblocks.network.GBPayload;
import gulliverblocks.network.LatticeKey;
import gulliverblocks.network.LatticePayloads;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.protocol.game.ClientboundLevelChunkWithLightPacket;
import net.minecraft.network.protocol.game.ClientboundLightUpdatePacketData;
//#if MC >= 1.20.5
import net.minecraft.util.ProblemReporter;
//#endif
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.chunk.DataLayer;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.lighting.LevelLightEngine;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.BitSet;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

/**
 * The client lattice levels of the current world (DESIGN.md 14.1) and the
 * handlers of the lattice packets (15). Levels are created on the first
 * chunk of a lattice and all dropped when the player's level changes
 * (dimension change, respawn into a new level, disconnect).
 */
public final class ClientLattices {
    private static final Map<LatticeKey, ClientLatticeLevel> LEVELS = new HashMap<>();
    private static @Nullable ClientLevel owner;
    /** The finest and coarsest lattice with a client level (0, 0 when there is none). */
    private static int minLattice, maxLattice;

    private ClientLattices() {}

    public static void init() {
        GBNetwork.setClientHandler(ClientLattices::handle);
    }

    /** The client lattice levels (golden-image harness, debug). */
    public static List<ClientLatticeLevel> levels() {
        return new ArrayList<>(LEVELS.values());
    }

    /** The client level of lattice k and tile (tileX, tileZ) (0, 0 for coarse lattices), or null. */
    public static @Nullable ClientLatticeLevel get(int k, int tileX, int tileZ) {
        return LEVELS.isEmpty() ? null : LEVELS.get(new LatticeKey(k, tileX, tileZ));
    }

    /** Whether lattice k has a client level (the world, k = 0, always). */
    public static boolean has(int k) {
        return k == 0 || (!LEVELS.isEmpty() && k >= minLattice && k <= maxLattice);
    }

    public static int minLattice() {
        return minLattice;
    }

    public static int maxLattice() {
        return maxLattice;
    }

    /**
     * The client level of lattice k and tile, made empty when no chunk of it has come yet (R5 frames, D251):
     * a framed player needs a level to stand in also where nothing is built at its lattice. Null when the
     * lattice doesn't fit one level in this dimension (paged lattices have no client levels).
     */
    static @Nullable ClientLatticeLevel getOrCreate(int k, int tileX, int tileZ) {
        LatticeKey key = new LatticeKey(k, k < 0 ? tileX : 0, k < 0 ? tileZ : 0);
        ClientLatticeLevel level = LEVELS.get(key);
        if (level != null || k == 0) return level;
        Minecraft mc = Minecraft.getInstance();
        ClientPacketListener connection = mc.getConnection();
        if (connection == null || !syncOwner() || owner == null) return null;
        gulliverblocks.lattice.LatticeGeometry g = gulliverblocks.lattice.LatticeGeometry.compute(owner.dimensionType(), k);
        if (g == null) return null;
        int radius = gulliverblocks.network.LatticeTracking.radius(k, mc.options.getEffectiveRenderDistance());
        level = ClientLatticeLevel.create(connection, owner, key, new LatticePayloads.Shape(g.minY(), g.height(), g.logicalHeight(), g.yOffset()), radius);
        LEVELS.put(key, level);
        minLattice = Math.min(minLattice, k);
        maxLattice = Math.max(maxLattice, k);
        if (mc.player != null) level.centreOn(mc.player.getX(), mc.player.getZ());
        ClientSeams.changed();
        return level;
    }

    private static boolean syncOwner() {
        ClientLevel now = Minecraft.getInstance().level;
        if (now != owner) {
            LatticeRenderer.clear();
            LEVELS.clear();
            minLattice = maxLattice = 0;
            ClientSeams.changed();
            owner = now;
        }
        return owner != null;
    }

    // ------------------------------------------------------------------ ticking

    /** Once per client tick (MixinMinecraftLattice): storage centres, light, block-entity tickers, meshing. */
    public static void tick() {
        LatticeGoldenImages.tick();
        TestParkShots.tick(); // round 9: a look at the owner's test park
        //#if MC >= 26.3
        ShowcaseWorldShots.tick(); // round 12: a look at the owner's showcase world
        //#endif
        WaterShots.tick(); // round 12: the owner's 1/8 channel against a normal pond, pictured
        ClientFrames.tick();
        FramePredictionCheck.tick();
        LatticePlayerScenario.tick();
        //#if MC >= 26.1
        ShowcaseTour.tick();
        //#endif
        if (!syncOwner() || LEVELS.isEmpty()) return;
        Minecraft mc = Minecraft.getInstance();
        Vec3 cam = mc.gameRenderer.mainCamera().position();
        for (ClientLatticeLevel l : LEVELS.values()) {
            if (mc.player != null) l.centreOn(mc.player.getX(), mc.player.getZ());
            l.getChunkSource().getLightEngine().runLightUpdates();
            if (!mc.isPaused()) {
                try {
                    l.tickBlockEntities();
                } catch (RuntimeException e) {
                    GulliverBlocks.LOGGER.warn("Block entity ticking failed in lattice {}: {}", l.key(), e.toString());
                }
                try {
                    l.animateAround(cam.x, cam.y, cam.z);
                } catch (RuntimeException e) {
                    GulliverBlocks.LOGGER.warn("Block animations failed in lattice {}: {}", l.key(), e.toString());
                }
            }
        }
        LatticeRenderer.compileDirty(cam);
    }

    // ------------------------------------------------------------------ packets (client thread)

    static void handle(GBPayload payload) {
        if (!syncOwner()) return;
        try {
            if (payload instanceof LatticePayloads.Chunk p) onChunk(p);
            else if (payload instanceof LatticePayloads.BlockUpdate p) onBlock(p);
            else if (payload instanceof LatticePayloads.SectionUpdate p) onSection(p);
            else if (payload instanceof LatticePayloads.BlockEntityData p) onBlockEntity(p);
            else if (payload instanceof LatticePayloads.BlockEvent p) onBlockEvent(p);
            else if (payload instanceof LatticePayloads.BlockDestruction p) onDestruction(p);
            else if (payload instanceof LatticePayloads.LevelEvent p) onLevelEvent(p);
            else if (payload instanceof LatticePayloads.Light p) onLight(p);
            else if (payload instanceof LatticePayloads.Forget p) onForget(p);
            else if (payload instanceof gulliverblocks.network.FrameHandshake.Rules p) ClientFrames.onRules(p);
            else if (payload instanceof gulliverblocks.network.EffectPayloads.SignEditor p) onSignEditor(p);
            else if (payload instanceof gulliverblocks.network.EffectPayloads.Particles p) onParticles(p);
            else if (payload instanceof gulliverblocks.network.EffectPayloads.Sound p) onSound(p);
            else if (payload instanceof gulliverblocks.network.ProjectilePayloads.Scale p) ClientProjectiles.onScale(p); // R6 projectiles (D345)
            else if (payload instanceof gulliverblocks.network.ProjectilePayloads.Stuck p) ClientProjectiles.onStuck(p); // R9 stuck arrows (D406)
            else if (payload instanceof gulliverblocks.network.EntityPayloads.Home p) onHome(p);
            else if (payload instanceof gulliverblocks.network.ProjectilePayloads.Effect p) ScaledParticles.onEffect(p); // R7 entities (D379)
        } catch (RuntimeException e) {
            GulliverBlocks.LOGGER.warn("Bad lattice packet {}: {}", payload.type().id(), e.toString());
        }
    }

    private static void onChunk(LatticePayloads.Chunk p) {
        Minecraft mc = Minecraft.getInstance();
        ClientPacketListener connection = mc.getConnection();
        if (connection == null || owner == null) return;
        ClientLatticeLevel level = LEVELS.get(p.key());
        if (level == null) {
            level = ClientLatticeLevel.create(connection, owner, p.key(), p.shape(), p.radius());
            LEVELS.put(p.key(), level);
            minLattice = Math.min(minLattice, p.key().lattice());
            maxLattice = Math.max(maxLattice, p.key().lattice());
        }
        level.growRadius(p.radius());
        if (mc.player != null) level.centreOn(mc.player.getX(), mc.player.getZ());
        ClientboundLevelChunkWithLightPacket packet = ChunkCodec.decode(p.data(), connection.registryAccess());
        //#if MC >= 26.3
        LevelChunk chunk = level.getChunkSource().replaceWithPacketData(p.x(), p.z(), packet.chunkData());
        //#else
        //$$ var chunkData = packet.chunkData();
        //$$ LevelChunk chunk = level.getChunkSource().replaceWithPacketData(p.x(), p.z(), chunkData.getReadBuffer(), chunkData.getHeightmaps(),
        //$$         chunkData.getBlockEntitiesTagsConsumer(p.x(), p.z()));
        //#endif
        ClientSeams.changed();
        if (chunk == null) return;
        applyLight(level, p.x(), p.z(), packet.lightData());
        LevelLightEngine light = level.getChunkSource().getLightEngine();
        LevelChunkSection[] sections = chunk.getSections();
        for (int i = 0; i < sections.length; i++) {
            light.updateSectionStatus(SectionPos.of(chunk.getPos(), level.getSectionYFromSectionIndex(i)), sections[i].hasOnlyAir());
        }
        level.setSectionRangeDirty(p.x() - 1, level.getMinSectionY(), p.z() - 1, p.x() + 1, level.getMaxSectionY(), p.z() + 1);
    }

    /** Vanilla's light application for a chunk packet (ClientPacketListener.applyLightData). */
    private static void applyLight(ClientLatticeLevel level, int x, int z, ClientboundLightUpdatePacketData data) {
        LevelLightEngine engine = level.getChunkSource().getLightEngine();
        readSections(engine, x, z, LightLayer.SKY, data.skyYMask(), data.emptySkyYMask(), data.skyUpdates().iterator());
        readSections(engine, x, z, LightLayer.BLOCK, data.blockYMask(), data.emptyBlockYMask(), data.blockUpdates().iterator());
        engine.setLightEnabled(new ChunkPos(x, z), true);
    }

    private static void readSections(LevelLightEngine engine, int x, int z, LightLayer layer, BitSet mask, BitSet empty,
                                     Iterator<byte[]> updates) {
        for (int i = 0; i < engine.getLightSectionCount(); i++) {
            boolean data = mask.get(i), none = empty.get(i);
            if (!data && !none) continue;
            engine.queueSectionData(layer, SectionPos.of(x, engine.getMinLightSection() + i, z),
                    data ? new DataLayer(updates.next().clone()) : new DataLayer());
        }
    }

    /** Light of a column, with or without a chunk there (D163): the sections it names are meshed again. */
    private static void onLight(LatticePayloads.Light p) {
        ClientLatticeLevel level = LEVELS.get(p.key());
        if (level == null) return;
        ClientboundLightUpdatePacketData data = ChunkCodec.decodeLight(p.data()).lightData();
        applyLight(level, p.x(), p.z(), data);
        LevelLightEngine engine = level.getChunkSource().getLightEngine();
        BitSet touched = new BitSet();
        touched.or(data.skyYMask());
        touched.or(data.emptySkyYMask());
        touched.or(data.blockYMask());
        touched.or(data.emptyBlockYMask());
        for (int i = touched.nextSetBit(0); i >= 0; i = touched.nextSetBit(i + 1)) {
            int y = engine.getMinLightSection() + i;
            level.setSectionRangeDirty(p.x() - 1, y - 1, p.z() - 1, p.x() + 1, y + 1, p.z() + 1);
        }
    }

    /** Drops the light of the columns around a forgotten chunk that no chunk needs any more. */
    private static void forgetLight(ClientLatticeLevel level, int x, int z) {
        LevelLightEngine light = level.getChunkSource().getLightEngine();
        for (int nx = x - 1; nx <= x + 1; nx++) {
            for (int nz = z - 1; nz <= z + 1; nz++) {
                boolean needed = false;
                for (int dx = -1; dx <= 1 && !needed; dx++)
                    for (int dz = -1; dz <= 1 && !needed; dz++) needed = level.getChunkSource().hasChunk(nx + dx, nz + dz);
                if (needed) continue;
                ChunkPos pos = new ChunkPos(nx, nz);
                light.setLightEnabled(pos, false);
                for (int y = light.getMinLightSection(); y < light.getMaxLightSection(); y++) {
                    SectionPos sp = SectionPos.of(pos, y);
                    light.queueSectionData(LightLayer.BLOCK, sp, null);
                    light.queueSectionData(LightLayer.SKY, sp, null);
                }
            }
        }
    }

    private static void onBlock(LatticePayloads.BlockUpdate p) {
        ClientLatticeLevel level = LEVELS.get(p.key());
        if (level == null) return;
        level.setServerVerifiedBlockState(BlockPos.of(p.pos()), Block.stateById(p.state()), Block.UPDATE_ALL_IMMEDIATE);
        ClientSeams.changed();
    }

    private static void onSection(LatticePayloads.SectionUpdate p) {
        ClientLatticeLevel level = LEVELS.get(p.key());
        if (level == null) return;
        SectionPos section = SectionPos.of(p.section());
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int i = 0; i < p.positions().length; i++) {
            short rel = p.positions()[i];
            pos.set(section.relativeToBlockX(rel), section.relativeToBlockY(rel), section.relativeToBlockZ(rel));
            level.setServerVerifiedBlockState(pos, Block.stateById(p.states()[i]), Block.UPDATE_ALL_IMMEDIATE);
        }
        ClientSeams.changed();
    }

    private static void onBlockEntity(LatticePayloads.BlockEntityData p) {
        ClientLatticeLevel level = LEVELS.get(p.key());
        if (level == null || p.tag() == null) return;
        BlockEntityType<?> type = BuiltInRegistries.BLOCK_ENTITY_TYPE.byId(p.blockEntityType());
        if (type == null) return;
        level.getBlockEntity(BlockPos.of(p.pos()), type).ifPresent(be -> {
            be.loadWithComponents(TagValueInput.create(ProblemReporter.DISCARDING, level.registryAccess(), p.tag()));
            // the command block screen the client opened on this lattice block shows the server's data (D395, as vanilla's handler)
            if (be instanceof net.minecraft.world.level.block.entity.CommandBlockEntity
                    && Minecraft.getInstance().gui.screen() instanceof net.minecraft.client.gui.screens.inventory.CommandBlockEditScreen screen)
                screen.updateGui();
        });
    }

    private static void onBlockEvent(LatticePayloads.BlockEvent p) {
        ClientLatticeLevel level = LEVELS.get(p.key());
        Block block = BuiltInRegistries.BLOCK.byId(p.block());
        if (level != null) level.blockEvent(BlockPos.of(p.pos()), block, p.b0(), p.b1());
    }

    private static void onDestruction(LatticePayloads.BlockDestruction p) {
        ClientLatticeLevel level = LEVELS.get(p.key());
        if (level != null) level.destroyBlockProgress(p.id(), BlockPos.of(p.pos()), p.progress());
    }

    private static void onLevelEvent(LatticePayloads.LevelEvent p) {
        ClientLatticeLevel level = LEVELS.get(p.key());
        if (level != null) level.levelEvent(null, p.event(), BlockPos.of(p.pos()), p.data());
    }

    /** The editor of a lattice sign (D321): vanilla's screen on the client lattice level's sign; its text goes back with the lattice position. */
    private static void onSignEditor(gulliverblocks.network.EffectPayloads.SignEditor p) {
        ClientLatticeLevel level = LEVELS.get(p.key());
        Minecraft mc = Minecraft.getInstance();
        if (level == null || mc.player == null) return;
        if (level.getBlockEntity(BlockPos.of(p.pos())) instanceof net.minecraft.world.level.block.entity.SignBlockEntity sign)
            //#if MC >= 26.3
            mc.player.openTextEdit(sign, p.front() ? net.minecraft.world.level.block.entity.SignTextSlot.FRONT
                    : net.minecraft.world.level.block.entity.SignTextSlot.BACK);
            //#else
            //$$ mc.player.openTextEdit(sign, p.front());
            //#endif
    }

    /** A lattice's sound beyond vanilla's pitch limits (D532): vanilla's handling, played at its real pitch. */
    static void onSound(gulliverblocks.network.EffectPayloads.Sound p) {
        ClientPacketListener connection = Minecraft.getInstance().getConnection();
        if (connection == null) return;
        WidePitch.playing(() -> {
            if (p.at() != null) connection.handleSoundEvent(p.at());
            else if (p.follow() != null) connection.handleSoundEntityEvent(p.follow());
        });
    }

    /** Particles a lattice level sent (D325): vanilla's handling, drawn at the lattice's size. */
    private static void onParticles(gulliverblocks.network.EffectPayloads.Particles p) {
        ClientPacketListener connection = Minecraft.getInstance().getConnection();
        if (connection == null) return;
        ScaledParticles.beginOwn((float) Math.scalb(1.0D, p.lattice()), true);
        try {
            connection.handleParticleEvent(p.packet());
        } finally {
            ScaledParticles.end();
        }
    }

    /** The home lattice of a scaled thing (D343): sized, boxed and drawn at it from now on. */
    private static void onHome(gulliverblocks.network.EntityPayloads.Home p) {
        net.minecraft.client.multiplayer.ClientLevel level = Minecraft.getInstance().level;
        net.minecraft.world.entity.Entity e = level == null ? null : level.getEntity(p.entity());
        if (e != null) gulliverblocks.matter.EntityItems.applyHome(e, p.lattice());
    }

    private static void onForget(LatticePayloads.Forget p) {
        ClientLatticeLevel level = LEVELS.get(p.key());
        if (level == null) return;
        ChunkPos pos = new ChunkPos(p.x(), p.z());
        level.getChunkSource().drop(pos);
        ClientSeams.changed();
        LevelLightEngine light = level.getChunkSource().getLightEngine();
        // Its light stays while a chunk beside it is drawn with it (D163).
        forgetLight(level, p.x(), p.z());
        for (int y = level.getMinSectionY(); y <= level.getMaxSectionY(); y++) light.updateSectionStatus(SectionPos.of(pos, y), true);
        LatticeRenderer.dropChunk(level, p.x(), p.z());
    }
}
