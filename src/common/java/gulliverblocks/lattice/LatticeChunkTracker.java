package gulliverblocks.lattice;

import gulliverblocks.GulliverBlocks;
import gulliverblocks.network.ChunkCodec;
import gulliverblocks.network.GBPayload;
import gulliverblocks.network.LatticeKey;
import gulliverblocks.network.LatticePayloads;
import gulliverblocks.network.LatticeTracking;
import gulliverblocks.platform.Services;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.chunk.LevelChunk;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.function.BiConsumer;

/**
 * Server half of P1 (DESIGN.md 15): sends every player the lattice chunks
 * with data inside their view distance (in world units), keeps them current
 * with block, section, block-entity and block-event packets, and forgets
 * them when they leave the range. Runs at the end of every server tick.
 *
 * Seam band chunks are sent too (flagged): the client draws only a tile's
 * own chunks but reads the bands for culling and smooth lighting at seams.
 */
public final class LatticeChunkTracker {
    /** New chunks sent per player per tick; the rest follow on later ticks. */
    static final int CHUNKS_PER_TICK = 24;
    /** Ticks between full range re-evaluations while the player stays in one world chunk. */
    static final int RESCAN_TICKS = 10;

    private static final Map<ServerPlayer, Viewer> VIEWERS = new WeakHashMap<>();
    /** Lattice positions written this tick, per level. */
    private static final Map<LatticeLevel, LongOpenHashSet> CHANGED = new IdentityHashMap<>();
    /** Test hook: when set, payloads go here instead of to the loader (self-test, no client attached). */
    private static @Nullable BiConsumer<ServerPlayer, GBPayload> sink;

    private LatticeChunkTracker() {}

    private static final class Viewer {
        @Nullable ServerLevel world;
        final Map<LatticeLevel, LongOpenHashSet> sent = new IdentityHashMap<>();
        long lastChunk = Long.MIN_VALUE;
        int lastView = -1;
        int age;
        boolean pending;
        /** Bytes of lattice chunk data this viewer may still be sent (the bandwidth cap, DESIGN.md 19). */
        long allowance;
        int allowanceTick = -1;
    }

    /** Bytes per tick the bandwidth cap allows one player. */
    static long bytesPerTick() {
        return gulliverblocks.GBConfig.INSTANCE.latticeBandwidthKB * 1024L / 20L;
    }

    /** One chunk a viewer is still to be sent. */
    private record Todo(LatticeLevel level, long chunk, double dist2) {
    }

    public static LatticeKey keyOf(LatticeLevel l) {
        return new LatticeKey(l.lattice(), l.tileX(), l.tileZ());
    }

    public static LatticePayloads.Shape shapeOf(LatticeLevel l) {
        LatticeGeometry g = l.geometry();
        return new LatticePayloads.Shape(g.minY(), g.height(), g.logicalHeight(), g.yOffset());
    }

    // ------------------------------------------------------------------ hooks

    /** A lattice level's chunk took a new block state (MixinLevelChunkTrack). */
    public static void onBlockChanged(LatticeLevel l, BlockPos pos) {
        CHANGED.computeIfAbsent(l, x -> new LongOpenHashSet()).add(pos.asLong());
    }

    /** A block event ran in a lattice level (MixinServerLevelTrack): tell everyone who sees its chunk. */
    public static void onBlockEvent(LatticeLevel l, BlockPos pos, Block block, int b0, int b1) {
        long chunk = ChunkPos.pack(pos.getX() >> 4, pos.getZ() >> 4);
        GBPayload p = new LatticePayloads.BlockEvent(keyOf(l), pos.asLong(), BuiltInRegistries.BLOCK.getId(block), b0, b1);
        for (Map.Entry<ServerPlayer, Viewer> e : VIEWERS.entrySet()) {
            LongOpenHashSet sent = e.getValue().sent.get(l);
            if (sent != null && sent.contains(chunk)) send(e.getKey(), p);
        }
    }

