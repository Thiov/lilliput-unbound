package gulliverblocks.lattice;

import gulliverblocks.GBConfig;
import gulliverblocks.block.LatticeMarkerBlock;
import gulliverblocks.init.GBBlocks;
import gulliverblocks.lattice.octree.CellStore.Box;
import gulliverblocks.lattice.octree.CellStore.Write;
import gulliverblocks.lattice.octree.LatticeOctree;
import gulliverblocks.lattice.octree.LatticeOctree.Cell;
import gulliverblocks.lattice.octree.LatticeOctree.Info;
import gulliverblocks.lattice.octree.LatticeOctree.Kind;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * One world dimension with its lattice levels: the ownership octree over
 * them, the guard every vanilla write into a lattice level passes, and the
 * work deferred to the end of the server tick (repairs, coalescing).
 */
public final class LatticeWorld {
    private static final Map<ServerLevel, LatticeWorld> WORLDS = new WeakHashMap<>();
    /** Guard decisions on coarse lattices, recorded for the self-test's diagnostics. */
    public static final List<String> DEBUG = new ArrayList<>();

    private final ServerLevel level;
    private final int minLattice, maxLattice;
    /** Coarse lattices (k &gt; 0): one level each. */
    private final LatticeLevel[] coarse;
    /** Fine lattices (k &lt; 0): one level per occupied tile, keyed by ChunkPos.pack(tileX, tileZ) (DESIGN.md 5.3). */
    private final Long2ObjectOpenHashMap<LatticeLevel>[] tiles;
    private final LatticeGeometry[] geometries;
    private final LevelCellStore store;
    private final LatticeOctree<BlockState> octree;
    private final LinkedHashSet<Cell> dirty = new LinkedHashSet<>();
    private final List<Repair> repairs = new ArrayList<>();
    private int splitsLeft;

    private record Repair(Cell cell, boolean wasSplit) {
    }

    @SuppressWarnings("unchecked")
    private LatticeWorld(ServerLevel level) {
        this.level = level;
        this.minLattice = GBConfig.INSTANCE.minLattice;
        this.maxLattice = GBConfig.INSTANCE.maxLattice;
        this.coarse = new LatticeLevel[maxLattice + 1];
        this.tiles = new Long2ObjectOpenHashMap[-minLattice + 1];
        for (int i = 0; i < tiles.length; i++) tiles[i] = new Long2ObjectOpenHashMap<>();
        this.geometries = new LatticeGeometry[maxLattice - minLattice + 1];
        for (int k = minLattice; k <= maxLattice; k++) {
            if (k != 0) geometries[k - minLattice] = LatticeGeometry.compute(level.dimensionType(), k);
        }
        this.store = new LevelCellStore(this);
        this.octree = new LatticeOctree<>(store);
        this.splitsLeft = GBConfig.INSTANCE.splitsPerTick;
    }

    /** The lattice world of a world dimension. Lattice levels themselves have none. */
    public static LatticeWorld of(ServerLevel level) {
        if (level instanceof LatticeLevel l) level = l.parent();
        return WORLDS.computeIfAbsent(level, LatticeWorld::new);
    }

    static @Nullable LatticeWorld existing(ServerLevel level) {
        return WORLDS.get(level);
    }

    static Iterable<LatticeWorld> all() {
        return List.copyOf(WORLDS.values());
    }

    static void clearAll() {
        WORLDS.clear();
    }

    public ServerLevel level() {
        return level;
    }

    public int minLattice() {
        return minLattice;
    }

    public int maxLattice() {
        return maxLattice;
    }

    public LatticeOctree<BlockState> octree() {
        return octree;
    }

    public @Nullable LatticeGeometry geometry(int k) {
        if (k < minLattice || k > maxLattice || k == 0) return null;
        return geometries[k - minLattice];
    }

    /** The level of a coarse lattice (k &gt; 0), or null. Fine lattices have tiles ({@link #tile}). */
    public @Nullable LatticeLevel lattice(int k) {
        if (k <= 0 || k > maxLattice) return null;
        return coarse[k];
    }

    public @Nullable LatticeLevel tile(int k, int tileX, int tileZ) {
        if (k >= 0 || k < minLattice) return null;
        return tiles[-k].get(ChunkPos.pack(tileX, tileZ));
    }

    /** The level holding an absolute lattice cell's column (its tile for a fine lattice), or null. */
    public @Nullable LatticeLevel tileAt(int k, int absX, int absZ) {
        return k > 0 ? lattice(k) : tile(k, LatticeLevel.tileOf(absX), LatticeLevel.tileOf(absZ));
    }

