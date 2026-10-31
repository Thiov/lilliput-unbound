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
import net.minecraft.util.ProblemReporter;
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

    private ClientLattices() {}

    public static void init() {
        GBNetwork.setClientHandler(ClientLattices::handle);
    }

    /** The client lattice levels (golden-image harness, debug). */
    public static List<ClientLatticeLevel> levels() {
        return new ArrayList<>(LEVELS.values());
    }

    private static boolean syncOwner() {
        ClientLevel now = Minecraft.getInstance().level;
        if (now != owner) {
            LatticeRenderer.clear();
            LEVELS.clear();
            owner = now;
        }
        return owner != null;
    }

    // ------------------------------------------------------------------ ticking

    /** Once per client tick (MixinMinecraftLattice): storage centres, light, block-entity tickers, meshing. */
    public static void tick() {
        LatticeGoldenImages.tick();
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
            else if (payload instanceof LatticePayloads.Forget p) onForget(p);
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
        }
        level.growRadius(p.radius());
        if (mc.player != null) level.centreOn(mc.player.getX(), mc.player.getZ());
        ClientboundLevelChunkWithLightPacket packet = ChunkCodec.decode(p.data(), connection.registryAccess());
        LevelChunk chunk = level.getChunkSource().replaceWithPacketData(p.x(), p.z(), packet.chunkData());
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

    private static void onBlock(LatticePayloads.BlockUpdate p) {
        ClientLatticeLevel level = LEVELS.get(p.key());
        if (level != null) level.setServerVerifiedBlockState(BlockPos.of(p.pos()), Block.stateById(p.state()), Block.UPDATE_ALL_IMMEDIATE);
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
    }

    private static void onBlockEntity(LatticePayloads.BlockEntityData p) {
        ClientLatticeLevel level = LEVELS.get(p.key());
        if (level == null || p.tag() == null) return;
        BlockEntityType<?> type = BuiltInRegistries.BLOCK_ENTITY_TYPE.byId(p.blockEntityType());
        if (type == null) return;
        level.getBlockEntity(BlockPos.of(p.pos()), type).ifPresent(be ->
                be.loadWithComponents(TagValueInput.create(ProblemReporter.DISCARDING, level.registryAccess(), p.tag())));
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

    private static void onForget(LatticePayloads.Forget p) {
        ClientLatticeLevel level = LEVELS.get(p.key());
        if (level == null) return;
        ChunkPos pos = new ChunkPos(p.x(), p.z());
        level.getChunkSource().drop(pos);
        LevelLightEngine light = level.getChunkSource().getLightEngine();
        light.setLightEnabled(pos, false);
        for (int y = light.getMinLightSection(); y < light.getMaxLightSection(); y++) {
            SectionPos sp = SectionPos.of(pos, y);
            light.queueSectionData(LightLayer.BLOCK, sp, null);
            light.queueSectionData(LightLayer.SKY, sp, null);
        }
        for (int y = level.getMinSectionY(); y <= level.getMaxSectionY(); y++) light.updateSectionStatus(SectionPos.of(pos, y), true);
        LatticeRenderer.dropChunk(level, p.x(), p.z());
    }
}