    /** Breaking progress in a lattice level (MixinServerLevelTrack): to everyone who sees the block's chunk (14.5). */
    public static void onDestroyProgress(LatticeLevel l, int id, BlockPos pos, int progress) {
        long chunk = ChunkPos.pack(pos.getX() >> 4, pos.getZ() >> 4);
        GBPayload p = new LatticePayloads.BlockDestruction(keyOf(l), id, pos.asLong(), progress);
        // A piece being chipped off a coarser block (D243) lies in a lattice chunk nobody may have been sent yet:
        // players near the spot get its crack too (vanilla sends cracks within 32 blocks).
        double s = Math.scalb(1.0D, l.lattice());
        double wx = (l.toAbsX(pos.getX()) + 0.5D) * s, wy = (l.geometry().toAbsY(pos.getY()) + 0.5D) * s, wz = (l.toAbsZ(pos.getZ()) + 0.5D) * s;
        for (Map.Entry<ServerPlayer, Viewer> e : VIEWERS.entrySet()) {
            LongOpenHashSet sent = e.getValue().sent.get(l);
            ServerPlayer viewer = e.getKey();
            boolean near = viewer.level() == l.parent() && viewer.distanceToSqr(wx, wy, wz) < 32.0D * 32.0D;
            if ((sent != null && sent.contains(chunk)) || near) send(viewer, p);
        }
    }

    /** A level event in a lattice level (MixinServerLevelTrack): to everyone who sees its chunk (6.7). */
    public static void onLevelEvent(LatticeLevel l, int event, BlockPos pos, int data) {
        long chunk = ChunkPos.pack(pos.getX() >> 4, pos.getZ() >> 4);
        GBPayload p = new LatticePayloads.LevelEvent(keyOf(l), event, pos.asLong(), data);
        for (Map.Entry<ServerPlayer, Viewer> e : VIEWERS.entrySet()) {
            LongOpenHashSet sent = e.getValue().sent.get(l);
            if (sent != null && sent.contains(chunk)) send(e.getKey(), p);
        }
    }

    /**
     * The light engine of a lattice level changed a section (MixinServerChunkCacheTrack; any thread). The
     * section may lie in a chunk without data: light crosses chunk borders (D163).
     */
    public static void onLightChanged(LatticeLevel l, net.minecraft.world.level.LightLayer layer, SectionPos pos) {
        LIGHT_CHANGED.add(new LightChange(l, layer, pos.asLong()));
    }

    private record LightChange(LatticeLevel level, net.minecraft.world.level.LightLayer layer, long section) {
    }

    private static final java.util.Set<LightChange> LIGHT_CHANGED = java.util.concurrent.ConcurrentHashMap.newKeySet();