    /** The coarse lattice level, created on first use. Null when this dimension can't have lattice k. */
    public @Nullable LatticeLevel latticeOrCreate(int k) {
        LatticeLevel l = lattice(k);
        if (l != null || k <= 0 || k > maxLattice) return l;
        LatticeGeometry g = geometries[k - minLattice];
        if (g == null) return null;
        l = LatticeLevels.create(level, new LatticeIndex(level.dimension(), g, 0, 0));
        coarse[k] = l;
        return l;
    }

    /** The level holding an absolute cell, created on first use (null when lattice k can't exist here). */
    public @Nullable LatticeLevel levelOrCreate(int k, int absX, int absZ) {
        if (k > 0) return latticeOrCreate(k);
        if (k == 0 || k < minLattice) return null;
        int tx = LatticeLevel.tileOf(absX), tz = LatticeLevel.tileOf(absZ);
        LatticeLevel t = tile(k, tx, tz);
        if (t != null) return t;
        LatticeGeometry g = geometries[k - minLattice];
        if (g == null) return null;
        t = LatticeLevels.create(level, new LatticeIndex(level.dimension(), g, tx, tz));
        tiles[-k].put(ChunkPos.pack(tx, tz), t);
        initBands(t);
        return t;
    }

    /** Adopts a lattice level loaded from disk at server start. */
    void adopt(LatticeLevel l) {
        int k = l.lattice();
        if (k < minLattice || k > maxLattice) return;
        if (k > 0) coarse[k] = l;
        else tiles[-k].put(ChunkPos.pack(l.tileX(), l.tileZ()), l);
    }

    List<LatticeLevel> latticeLevels() {
        List<LatticeLevel> out = new ArrayList<>();
        for (int k = minLattice; k < 0; k++) out.addAll(tiles[-k].values());
        for (int k = 1; k <= maxLattice; k++) if (coarse[k] != null) out.add(coarse[k]);
        return out;
    }

    /** Every tile of a fine lattice. */
    public List<LatticeLevel> tiles(int k) {
        if (k >= 0 || k < minLattice) return List.of();
        return List.copyOf(tiles[-k].values());
    }

    // ------------------------------------------------------------------ seam bands (DESIGN.md 5.3)

    /** A write into a band is the owning tile's: forward it there (through that tile's own guard). */
    boolean forwardBandWrite(LatticeLevel l, BlockPos pos, BlockState state, int flags, int limit) {
        int ax = l.toAbsX(pos.getX()), az = l.toAbsZ(pos.getZ());
        LatticeLevel owner = levelOrCreate(l.lattice(), ax, az);
        if (owner == null || owner == l) return false;
        return owner.setBlock(owner.levelPos(ax, l.geometry().toAbsY(pos.getY()), az), state, flags, limit);
    }