    /** Whether a viewer has the chunk or one of the eight around it (then it keeps that column's light). */
    private static boolean seesLightOf(LongOpenHashSet sent, int cx, int cz) {
        for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) if (sent.contains(ChunkPos.pack(cx + dx, cz + dz))) return true;
        return false;
    }

    /**
     * Lattice chunks without data are never saved (MixinChunkMap), so after a restart the columns around a
     * chunk are made anew (also whenever they were unloaded) and lack the block light that had crossed the
     * border, and vanilla lets no light into a new column from an old one. Whenever a chunk is sent, the
     * dark cells just across the border from a lit cell are checked again, which makes the light engine
     * pull the light in (D163); where the light is already there this only reads.
     */
    private static void pullBorderLight(LatticeLevel l, int cx, int cz) {
        var engine = l.getLightEngine();
        var block = engine.getLayerListener(net.minecraft.world.level.LightLayer.BLOCK);
        BlockPos.MutableBlockPos in = new BlockPos.MutableBlockPos(), out = new BlockPos.MutableBlockPos();
        int x0 = cx << 4, z0 = cz << 4;
        for (int sy = engine.getMinLightSection(); sy < engine.getMaxLightSection(); sy++) {
            var data = block.getDataLayerData(SectionPos.of(cx, sy, cz));
            if (data == null || data.isEmpty()) continue;
            for (int y = sy << 4; y < (sy << 4) + 16; y++) {
                for (int a = 0; a < 16; a++) {
                    for (int side = 0; side < 4; side++) {
                        switch (side) {
                            case 0 -> { in.set(x0, y, z0 + a); out.set(x0 - 1, y, z0 + a); }
                            case 1 -> { in.set(x0 + 15, y, z0 + a); out.set(x0 + 16, y, z0 + a); }
                            case 2 -> { in.set(x0 + a, y, z0); out.set(x0 + a, y, z0 - 1); }
                            default -> { in.set(x0 + a, y, z0 + 15); out.set(x0 + a, y, z0 + 16); }
                        }
                        int here = block.getLightValue(in);
                        if (here > 1 && block.getLightValue(out) < here - 1) engine.checkBlock(out);
                    }
                }
            }
        }
    }

    /** A column without data whose whole light is sent (again) once the light engine has had time to load it. */
    private record LateLight(LatticeLevel level, long chunk, int due) {
    }

    private static final List<LateLight> LATE_LIGHT = new ArrayList<>();
    static final int LATE_LIGHT_TICKS = 10;

    private static final List<LateLight> LATE_PULL = new ArrayList<>();

    private static void flushLateLight(MinecraftServer server) {
        int now = server.getTickCount();
        for (var it = LATE_PULL.iterator(); it.hasNext(); ) {
            LateLight late = it.next();
            if (late.due() > now) continue;
            it.remove();
            pullBorderLight(late.level(), ChunkPos.getX(late.chunk()), ChunkPos.getZ(late.chunk()));
        }
        if (LATE_LIGHT.isEmpty()) return;
        for (var it = LATE_LIGHT.iterator(); it.hasNext(); ) {
            LateLight late = it.next();
            if (late.due() > now) continue;
            it.remove();
            LatticeLevel l = late.level();
            int cx = ChunkPos.getX(late.chunk()), cz = ChunkPos.getZ(late.chunk());
            GBPayload payload = null;
            for (Map.Entry<ServerPlayer, Viewer> e : VIEWERS.entrySet()) {
                LongOpenHashSet sent = e.getValue().sent.get(l);
                // A column that has become a chunk of its own was sent with its light.
                if (sent == null || sent.contains(late.chunk()) || !seesLightOf(sent, cx, cz)) continue;
                if (payload == null) payload = lightPayload(l, keyOf(l), cx, cz, null, null);
                if (payload == null) break;
                send(e.getKey(), payload);
            }
        }
    }

    private static void flushLight() {
        if (LIGHT_CHANGED.isEmpty()) return;
        List<LightChange> work = new ArrayList<>(LIGHT_CHANGED);
        work.forEach(LIGHT_CHANGED::remove);
        if (VIEWERS.isEmpty()) return;
        // Per level and chunk column: the changed sections of each layer.
        Map<LatticeLevel, Long2ObjectOpenHashMap<java.util.BitSet[]>> byChunk = new IdentityHashMap<>();
        for (LightChange c : work) {
            LatticeLevel l = c.level();
            int index = SectionPos.y(c.section()) - l.getLightEngine().getMinLightSection();
            if (index < 0 || index >= l.getLightEngine().getLightSectionCount()) continue;
            java.util.BitSet[] bits = byChunk.computeIfAbsent(l, x -> new Long2ObjectOpenHashMap<>())
                    .computeIfAbsent(ChunkPos.pack(SectionPos.x(c.section()), SectionPos.z(c.section())), x -> new java.util.BitSet[]{new java.util.BitSet(), new java.util.BitSet()});
            bits[c.layer() == net.minecraft.world.level.LightLayer.SKY ? 0 : 1].set(index);
        }
        for (var le : byChunk.entrySet()) {
            LatticeLevel l = le.getKey();
            LatticeKey key = keyOf(l);
            for (var ce : le.getValue().long2ObjectEntrySet()) {
                int cx = ChunkPos.getX(ce.getLongKey()), cz = ChunkPos.getZ(ce.getLongKey());
                GBPayload payload = null;
                for (Map.Entry<ServerPlayer, Viewer> e : VIEWERS.entrySet()) {
                    LongOpenHashSet sent = e.getValue().sent.get(l);
                    if (sent == null || !seesLightOf(sent, cx, cz)) continue;
                    if (payload == null) payload = lightPayload(l, key, cx, cz, ce.getValue()[0], ce.getValue()[1]);
                    if (payload == null) break;
                    send(e.getKey(), payload);
                }
            }
        }
    }

    private static @Nullable GBPayload lightPayload(LatticeLevel l, LatticeKey key, int cx, int cz, java.util.@Nullable BitSet sky,
                                                    java.util.@Nullable BitSet block) {
        try {
            return new LatticePayloads.Light(key, cx, cz, ChunkCodec.encodeLight(new ChunkPos(cx, cz), l.getLightEngine(), sky, block));
        } catch (RuntimeException e) {
            GulliverBlocks.LOGGER.warn("Couldn't encode lattice light {},{} of {}: {}", cx, cz, l.dimension().identifier(), e.toString());
            return null;
        }
    }

    public static void onTickEnd(MinecraftServer server) {
        flushChanges();
        flushLight();
        flushLateLight(server);
        for (ServerPlayer player : server.getPlayerList().getPlayers()) update(server, player);
    }

    public static void onServerStopped() {
        VIEWERS.clear();
        CHANGED.clear();
        LIGHT_CHANGED.clear();
        LATE_LIGHT.clear();
        LATE_PULL.clear();
    }

    // ------------------------------------------------------------------ range

    /** View distance of a player in world chunks, as vanilla's chunk map computes it. */
    static int viewDistance(MinecraftServer server, ServerPlayer player) {
        return Mth.clamp(player.requestedViewDistance(), 2, server.getPlayerList().getViewDistance());
    }

    /** Every lattice chunk with data, in any lattice level of {@code world}, that a viewer at (x, z) sees. */
    public static Map<LatticeLevel, LongArrayList> chunksInRange(ServerLevel world, double x, double z, int viewChunks) {
        Map<LatticeLevel, LongArrayList> out = new IdentityHashMap<>();
        LatticeWorld w = LatticeWorld.existing(world);
        if (w == null) return out;
        for (LatticeLevel l : w.latticeLevels()) {
            int k = l.lattice();
            LongArrayList list = new LongArrayList();
            for (var keys = l.index().chunks().iterator(); keys.hasNext(); ) {
                long key = keys.nextLong();
                int cx = ChunkPos.getX(key), cz = ChunkPos.getZ(key);
                if (LatticeTracking.inRange(k, l.toAbsChunkX(cx), l.toAbsChunkZ(cz), x, z, viewChunks)) list.add(key);
            }
            if (!list.isEmpty()) out.put(l, list);
        }
        return out;
    }

    private static void update(MinecraftServer server, ServerPlayer player) {
        Viewer v = VIEWERS.computeIfAbsent(player, p -> new Viewer());
        ServerLevel world = player.level();
        if (v.world != world) {
            // A new dimension: the client drops its lattice levels with its old level.
            v.sent.clear();
            v.world = world;
            v.lastChunk = Long.MIN_VALUE;
        }
        int view = viewDistance(server, player);
        long here = ChunkPos.pack(Mth.floor(player.getX()) >> 4, Mth.floor(player.getZ()) >> 4);
        if (!v.pending && here == v.lastChunk && view == v.lastView && ++v.age < RESCAN_TICKS) return;
        v.lastChunk = here;
        v.lastView = view;
        v.age = 0;
        v.pending = false;

        Map<LatticeLevel, LongArrayList> wanted = chunksInRange(world, player.getX(), player.getZ(), view);
        // Forget what left the range (or whose level is gone).
        for (var it = v.sent.entrySet().iterator(); it.hasNext(); ) {
            var e = it.next();
            LatticeLevel l = e.getKey();
            LongArrayList want = wanted.get(l);
            LongOpenHashSet keep = want == null ? new LongOpenHashSet() : new LongOpenHashSet(want);
            LatticeKey key = keyOf(l);
            for (var ki = e.getValue().iterator(); ki.hasNext(); ) {
                long c = ki.nextLong();
                if (!keep.contains(c)) {
                    send(player, new LatticePayloads.Forget(key, ChunkPos.getX(c), ChunkPos.getZ(c)));
                    ki.remove();
                }
            }
            if (e.getValue().isEmpty()) it.remove();
        }
        // Send what entered it, nearest first over all lattices, within the per-tick budget and the bandwidth
        // cap (19): a second's worth may go out at once, then bytesPerTick per tick; the farthest wait.
        int budget = gulliverblocks.GBConfig.INSTANCE.latticeChunksPerTick;
        int now = server.getTickCount();
        long burst = bytesPerTick() * 20L;
        v.allowance = v.allowanceTick < 0 ? burst : Math.min(burst, v.allowance + Math.max(0, now - v.allowanceTick) * bytesPerTick());
        v.allowanceTick = now;
        List<Todo> todo = new ArrayList<>();
        double px = player.getX(), pz = player.getZ();
        for (Map.Entry<LatticeLevel, LongArrayList> e : wanted.entrySet()) {
            LatticeLevel l = e.getKey();
            LongOpenHashSet sent = v.sent.computeIfAbsent(l, x -> new LongOpenHashSet());
            double span = LatticeTracking.chunkSpan(l.lattice());
            for (long c : e.getValue()) if (!sent.contains(c)) todo.add(new Todo(l, c, dist2(l, c, span, px, pz)));
        }
        todo.sort((a, b) -> Double.compare(a.dist2(), b.dist2()));
        for (Todo t : todo) {
            LatticeLevel l = t.level();
            long c = t.chunk();
            LongOpenHashSet sent = v.sent.get(l);
            if (budget <= 0 || v.allowance <= 0) {
                v.pending = true;
                break;
            }
            LevelChunk chunk = l.getChunkSource().getChunkNow(ChunkPos.getX(c), ChunkPos.getZ(c));
            if (chunk == null) {
                v.pending = true; // has data but isn't loaded yet; try again next tick
                continue;
            }
            LatticePayloads.Chunk p = chunkPayload(l, chunk, LatticeTracking.radius(l.lattice(), view));
            if (p == null) continue;
            send(player, p);
            v.allowance -= p.data().length;
            // The light of the eight columns around it that the player has no chunk for (D163).
            int cx = ChunkPos.getX(c), cz = ChunkPos.getZ(c);
            for (int dx = -1; dx <= 1; dx++) {
                for (int dz = -1; dz <= 1; dz++) {
                    if ((dx == 0 && dz == 0) || sent.contains(ChunkPos.pack(cx + dx, cz + dz))) continue;
                    // After a restart the column may not be loaded yet (a chunk read from disk doesn't need
                    // its neighbours); its saved light is only in the engine once it is.
                    try {
                        l.getChunkSource().getChunk(cx + dx, cz + dz, net.minecraft.world.level.chunk.status.ChunkStatus.LIGHT, true);
                    } catch (RuntimeException failed) {
                        continue;
                    }
                    // ... and the engine takes a loaded column's light on its own thread: send it again shortly.
                    LATE_LIGHT.add(new LateLight(l, ChunkPos.pack(cx + dx, cz + dz), server.getTickCount() + LATE_LIGHT_TICKS));
                    GBPayload light = lightPayload(l, keyOf(l), cx + dx, cz + dz, null, null);
                    if (light != null) send(player, light);
                }
            }
            // The chunk's own light may still be loading too: pull a little later.
            LATE_PULL.add(new LateLight(l, c, server.getTickCount() + LATE_LIGHT_TICKS));
            sent.add(c);
            budget--;
        }
    }

    private static double dist2(LatticeLevel l, long c, double span, double px, double pz) {
        double cx = (l.toAbsChunkX(ChunkPos.getX(c)) + 0.5D) * span - px;
        double cz = (l.toAbsChunkZ(ChunkPos.getZ(c)) + 0.5D) * span - pz;
        return cx * cx + cz * cz;
    }

    public static LatticePayloads.@Nullable Chunk chunkPayload(LatticeLevel l, LevelChunk chunk, int radius) {
        try {
            byte[] data = ChunkCodec.encode(chunk, l.getLightEngine(), l.registryAccess());
            ChunkPos chunkPos = chunk.getPos();
            return new LatticePayloads.Chunk(keyOf(l), shapeOf(l), radius, chunkPos.x(), chunkPos.z(), l.isBandChunk(chunkPos.x(), chunkPos.z()), data);
        } catch (RuntimeException e) {
            GulliverBlocks.LOGGER.warn("Couldn't encode lattice chunk {} of {}: {}", chunk.getPos(), l.dimension().identifier(), e.toString());
            return null;
        }
    }

    // ------------------------------------------------------------------ changes

    private static void flushChanges() {
        if (CHANGED.isEmpty()) return;
        List<Map.Entry<LatticeLevel, LongOpenHashSet>> work = new ArrayList<>(CHANGED.entrySet());
        CHANGED.clear();
        for (Map.Entry<LatticeLevel, LongOpenHashSet> e : work) {
            LatticeLevel l = e.getKey();
            wakeViewers(l, e.getValue());
            List<ServerPlayer> anyViewer = viewersOf(l);
            if (anyViewer.isEmpty()) continue;
            LatticeKey key = keyOf(l);
            // Group by section.
            Long2ObjectOpenHashMap<LongArrayList> bySection = new Long2ObjectOpenHashMap<>();
            for (long p : e.getValue()) bySection.computeIfAbsent(SectionPos.blockToSection(p), s -> new LongArrayList()).add(p);
            for (var se : bySection.long2ObjectEntrySet()) {
                long section = se.getLongKey();
                long chunk = ChunkPos.pack(SectionPos.x(section), SectionPos.z(section));
                List<ServerPlayer> viewers = viewersOf(l, chunk);
                if (viewers.isEmpty()) continue;
                LongArrayList positions = se.getValue();
                List<GBPayload> out = new ArrayList<>();
                if (positions.size() == 1) {
                    long p = positions.getLong(0);
                    out.add(new LatticePayloads.BlockUpdate(key, p, Block.getId(l.getBlockState(BlockPos.of(p)))));
                } else {
                    short[] rel = new short[positions.size()];
                    int[] states = new int[positions.size()];
                    for (int i = 0; i < rel.length; i++) {
                        BlockPos p = BlockPos.of(positions.getLong(i));
                        rel[i] = LatticePayloads.SectionUpdate.pack(p.getX(), p.getY(), p.getZ());
                        states[i] = Block.getId(l.getBlockState(p));
                    }
                    out.add(new LatticePayloads.SectionUpdate(key, section, rel, states));
                }
                for (long p : positions) {
                    BlockEntity be = l.getChunkSource().getChunkNow(SectionPos.x(section), SectionPos.z(section)) == null
                            ? null : l.getBlockEntity(BlockPos.of(p));
                    if (be == null || be.getUpdatePacket() == null) continue;
                    out.add(new LatticePayloads.BlockEntityData(key, p, BuiltInRegistries.BLOCK_ENTITY_TYPE.getId(be.getType()),
                            be.getUpdateTag(l.registryAccess())));
                }
                for (ServerPlayer player : viewers) for (GBPayload p : out) send(player, p);
            }
        }
    }

    /**
     * A block changed in a lattice chunk that a viewer in range doesn't have yet (the first scaled block placed
     * in a fresh area): that viewer's range is evaluated in this tick, not at its next rescan up to
     * {@link #RESCAN_TICKS} later, so the chunk goes out with the tick that made it, like a vanilla block
     * update (D290).
     */
    private static void wakeViewers(LatticeLevel l, LongOpenHashSet positions) {
        MinecraftServer server = l.getServer();
        int k = l.lattice();
        for (Map.Entry<ServerPlayer, Viewer> e : VIEWERS.entrySet()) {
            Viewer v = e.getValue();
            ServerPlayer player = e.getKey();
            if (v.pending || v.world != l.parent() || player.level() != l.parent()) continue;
            LongOpenHashSet sent = v.sent.get(l);
            int view = viewDistance(server, player);
            for (long p : positions) {
                int cx = BlockPos.getX(p) >> 4, cz = BlockPos.getZ(p) >> 4;
                if (sent != null && sent.contains(ChunkPos.pack(cx, cz))) continue;
                if (!LatticeTracking.inRange(k, l.toAbsChunkX(cx), l.toAbsChunkZ(cz), player.getX(), player.getZ(), view)) continue;
                v.pending = true;
                break;
            }
        }
    }

    private static List<ServerPlayer> viewersOf(LatticeLevel l) {
        List<ServerPlayer> out = new ArrayList<>();
        for (Map.Entry<ServerPlayer, Viewer> e : VIEWERS.entrySet()) if (e.getValue().sent.containsKey(l)) out.add(e.getKey());
        return out;
    }

    private static List<ServerPlayer> viewersOf(LatticeLevel l, long chunk) {
        List<ServerPlayer> out = new ArrayList<>();
        for (Map.Entry<ServerPlayer, Viewer> e : VIEWERS.entrySet()) {
            LongOpenHashSet sent = e.getValue().sent.get(l);
            if (sent != null && sent.contains(chunk)) out.add(e.getKey());
        }
        return out;
    }

    // ------------------------------------------------------------------ self-test hooks (no client attached)

    /** Routes every payload to {@code s} instead of the network (null restores the network). */
    public static void setSink(@Nullable BiConsumer<ServerPlayer, GBPayload> s) {
        sink = s;
    }

    /** The current test sink (to chain and restore). */
    public static @Nullable BiConsumer<ServerPlayer, GBPayload> sink() {
        return sink;
    }

    /** Self-test: sets what a viewer may still be sent, as if that many ticks had refilled an empty allowance. */
    public static void grant(ServerPlayer player, int ticks) {
        Viewer v = VIEWERS.computeIfAbsent(player, p -> new Viewer());
        v.allowance = Math.min(bytesPerTick() * 20L, ticks * bytesPerTick());
        v.allowanceTick = Integer.MAX_VALUE / 2;
        v.pending = true;
    }

    /** Runs one range update for a player that isn't in the player list (a self-test viewer). */
    public static void updateFor(MinecraftServer server, ServerPlayer player) {
        update(server, player);
    }

    /** Forgets a viewer completely (a self-test viewer going away). */
    public static void forget(ServerPlayer player) {
        VIEWERS.remove(player);
    }

    /** The lattice chunks currently sent to a player, per level (self-tests). */
    public static Map<LatticeLevel, LongOpenHashSet> sentTo(ServerPlayer player) {
        Viewer v = VIEWERS.get(player);
        return v == null ? Map.of() : v.sent;
    }

    /** Sends a payload to a player (to the test sink when one is set); a connectionless player without a sink gets nothing. */
    public static void deliver(ServerPlayer player, GBPayload payload) {
        if (sink == null && player.connection == null) return;
        send(player, payload);
    }

    /** Sends one player the current data of a lattice block entity (the sign it is about to edit, D321). */
    public static void sendBlockEntity(ServerPlayer player, LatticeLevel l, BlockPos pos) {
        BlockEntity be = l.getBlockEntity(pos);
        if (be == null || be.getUpdatePacket() == null) return;
        deliver(player, new LatticePayloads.BlockEntityData(keyOf(l), pos.asLong(), BuiltInRegistries.BLOCK_ENTITY_TYPE.getId(be.getType()),
                be.getUpdateTag(l.registryAccess())));
    }

    private static void send(ServerPlayer player, GBPayload payload) {
        BiConsumer<ServerPlayer, GBPayload> s = sink;
        if (s != null) s.accept(player, payload);
        else Services.platform().sendToPlayer(player, payload);
    }
}