    /** An own cell near a tile edge changed: update the copies in the neighbouring tiles' bands. */
    void mirrorToNeighbours(LatticeLevel l, BlockPos pos, BlockState state) {
        int ax = l.toAbsX(pos.getX()), az = l.toAbsZ(pos.getZ()), ay = l.geometry().toAbsY(pos.getY());
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                if (dx == 0 && dz == 0) continue;
                LatticeLevel n = tile(l.lattice(), l.tileX() + dx, l.tileZ() + dz);
                if (n != null && n.reaches(ax, az)) n.mirrorWrite(n.levelPos(ax, ay, az), state);
            }
        }
    }

    /** A new tile copies its neighbours' border rows into its bands. */
    private void initBands(LatticeLevel t) {
        int k = t.lattice();
        int half = LatticeLevel.HALF_CHUNKS;
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                if (dx == 0 && dz == 0) continue;
                LatticeLevel n = tile(k, t.tileX() + dx, t.tileZ() + dz);
                if (n == null) continue;
                for (long key : n.index().chunks().toLongArray()) {
                    int cx = ChunkPos.getX(key), cz = ChunkPos.getZ(key);
                    if (n.isBandChunk(cx, cz)) continue;
                    // The same chunk in t's local chunk coordinates.
                    int tcx = cx + ((n.tileX() - t.tileX()) << (LatticeLevel.TILE_BITS - 4));
                    int tcz = cz + ((n.tileZ() - t.tileZ()) << (LatticeLevel.TILE_BITS - 4));
                    if (tcx < -half - 1 || tcx > half || tcz < -half - 1 || tcz > half || !t.isBandChunk(tcx, tcz)) continue;
                    copyChunk(n, cx, cz, t);
                }
            }
        }
    }

    private static void copyChunk(LatticeLevel from, int cx, int cz, LatticeLevel to) {
        LevelChunk chunk = from.getChunk(cx, cz);
        for (int si = 0; si < chunk.getSectionsCount(); si++) {
            LevelChunkSection section = chunk.getSection(si);
            if (section.hasOnlyAir()) continue;
            int baseY = chunk.getSectionYFromSectionIndex(si) << 4;
            for (int x = 0; x < 16; x++)
                for (int y = 0; y < 16; y++)
                    for (int z = 0; z < 16; z++) {
                        BlockState st = section.getBlockState(x, y, z);
                        if (st.isAir()) continue;
                        int ax = from.toAbsX((cx << 4) + x), az = from.toAbsZ((cz << 4) + z);
                        int ay = from.geometry().toAbsY(baseY + y);
                        to.mirrorWrite(to.levelPos(ax, ay, az), st);
                    }
        }
    }

    /** Band copies that differ from their owner's cells, within a world box (self-checks). */
    public List<String> verifyBands(Box box) {
        List<String> out = new ArrayList<>();
        for (int k = minLattice; k < 0; k++) {
            for (LatticeLevel t : tiles(k)) {
                for (long key : t.index().chunks().toLongArray()) {
                    int cx = ChunkPos.getX(key), cz = ChunkPos.getZ(key);
                    if (!t.isBandChunk(cx, cz)) continue;
                    LevelChunk chunk = t.getChunk(cx, cz);
                    for (int si = 0; si < chunk.getSectionsCount(); si++) {
                        if (chunk.getSection(si).hasOnlyAir()) continue;
                        int baseY = chunk.getSectionYFromSectionIndex(si) << 4;
                        for (int x = 0; x < 16; x++)
                            for (int y = 0; y < 16; y++)
                                for (int z = 0; z < 16; z++) {
                                    int lx = (cx << 4) + x, lz = (cz << 4) + z;
                                    if (!t.isBand(lx, lz)) continue;
                                    BlockState copy = chunk.getSection(si).getBlockState(x, y, z);
                                    int ax = t.toAbsX(lx), az = t.toAbsZ(lz), ay = t.geometry().toAbsY(baseY + y);
                                    BlockState real = store.get(k, ax, ay, az);
                                    if (copy != real) out.add("band copy " + copy + " != " + real + " at " + new Cell(k, ax, ay, az));
                                }
                    }
                }
            }
        }
        return out;
    }

    // ------------------------------------------------------------------ operations (commands, tools)

    /** Places with the octree's rules; null when done, else the reason. */
    public @Nullable String place(int k, int x, int y, int z, BlockState state, boolean force) {
        return octree.place(k, x, y, z, state, force);
    }

    public @Nullable String remove(int k, int x, int y, int z) {
        return octree.remove(k, x, y, z);
    }

    public Info<BlockState> classify(int k, int x, int y, int z) {
        return octree.classify(k, x, y, z);
    }

    public List<String> verify(Box box) {
        return octree.verify(box);
    }

    /** World box written since the last call (for self-checks). */
    public @Nullable Box takeTouched() {
        Box b = store.touched;
        store.touched = null;
        return b;
    }

    // ------------------------------------------------------------------ the guard

    /**
     * A write into a lattice level by anything but the octree (vanilla block
     * logic running there). It goes through when the lattice owns the cell.
     * Fine content may also claim a cell covered by coarse air: the air is
     * split down to make room (DESIGN.md 6.5, flow-driven splitting). A big
     * block may appear only where its whole volume is empty.
     */
    boolean vanillaWrite(LatticeLevel l, BlockPos pos, BlockState state, int flags, int limit) {
        if (LatticeMarkerBlock.is(state)) return false;
        int k = l.lattice();
        int x = l.toAbsX(pos.getX()), y = l.geometry().toAbsY(pos.getY()), z = l.toAbsZ(pos.getZ());
        if (!l.geometry().holdsAbsY(y)) return false;
        Cell cell = new Cell(k, x, y, z);
        if (k < 0) {
            Cell parent = cell.ancestor(k + 1);
            if (store.isSplit(store.get(parent.k(), parent.x(), parent.y(), parent.z()))) {
                if (LatticeMarkerBlock.is(l.getBlockState(pos))) return false;
                boolean ok = l.rawSetBlock(pos, state, flags, limit);
                if (ok) dirty.add(cell);
                return ok;
            }
            if (state.isAir()) return false;
            Info<BlockState> info = octree.classify(k, x, y, z);
            if (info.kind() != Kind.COVERED || info.owner().k() > 0 || !info.state().isAir()) return false;
            int splits = info.owner().k() - k;
            if (splitsLeft < splits) return false;
            splitsLeft -= splits;
            for (int j = info.owner().k(); j > k; j--) octree.split(cell.ancestor(j), store.air());
            boolean ok = l.rawSetBlock(pos, state, flags, limit);
            dirty.add(cell);
            return ok;
        }
        BlockState cur = l.readStored(pos.getX(), pos.getY(), pos.getZ());
        if (gulliverblocks.debug.SelfTest.ENABLED && DEBUG.size() < 40) DEBUG.add(cell + " " + cur + " -> " + state);
        if (!cur.isAir()) {
            boolean ok = l.rawSetBlock(pos, state, flags, limit);
            if (ok && state.isAir()) uncover(cell);
            return ok;
        }
        if (state.isAir()) return false;
        if (octree.coarseOwner(cell) != null || !volumeEmpty(cell)) return false;
        Box vol = cell.box();
        for (int wx = vol.minX(); wx < vol.maxX(); wx++)
            for (int wy = vol.minY(); wy < vol.maxY(); wy++)
                for (int wz = vol.minZ(); wz < vol.maxZ(); wz++) store.set(0, wx, wy, wz, store.cover(), Write.PLACE);
        return l.rawSetBlock(pos, state, flags, limit);
    }

    private boolean volumeEmpty(Cell big) {
        Box vol = big.box();
        boolean[] empty = {true};
        for (int j = big.k() - 1; j >= 1 && empty[0]; j--) {
            store.forEachStored(j, vol, (x, y, z, st) -> empty[0] = false);
        }
        for (int wx = vol.minX(); wx < vol.maxX() && empty[0]; wx++)
            for (int wy = vol.minY(); wy < vol.maxY() && empty[0]; wy++)
                for (int wz = vol.minZ(); wz < vol.maxZ() && empty[0]; wz++)
                    if (!store.inRange(0, wx, wy, wz) || !store.get(0, wx, wy, wz).isAir()) empty[0] = false;
        return empty[0];
    }

    private void uncover(Cell big) {
        Box vol = big.box();
        for (int wx = vol.minX(); wx < vol.maxX(); wx++)
            for (int wy = vol.minY(); wy < vol.maxY(); wy++)
                for (int wz = vol.minZ(); wz < vol.maxZ(); wz++)
                    if (store.isCover(store.get(0, wx, wy, wz))) store.set(0, wx, wy, wz, store.air(), Write.PLACE);
    }

    // ------------------------------------------------------------------ repairs and the end of the tick

    /** A marker was overwritten by something other than the octree (a command, a mod, a direct chunk write). */
    public static void onMarkerOverwritten(ServerLevel where, BlockPos pos, BlockState old) {
        of(where).markerOverwritten(where, pos, old);
    }

    private void markerOverwritten(ServerLevel where, BlockPos pos, BlockState old) {
        if (where instanceof LatticeLevel l) {
            if (old.getBlock() != GBBlocks.SPLIT || l.isBand(pos.getX(), pos.getZ())) return;
            repairs.add(new Repair(new Cell(l.lattice(), l.toAbsX(pos.getX()), l.geometry().toAbsY(pos.getY()), l.toAbsZ(pos.getZ())), true));
        } else {
            repairs.add(new Repair(new Cell(0, pos.getX(), pos.getY(), pos.getZ()), old.getBlock() == GBBlocks.SPLIT));
        }
    }

    void endOfTick() {
        splitsLeft = GBConfig.INSTANCE.splitsPerTick;
        settle();
    }

    /** Runs the deferred repairs and coalescing now (the end of every tick does it too). */
    public void settle() {
        if (repairs.isEmpty() && dirty.isEmpty()) return;
        List<Repair> todo = List.copyOf(repairs);
        repairs.clear();
        for (Repair r : todo) octree.repairOverwritten(r.cell(), r.wasSplit());
        List<Cell> cells = new ArrayList<>(dirty);
        dirty.clear();
        cells.sort(Comparator.comparingInt(Cell::k));
        for (Cell c : cells) octree.coalesce(c);
    }
}
