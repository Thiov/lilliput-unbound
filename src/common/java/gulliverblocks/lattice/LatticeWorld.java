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
    /** Fine lattices taller than a level (D100): their pages, null for every other k (whose geometry is set). */
    private final LatticePages[] pages;
    /** Pages of the paged lattices: per tile ChunkPos.pack(tileX, tileZ), one level per page (null until created). */
    private final Long2ObjectOpenHashMap<LatticeLevel[]>[] pageTiles;
    private final LevelCellStore store;
    private final LatticeOctree<BlockState> octree;
    private final LinkedHashSet<Cell> dirty = new LinkedHashSet<>();
    /** Split cells whose aggregate (6.2) must be recomputed. */
    private final LinkedHashSet<Cell> splitDirty = new LinkedHashSet<>();
    /** Fine cells around which the cover shell must be recomputed. */
    private final LinkedHashSet<Cell> shellDirty = new LinkedHashSet<>();
    /** Real cells whose covers (world covers of big blocks, fine covers) must show their new slice. */
    private final LinkedHashSet<Cell> ownerDirty = new LinkedHashSet<>();
    /** What empty cells of coarse lattices present (the aggregate of the finer content inside), cached. */
    private final java.util.HashMap<Cell, BlockState> coarseViews = new java.util.HashMap<>();
    /** Aggregate shapes of split cells, by kind (Seams.Kind ordinal). */
    private final java.util.HashMap<Cell, net.minecraft.world.phys.shapes.VoxelShape[]> shapes = new java.util.HashMap<>();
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
        this.pages = new LatticePages[-minLattice + 1];
        this.pageTiles = new Long2ObjectOpenHashMap[-minLattice + 1];
        for (int i = 0; i < pageTiles.length; i++) pageTiles[i] = new Long2ObjectOpenHashMap<>();
        for (int k = minLattice; k <= maxLattice; k++) {
            if (k != 0) geometries[k - minLattice] = LatticeGeometry.compute(level.dimensionType(), k);
            if (k < 0 && geometries[k - minLattice] == null) pages[-k] = LatticeGeometry.pages(level.dimensionType(), k);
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

    /** The vertical pages of fine lattice k, or null when it fits one level or isn't enabled (D100). */
    public @Nullable LatticePages pages(int k) {
        if (k >= 0 || k < minLattice) return null;
        return pages[-k];
    }

    /** Page n of a paged lattice's tile, or null; for an unpaged lattice the tile itself when n is -1. */
    public @Nullable LatticeLevel tile(int k, int tileX, int tileZ, int page) {
        LatticePages p = pages(k);
        if (p == null) return page < 0 ? tile(k, tileX, tileZ) : null;
        if (page < 0 || page >= p.count()) return null;
        LatticeLevel[] col = pageTiles[-k].get(ChunkPos.pack(tileX, tileZ));
        return col == null ? null : col[page];
    }

    /** The level owning an absolute cell (its tile, and page for a paged lattice), or null. */
    public @Nullable LatticeLevel tileAt(int k, int absX, int absY, int absZ) {
        LatticePages p = pages(k);
        if (p == null) return tileAt(k, absX, absZ);
        if (!p.holds(absY)) return null;
        return tile(k, LatticeLevel.tileOf(absX), LatticeLevel.tileOf(absZ), p.pageOf(absY));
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
        relinkLight();
        initBands(t);
        return t;
    }

    /**
     * The level owning an absolute cell, created on first use (null when lattice
     * k can't exist here). For a paged lattice the page of absY (D100, geometry
     * {@link LatticeGeometry#forPage}); otherwise as {@link #levelOrCreate(int, int, int)}.
     */
    public @Nullable LatticeLevel levelOrCreate(int k, int absX, int absY, int absZ) {
        LatticePages p = pages(k);
        if (p == null) return levelOrCreate(k, absX, absZ);
        if (!p.holds(absY)) return null;
        int tx = LatticeLevel.tileOf(absX), tz = LatticeLevel.tileOf(absZ), n = p.pageOf(absY);
        LatticeLevel[] col = pageTiles[-k].computeIfAbsent(ChunkPos.pack(tx, tz), c -> new LatticeLevel[p.count()]);
        if (col[n] != null) return col[n];
        LatticeGeometry g = LatticeGeometry.forPage(level.dimensionType(), p, n);
        LatticeLevel t = LatticeLevels.create(level, new LatticeIndex(level.dimension(), g, tx, tz, n));
        col[n] = t;
        relinkLight();
        initBands(t);
        return t;
    }

    /** Adopts a lattice level loaded from disk at server start. */
    void adopt(LatticeLevel l) {
        int k = l.lattice();
        if (k < minLattice || k > maxLattice) return;
        if (k > 0) {
            coarse[k] = l;
            return;
        }
        LatticePages p = pages[-k];
        if (p == null) {
            if (l.page() < 0) tiles[-k].put(ChunkPos.pack(l.tileX(), l.tileZ()), l);
            relinkLight();
            return;
        }
        if (l.page() < 0 || l.page() >= p.count()) return;
        pageTiles[-k].computeIfAbsent(ChunkPos.pack(l.tileX(), l.tileZ()), c -> new LatticeLevel[p.count()])[l.page()] = l;
        relinkLight();
    }

    /**
     * Gives every fine level its coarser fine tiles (one per lattice: a tile of
     * lattice k lies inside one tile of every coarser lattice) for the light
     * thread, which can't use the tile maps (seam/LightView, D150). Paged
     * lattices are not linked as parents.
     */
    private void relinkLight() {
        for (int k = minLattice; k < -1; k++) {
            for (LatticeLevel l : tiles(k)) {
                LatticeLevel[] parents = new LatticeLevel[-k];
                for (int j = k + 1; j < 0; j++) {
                    if (pages[-j] == null) parents[-j] = tile(j, l.tileX() >> (j - k), l.tileZ() >> (j - k));
                }
                l.lightParents(parents);
            }
        }
    }

    List<LatticeLevel> latticeLevels() {
        List<LatticeLevel> out = new ArrayList<>();
        for (int k = minLattice; k < 0; k++) {
            out.addAll(tiles[-k].values());
            for (LatticeLevel[] col : pageTiles[-k].values()) for (LatticeLevel l : col) if (l != null) out.add(l);
        }
        for (int k = 1; k <= maxLattice; k++) if (coarse[k] != null) out.add(coarse[k]);
        return out;
    }

    /** Every tile of a fine lattice. */
    public List<LatticeLevel> tiles(int k) {
        if (k >= 0 || k < minLattice) return List.of();
        if (pages[-k] == null) return List.copyOf(tiles[-k].values());
        List<LatticeLevel> out = new ArrayList<>();
        for (LatticeLevel[] col : pageTiles[-k].values()) for (LatticeLevel l : col) if (l != null) out.add(l);
        return out;
    }

    // ------------------------------------------------------------------ seam bands (DESIGN.md 5.3)

    /** A write into a band is the owning tile's: forward it there (through that tile's own guard). */
    boolean forwardBandWrite(LatticeLevel l, BlockPos pos, BlockState state, int flags, int limit) {
        int ax = l.toAbsX(pos.getX()), az = l.toAbsZ(pos.getZ()), ay = l.geometry().toAbsY(pos.getY());
        LatticeLevel owner = levelOrCreate(l.lattice(), ax, ay, az);
        if (owner == null || owner == l) return false;
        return owner.setBlock(owner.levelPos(ax, ay, az), state, flags, limit);
    }

    /** An own cell near a tile edge changed: update the copies in the neighbouring tiles' bands. */
    void mirrorToNeighbours(LatticeLevel l, BlockPos pos, BlockState state) {
        int ax = l.toAbsX(pos.getX()), az = l.toAbsZ(pos.getZ()), ay = l.geometry().toAbsY(pos.getY());
        int dyMax = l.page() < 0 ? 0 : 1;
        for (int dy = -dyMax; dy <= dyMax; dy++) {
            for (int dx = -1; dx <= 1; dx++) {
                for (int dz = -1; dz <= 1; dz++) {
                    if (dx == 0 && dy == 0 && dz == 0) continue;
                    LatticeLevel n = tile(l.lattice(), l.tileX() + dx, l.tileZ() + dz, l.page() < 0 ? -1 : l.page() + dy);
                    if (n != null && n.reaches(ax, ay, az)) n.mirrorWrite(n.levelPos(ax, ay, az), state);
                }
            }
        }
    }

    /** A new tile (or page) copies its neighbours' border rows into its bands, over tile and page seams. */
    private void initBands(LatticeLevel t) {
        int k = t.lattice();
        int half = LatticeLevel.HALF_CHUNKS;
        int dyMax = t.page() < 0 ? 0 : 1;
        for (int dy = -dyMax; dy <= dyMax; dy++) {
            for (int dx = -1; dx <= 1; dx++) {
                for (int dz = -1; dz <= 1; dz++) {
                    if (dx == 0 && dy == 0 && dz == 0) continue;
                    LatticeLevel n = tile(k, t.tileX() + dx, t.tileZ() + dz, t.page() < 0 ? -1 : t.page() + dy);
                    if (n == null) continue;
                    for (long key : n.index().chunks().toLongArray()) {
                        int cx = ChunkPos.getX(key), cz = ChunkPos.getZ(key);
                        if (n.isBandChunk(cx, cz)) continue;
                        // The same chunk in t's local chunk coordinates.
                        int tcx = cx + ((n.tileX() - t.tileX()) << (LatticeLevel.TILE_BITS - 4));
                        int tcz = cz + ((n.tileZ() - t.tileZ()) << (LatticeLevel.TILE_BITS - 4));
                        if (tcx < -half - 1 || tcx > half || tcz < -half - 1 || tcz > half) continue;
                        // A page above or below reaches every column of the tile; a tile neighbour only t's band chunks.
                        if (dy == 0 && !t.isBandChunk(tcx, tcz)) continue;
                        copyChunk(n, cx, cz, t);
                    }
                }
            }
        }
    }

    /** Copies a chunk's own cells (not its page bands) that the other level stores into that level's bands. */
    private static void copyChunk(LatticeLevel from, int cx, int cz, LatticeLevel to) {
        LevelChunk chunk = from.getChunk(cx, cz);
        for (int si = 0; si < chunk.getSectionsCount(); si++) {
            LevelChunkSection section = chunk.getSection(si);
            if (section.hasOnlyAir()) continue;
            int sy = chunk.getSectionYFromSectionIndex(si);
            if (from.isBandSection(sy)) continue;
            int baseY = sy << 4;
            for (int x = 0; x < 16; x++)
                for (int y = 0; y < 16; y++)
                    for (int z = 0; z < 16; z++) {
                        BlockState st = section.getBlockState(x, y, z);
                        if (st.isAir()) continue;
                        int ax = from.toAbsX((cx << 4) + x), az = from.toAbsZ((cz << 4) + z);
                        int ay = from.geometry().toAbsY(baseY + y);
                        if (!to.reaches(ax, ay, az)) continue;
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
                    boolean bandChunk = t.isBandChunk(cx, cz);
                    if (!bandChunk && t.page() < 0) continue;
                    LevelChunk chunk = t.getChunk(cx, cz);
                    for (int si = 0; si < chunk.getSectionsCount(); si++) {
                        if (chunk.getSection(si).hasOnlyAir()) continue;
                        int sy = chunk.getSectionYFromSectionIndex(si);
                        if (!bandChunk && !t.isBandSection(sy)) continue;
                        int baseY = sy << 4;
                        for (int x = 0; x < 16; x++)
                            for (int y = 0; y < 16; y++)
                                for (int z = 0; z < 16; z++) {
                                    int lx = (cx << 4) + x, lz = (cz << 4) + z;
                                    if (!t.isBand(lx, baseY + y, lz)) continue;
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

    /**
     * Places like {@link #place}, but without neighbour or shape updates: for
     * content that was valid where it was saved (the 1.x migration, D172), so
     * nothing pops off while its surroundings are still being restored.
     */
    public @Nullable String placeQuiet(int k, int x, int y, int z, BlockState state, boolean force) {
        boolean was = store.quiet, capped = store.uncapped;
        store.quiet = true;
        store.uncapped = true;
        try {
            return octree.place(k, x, y, z, state, force);
        } finally {
            store.quiet = was;
            store.uncapped = capped;
        }
    }

    public @Nullable String remove(int k, int x, int y, int z) {
        return octree.remove(k, x, y, z);
    }

    public Info<BlockState> classify(int k, int x, int y, int z) {
        return octree.classify(k, x, y, z);
    }

    /** Split world cells in a world chunk (the count maxSplitCellsPerChunk caps). */
    public int splitCells(int chunkX, int chunkZ) {
        return store.splitCells(chunkX, chunkZ);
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
            if (info.kind() == Kind.COVERED && info.owner().k() <= 0 && gulliverblocks.family.Replace.replaceable(info.state())
                    && gulliverblocks.family.Replace.approved(l, pos)) {
                // a finer block takes the cell of a replaceable block (short grass, a flower, one snow layer) as vanilla
                // replaces it, without drops (D369); then the air is split as below
                At owner = at(info.owner());
                if (owner == null || !owner.level().setBlock(owner.pos(), net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(),
                        net.minecraft.world.level.block.Block.UPDATE_ALL)) return false;
                info = octree.classify(k, x, y, z);
            }
            if (info.kind() != Kind.COVERED || info.owner().k() > 0 || !info.state().isAir()) return false;
            int splits = info.owner().k() - k;
            if (splitsLeft < splits) return false;
            // The budget of split cells per chunk (19): a new world cell is split only while there is room.
            if (info.owner().k() == 0 && !store.maySplitWorldCell(info.owner().x(), info.owner().y(), info.owner().z())) return false;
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
        boolean replace = gulliverblocks.family.Replace.approved(l, pos);
        if (octree.coarseOwner(cell) != null || !volumeEmpty(cell, replace)) return false;
        Box vol = cell.box();
        // replaceable world blocks in the volume go as vanilla replaces them (D369)
        for (int wx = vol.minX(); wx < vol.maxX(); wx++)
            for (int wy = vol.minY(); wy < vol.maxY(); wy++)
                for (int wz = vol.minZ(); wz < vol.maxZ(); wz++)
                    if (!store.get(0, wx, wy, wz).isAir())
                        level.setBlock(new BlockPos(wx, wy, wz), net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(),
                                net.minecraft.world.level.block.Block.UPDATE_ALL);
        for (int wx = vol.minX(); wx < vol.maxX(); wx++)
            for (int wy = vol.minY(); wy < vol.maxY(); wy++)
                for (int wz = vol.minZ(); wz < vol.maxZ(); wz++) store.set(0, wx, wy, wz, store.cover(), Write.PLACE);
        return l.rawSetBlock(pos, state, flags, limit);
    }

    /** Whether a big block's volume is free: nothing in coarser-than-world lattices, world cells air (or replaceable, D369). */
    private boolean volumeEmpty(Cell big, boolean replaceables) {
        Box vol = big.box();
        boolean[] empty = {true};
        for (int j = big.k() - 1; j >= 1 && empty[0]; j--) {
            store.forEachStored(j, vol, (x, y, z, st) -> empty[0] = false);
        }
        for (int wx = vol.minX(); wx < vol.maxX() && empty[0]; wx++)
            for (int wy = vol.minY(); wy < vol.maxY() && empty[0]; wy++)
                for (int wz = vol.minZ(); wz < vol.maxZ() && empty[0]; wz++) {
                    if (!store.inRange(0, wx, wy, wz)) {
                        empty[0] = false;
                        continue;
                    }
                    BlockState ws = store.get(0, wx, wy, wz);
                    if (!ws.isAir() && !(replaceables && gulliverblocks.family.Replace.replaceable(ws))) empty[0] = false;
                }
        return empty[0];
    }

    /** A coarse cell whose volume holds only air and replaceable world blocks (a big block may be placed there, D369). */
    public boolean volumeReplaceable(Cell big) {
        return big.k() > 0 && octree.coarseOwner(big) == null && volumeEmpty(big, true);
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
            if (old.getBlock() != GBBlocks.SPLIT || l.isBand(pos.getX(), pos.getY(), pos.getZ())) return;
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
        if (repairs.isEmpty() && dirty.isEmpty() && splitDirty.isEmpty() && ownerDirty.isEmpty() && shellDirty.isEmpty()) return;
        List<Repair> todo = List.copyOf(repairs);
        repairs.clear();
        for (Repair r : todo) octree.repairOverwritten(r.cell(), r.wasSplit());
        List<Cell> cells = new ArrayList<>(dirty);
        dirty.clear();
        cells.sort(Comparator.comparingInt(Cell::k));
        for (Cell c : cells) octree.coalesce(c);
        refreshAggregates();
        refreshOwners();
        refreshShells();
    }

    // ------------------------------------------------------------------ seams (DESIGN.md 6)

    /** A cell resolved to its level, level position and stored state. */
    public record At(ServerLevel level, BlockPos pos, BlockState state) {
    }

    /** The level, position and stored state of an absolute cell; null where nothing is stored (no level yet). */
    public @Nullable At at(Cell c) {
        if (c.k() == 0) {
            BlockPos pos = new BlockPos(c.x(), c.y(), c.z());
            return new At(level, pos, level.getBlockState(pos));
        }
        LatticeLevel l = c.k() > 0 ? latticeOrCreate(c.k()) : tileAt(c.k(), c.x(), c.y(), c.z());
        if (l == null) return null;
        BlockPos pos = l.levelPos(c.x(), c.y(), c.z());
        BlockState stored = l.readStored(pos.getX(), pos.getY(), pos.getZ());
        // An empty coarse cell is split by definition: it presents the finer content inside it.
        if (c.k() > 0 && stored.isAir()) stored = coarseView(c);
        return new At(l, pos, stored);
    }

    /**
     * What vanilla code in a coarse lattice reads where no big block stands
     * (5.2, 6.2): the slice of a coarser big block covering it, else a split
     * cell with the aggregate of the finer content inside, or plain air when
     * that content is all air.
     */
    BlockState coarseView(Cell c) {
        BlockState cached = coarseViews.get(c);
        if (cached != null) return cached;
        BlockState view;
        Cell big = octree.coarseOwner(c);
        if (big != null) {
            view = sliceStateOf(big, c);
        } else {
            BlockState[] children = new BlockState[8];
            boolean empty = true;
            for (int i = 0; i < 8; i++) {
                At ch = at(c.child(i));
                children[i] = ch == null ? store.air() : ch.state();
                if (!children[i].isAir()) empty = false;
            }
            view = empty ? store.air() : gulliverblocks.seam.Seams.aggregate(children).apply(GBBlocks.split());
        }
        if (coarseViews.size() > 262144) coarseViews.clear();
        coarseViews.put(c, view);
        return view;
    }

    /** A world or coarse cell changed: the coarse views and split shapes above it are stale. */
    private void invalidateCoarse(Cell changed) {
        for (int j = Math.max(changed.k() + 1, 1); j <= maxLattice; j++) {
            Cell a = changed.ancestor(j);
            coarseViews.remove(a);
            shapes.remove(a);
        }
    }

    /** The real block whose volume holds a covered cell, or null (owner air, not covered). */
    public @Nullable At ownerOf(Cell cell) {
        Info<BlockState> info = octree.classify(cell.k(), cell.x(), cell.y(), cell.z());
        if (info.kind() != Kind.COVERED || info.state().isAir() || LatticeMarkerBlock.is(info.state())) return null;
        At at = at(info.owner());
        return at == null ? null : new At(at.level(), at.pos(), info.state());
    }

    public net.minecraft.world.phys.shapes.@Nullable VoxelShape cachedShape(Cell cell, int kind) {
        var v = shapes.get(cell);
        return v == null ? null : v[kind];
    }

    public void cacheShape(Cell cell, int kind, net.minecraft.world.phys.shapes.VoxelShape shape) {
        if (shapes.size() > 65536) shapes.clear();
        shapes.computeIfAbsent(cell, c -> new net.minecraft.world.phys.shapes.VoxelShape[3])[kind] = shape;
    }

    /**
     * What vanilla code in a fine lattice reads where nothing owned is stored:
     * real air where the cell is owned, the slice of the coarser owner where
     * it is covered (the view function, 5.2).
     */
    BlockState viewOfAir(LatticeLevel l, BlockPos pos) {
        int k = l.lattice();
        Cell cell = new Cell(k, l.toAbsX(pos.getX()), l.geometry().toAbsY(pos.getY()), l.toAbsZ(pos.getZ()));
        Cell parent = cell.ancestor(k + 1);
        if (store.isSplit(store.get(parent.k(), parent.x(), parent.y(), parent.z()))) return store.air();
        BlockState slice = sliceState(cell);
        return slice == null ? store.air() : slice;
    }

    /** The cover state presenting a covered cell's owner, or null when it is covered by air or not covered. */
    private @Nullable BlockState sliceState(Cell cell) {
        Info<BlockState> info = octree.classify(cell.k(), cell.x(), cell.y(), cell.z());
        if (info.kind() != Kind.COVERED || info.state().isAir() || LatticeMarkerBlock.is(info.state())) return null;
        int gap = info.owner().k() - cell.k();
        int subY = cell.y() - (info.owner().y() << gap);
        return gulliverblocks.seam.Seams.sliceProps(info.state(), gap, subY, sameFluidAbove(info.owner(), info.state())).apply(GBBlocks.cover());
    }

    /**
     * Whether the cell above an owner (same lattice) holds the owner's fluid: then the owner's fluid fills its whole
     * cell, as vanilla measures and draws it (D422). Only asked for owners that hold fluid.
     */
    private boolean sameFluidAbove(Cell owner, BlockState state) {
        net.minecraft.world.level.material.FluidState f = state.getFluidState();
        if (f.isEmpty()) return false;
        At above = at(new Cell(owner.k(), owner.x(), owner.y() + 1, owner.z()));
        return above != null && f.getType().isSame(fluidAbove(above.state()));
    }

    /**
     * The fluid a cell holds for the cell below it (D422): its own, or a bigger block's slice; a split cell holds
     * none here: finer fluid above a coarse one lies in its own cells, over the coarse surface.
     */
    public static net.minecraft.world.level.material.Fluid fluidAbove(BlockState state) {
        return state.getBlock() == GBBlocks.SPLIT ? net.minecraft.world.level.material.Fluids.EMPTY : state.getFluidState().getType();
    }

    /**
     * Whether a cell of a fine lattice level is owned there (its parent is split): the space a coarser fluid's slices
     * may flow into (D423). Cells covered by coarser content, air included, are that content's own.
     */
    public boolean ownedAt(LatticeLevel l, BlockPos pos) {
        int k = l.lattice();
        if (k >= 0) return true;
        Cell parent = new Cell(k, l.toAbsX(pos.getX()), l.geometry().toAbsY(pos.getY()), l.toAbsZ(pos.getZ())).ancestor(k + 1);
        return store.isSplit(store.get(parent.k(), parent.x(), parent.y(), parent.z()));
    }

    /**
     * A fine lattice's cell is about to be written: the split shapes above it are dropped before vanilla's own
     * reactions to the write ask them (a normal torch on a split cell losing its 1/8 support pops at once, D382).
     */
    void beforeFineWrite(LatticeLevel l, BlockPos pos) {
        if (shapes.isEmpty()) return;
        int k = l.lattice();
        Cell cell = new Cell(k, l.toAbsX(pos.getX()), l.geometry().toAbsY(pos.getY()), l.toAbsZ(pos.getZ()));
        for (int j = k + 1; j <= 0; j++) shapes.remove(cell.ancestor(j));
    }

    /** A fine lattice's own cell was written (octree or vanilla). */
    void onFineWrite(LatticeLevel l, BlockPos pos, BlockState state) {
        int k = l.lattice();
        Cell cell = new Cell(k, l.toAbsX(pos.getX()), l.geometry().toAbsY(pos.getY()), l.toAbsZ(pos.getZ()));
        for (int j = k + 1; j <= 0; j++) shapes.remove(cell.ancestor(j));
        if (LatticeMarkerBlock.is(state) && state.getBlock() == GBBlocks.COVER) return;
        splitDirty.add(cell.ancestor(k + 1));
        shellDirty.add(cell);
        // a fine block may own covers in the finer lattices: they show it, and its fluid's top slice follows the cell above (D422)
        if (k > minLattice && !LatticeMarkerBlock.is(state)) {
            ownerDirty.add(cell);
            ownerDirty.add(new Cell(k, cell.x(), cell.y() - 1, cell.z()));
        }
    }

    /**
     * Cells of a split whose children the octree wrote as structure (LevelCellStore): owned cells appeared, silently
     * where their chunk holds no data yet, and the covers around them are due (D36, D423).
     */
    void structureWritten(int k, int x, int y, int z) {
        if (k < 0) shellDirty.add(new Cell(k, x, y, z));
    }

    /** A coarse lattice's cell was written: its covers must show the new block. */
    void onCoarseWrite(LatticeLevel l, BlockPos pos) {
        Cell c = new Cell(l.lattice(), pos.getX(), pos.getY(), pos.getZ());
        ownerDirty.add(c);
        coarseViews.remove(c);
        invalidateCoarse(c);
        // A big block appearing or going changes what the cells below it present.
        for (int j = l.lattice() - 1; j >= 1; j--) {
            Box vol = c.box();
            for (int x = Box.cellMin(j, vol.minX()); x <= Box.cellMax(j, vol.maxX()); x++)
                for (int y = Box.cellMin(j, vol.minY()); y <= Box.cellMax(j, vol.maxY()); y++)
                    for (int z = Box.cellMin(j, vol.minZ()); z <= Box.cellMax(j, vol.maxZ()); z++) coarseViews.remove(new Cell(j, x, y, z));
        }
        aboveChanged(c);
    }

    /**
     * The cell above an owner changed: a fluid owner's top slices depend on it (D422). The owners whose top face is
     * under {@code changed}: the cell below it in its lattice and, for a world cell, the big block covering the world
     * cell below it when its top is there.
     */
    private void aboveChanged(Cell changed) {
        Cell below = new Cell(changed.k(), changed.x(), changed.y() - 1, changed.z());
        ownerDirty.add(below);
        if (changed.k() == 0) {
            Cell big = octree.coarseOwner(below);
            if (big != null && ((big.y() + 1) << big.k()) == changed.y()) {
                ownerDirty.add(big);
                for (int j = big.k() - 1; j >= 1; j--) {
                    Box vol = big.box();
                    for (int x = Box.cellMin(j, vol.minX()); x <= Box.cellMax(j, vol.maxX()); x++)
                        for (int y = Box.cellMin(j, vol.minY()); y <= Box.cellMax(j, vol.maxY()); y++)
                            for (int z = Box.cellMin(j, vol.minZ()); z <= Box.cellMax(j, vol.maxZ()); z++) coarseViews.remove(new Cell(j, x, y, z));
                }
            }
        }
    }

    /** A world block changed (LevelChunk mixin): covers of it in fine lattices must follow. */
    public static void onWorldWrite(ServerLevel world, BlockPos pos, BlockState old, BlockState now) {
        if (world instanceof LatticeLevel) return;
        LatticeWorld w = WORLDS.get(world);
        if (w == null) return;
        w.store.worldCellChanged(pos, old, now);
        Cell c = new Cell(0, pos.getX(), pos.getY(), pos.getZ());
        if (!w.coarseViews.isEmpty() || !w.shapes.isEmpty()) w.invalidateCoarse(c);
        if (!w.hasFineTiles()) return;
        gulliverblocks.seam.LightView.changed(w, c, old, now);
        // the fluid below may now be (or no longer be) covered by the same fluid: its top slices follow (D422)
        if (!fluidAbove(old).isSame(fluidAbove(now))) w.aboveChanged(c);
        if (LatticeMarkerBlock.is(old) && LatticeMarkerBlock.is(now)) return;
        w.ownerDirty.add(c);
    }

    private boolean hasFineTiles() {
        for (int k = minLattice; k < 0; k++) if (!tiles[-k].isEmpty() || !pageTiles[-k].isEmpty()) return true;
        return false;
    }

    /** Recomputes split aggregates bottom-up; a change propagates to the next split up. */
    private void refreshAggregates() {
        while (!splitDirty.isEmpty()) {
            List<Cell> batch = new ArrayList<>(splitDirty);
            splitDirty.clear();
            batch.sort(Comparator.comparingInt(Cell::k));
            for (Cell c : batch) {
                if (c.k() > 0) continue;
                At at = at(c);
                if (at == null || at.state().getBlock() != GBBlocks.SPLIT) continue;
                BlockState[] children = new BlockState[8];
                for (int i = 0; i < 8; i++) {
                    At ch = at(c.child(i));
                    children[i] = ch == null ? store.air() : ch.state();
                }
                BlockState next = gulliverblocks.seam.Seams.aggregate(children).apply(GBBlocks.split());
                shapes.remove(c);
                if (next != at.state()) {
                    Trusted.write(at.level(), at.pos(), () -> at.level().setBlock(at.pos(), next, net.minecraft.world.level.block.Block.UPDATE_ALL));
                } else {
                    // Same properties, but the shape may have changed: tell the neighbours.
                    //#if MC >= 1.21.2
                    at.level().updateNeighborsAt(at.pos(), GBBlocks.SPLIT, null);
                    //#else
                    //$$ at.level().updateNeighborsAt(at.pos(), GBBlocks.SPLIT);
                    //#endif
                    next.updateNeighbourShapes(at.level(), at.pos(), net.minecraft.world.level.block.Block.UPDATE_ALL);
                }
                if (c.k() < 0) splitDirty.add(c.ancestor(c.k() + 1));
            }
        }
    }

    /** Covers of changed owners show their new slice (world covers of big blocks, fine covers). */
    private void refreshOwners() {
        if (ownerDirty.isEmpty()) return;
        List<Cell> owners = new ArrayList<>(ownerDirty);
        ownerDirty.clear();
        for (Cell o : owners) {
            Box vol = o.box();
            if (o.k() > 0) {
                for (int wx = vol.minX(); wx < vol.maxX(); wx++)
                    for (int wy = vol.minY(); wy < vol.maxY(); wy++)
                        for (int wz = vol.minZ(); wz < vol.maxZ(); wz++) {
                            Cell wc = new Cell(0, wx, wy, wz);
                            if (store.isCover(store.get(0, wx, wy, wz))) writeCover(wc, true);
                        }
            }
            // a fine owner's covers lie only on its faces towards split neighbours: shellAround brings exactly those in line
            for (int k = Math.min(o.k(), 0) - 1; k >= minLattice && o.k() >= 0; k--) {
                int kk = k;
                List<Cell> covers = new ArrayList<>();
                store.forEachStored(k, vol, (x, y, z, st) -> {
                    if (store.isCover(st)) covers.add(new Cell(kk, x, y, z));
                });
                for (Cell c : covers) writeCover(c, true);
            }
            shellAround(o);
        }
    }

    /**
     * The shell (D36) on the faces of a changed owner: covered cells of its volume that touch owned cells across a
     * face whose neighbour is split. A block that appears beside finer content (a normal pond filled beside a 1/8
     * channel) gets its covers there at once, not only when the finer content next changes (D423).
     */
    private void shellAround(Cell o) {
        if (o.k() <= minLattice) return;
        int m = Math.min(o.k(), 0);
        Box vol = o.box();
        for (net.minecraft.core.Direction d : net.minecraft.core.Direction.values()) {
            if (o.k() <= 0) {
                Cell n = new Cell(m, o.x() + d.getStepX(), o.y() + d.getStepY(), o.z() + d.getStepZ());
                if (store.isSplit(store.get(n.k(), n.x(), n.y(), n.z()))) faceLayer(o, d);
                continue;
            }
            // a big block: the world cells on this face whose neighbour across it is split
            int x0 = vol.minX(), x1 = vol.maxX() - 1, y0 = vol.minY(), y1 = vol.maxY() - 1, z0 = vol.minZ(), z1 = vol.maxZ() - 1;
            if (d.getStepX() != 0) x0 = x1 = d.getStepX() > 0 ? x1 : x0;
            if (d.getStepY() != 0) y0 = y1 = d.getStepY() > 0 ? y1 : y0;
            if (d.getStepZ() != 0) z0 = z1 = d.getStepZ() > 0 ? z1 : z0;
            for (int x = x0; x <= x1; x++)
                for (int y = y0; y <= y1; y++)
                    for (int z = z0; z <= z1; z++) {
                        int nx = x + d.getStepX(), ny = y + d.getStepY(), nz = z + d.getStepZ();
                        if (store.inRange(0, nx, ny, nz) && store.isSplit(store.get(0, nx, ny, nz))) faceLayer(new Cell(0, x, y, z), d);
                    }
        }
    }

    /** The cells of every finer lattice inside {@code inner} on its face {@code d}: their covers are brought in line. */
    private void faceLayer(Cell inner, net.minecraft.core.Direction d) {
        for (int k = inner.k() - 1; k >= minLattice; k--) {
            int sh = inner.k() - k, n = 1 << sh;
            int bx = inner.x() << sh, by = inner.y() << sh, bz = inner.z() << sh;
            for (int a = 0; a < n; a++)
                for (int b = 0; b < n; b++) {
                    int x, y, z;
                    if (d.getAxis() == net.minecraft.core.Direction.Axis.X) {
                        x = d.getStepX() > 0 ? n - 1 : 0;
                        y = a;
                        z = b;
                    } else if (d.getAxis() == net.minecraft.core.Direction.Axis.Y) {
                        x = a;
                        y = d.getStepY() > 0 ? n - 1 : 0;
                        z = b;
                    } else {
                        x = a;
                        y = b;
                        z = d.getStepZ() > 0 ? n - 1 : 0;
                    }
                    writeCover(new Cell(k, bx + x, by + y, bz + z), true);
                }
        }
    }

    /** The shell of covers around owned fine content (5.2, D36): materialized where vanilla reads chunks directly. */
    private void refreshShells() {
        if (shellDirty.isEmpty()) return;
        List<Cell> cells = new ArrayList<>(shellDirty);
        shellDirty.clear();
        java.util.HashSet<Cell> seen = new java.util.HashSet<>();
        for (Cell c : cells) {
            if (seen.add(c)) writeCover(c, false);
            for (net.minecraft.core.Direction d : net.minecraft.core.Direction.values()) {
                Cell n = new Cell(c.k(), c.x() + d.getStepX(), c.y() + d.getStepY(), c.z() + d.getStepZ());
                if (seen.add(n)) writeCover(n, false);
            }
        }
    }

    /**
     * Brings one cell's stored cover in line: a world cover shows its big block; a
     * fine covered cell holds a cover when its owner isn't air and an owned cell
     * touches it, else air. Owned cells are left alone.
     */
    private void writeCover(Cell c, boolean ownerChanged) {
        if (c.k() == 0) {
            At at = at(c);
            if (at == null || !store.isCover(at.state())) return;
            Cell big = octree.coarseOwner(c);
            BlockState want = big == null ? GBBlocks.cover() : sliceStateOf(big, c);
            if (want != at.state()) Trusted.write(at.level(), at.pos(), () -> at.level().setBlock(at.pos(), want, net.minecraft.world.level.block.Block.UPDATE_ALL));
            return;
        }
        if (c.k() > 0 || !store.inRange(c.k(), c.x(), c.y(), c.z())) return;
        Cell parent = c.ancestor(c.k() + 1);
        if (store.isSplit(store.get(parent.k(), parent.x(), parent.y(), parent.z()))) return; // owned
        BlockState stored = store.get(c.k(), c.x(), c.y(), c.z());
        if (!stored.isAir() && !store.isCover(stored)) return; // stale data is the octree's business, not the shell's
        BlockState want = store.air();
        if (touchesOwned(c)) {
            BlockState slice = sliceState(c);
            if (slice != null) want = slice;
        }
        if (want == stored) {
            if (!want.isAir()) wakeFluid(c, want);
            return;
        }
        LatticeLevel l = want.isAir() ? tileAt(c.k(), c.x(), c.y(), c.z()) : levelOrCreate(c.k(), c.x(), c.y(), c.z());
        if (l == null) return;
        BlockPos pos = l.levelPos(c.x(), c.y(), c.z());
        BlockState w = want;
        int flags = ownerChanged ? net.minecraft.world.level.block.Block.UPDATE_ALL
                : net.minecraft.world.level.block.Block.UPDATE_CLIENTS | net.minecraft.world.level.block.Block.UPDATE_KNOWN_SHAPE;
        Trusted.write(l, pos, () -> l.setBlock(pos, w, flags));
        if (!want.isAir()) gulliverblocks.matter.FluidMatter.wake(l, pos, want);
    }

    /**
     * A cover of the shell presents fluid beside owned cells: its fluid tick is due, as vanilla schedules one for a
     * liquid placed or changed next to open space (D423). The tick spreads it into the owned cells only.
     */
    private void wakeFluid(Cell c, BlockState cover) {
        if (cover.getValue(LatticeMarkerBlock.FLUID) == 0) return;
        LatticeLevel l = tileAt(c.k(), c.x(), c.y(), c.z());
        if (l != null) gulliverblocks.matter.FluidMatter.wake(l, l.levelPos(c.x(), c.y(), c.z()), cover);
    }

    private BlockState sliceStateOf(Cell owner, Cell c) {
        At at = at(owner);
        if (at == null || at.state().isAir()) return GBBlocks.cover();
        int gap = owner.k() - c.k();
        return gulliverblocks.seam.Seams.sliceProps(at.state(), gap, c.y() - (owner.y() << gap), sameFluidAbove(owner, at.state()))
                .apply(GBBlocks.cover());
    }

    private boolean touchesOwned(Cell c) {
        for (net.minecraft.core.Direction d : net.minecraft.core.Direction.values()) {
            Cell n = new Cell(c.k(), c.x() + d.getStepX(), c.y() + d.getStepY(), c.z() + d.getStepZ());
            Cell p = n.ancestor(n.k() + 1);
            if (store.isSplit(store.get(p.k(), p.x(), p.y(), p.z()))) return true;
        }
        return false;
    }

    // ------------------------------------------------------------------ light (6.6, D32)

    /**
     * The light at a cell of lattice k, composed from every lattice holding
     * content there: block light is the brightest any lattice's engine has
     * computed at that point, sky light the darkest (an occluder at any scale
     * shades it). Lattices without data at that point don't take part.
     */
    public int composedLight(net.minecraft.world.level.LightLayer layer, int k, Cell cell) {
        boolean sky = layer == net.minecraft.world.level.LightLayer.SKY;
        int value = -1;
        for (int j = minLattice; j <= 0; j++) {
            Cell at;
            if (j == k) at = cell;
            else if (j > k) at = cell.ancestor(j);
            else {
                int sh = k - j;
                int half = sh > 0 ? 1 << (sh - 1) : 0;
                at = new Cell(j, (cell.x() << sh) + half, (cell.y() << sh) + half, (cell.z() << sh) + half);
            }
            int v;
            if (j == 0) {
                BlockPos p = new BlockPos(at.x(), at.y(), at.z());
                v = level.getLightEngine().getLayerListener(layer).getLightValue(p);
            } else {
                LatticeLevel l = tileAt(j, at.x(), at.y(), at.z());
                if (l == null) continue;
                BlockPos p = l.levelPos(at.x(), at.y(), at.z());
                if (!l.index().has(p.getX() >> 4, p.getZ() >> 4)) continue;
                v = l.getLightEngine().getLayerListener(layer).getLightValue(p);
            }
            if (value < 0) value = v;
            else value = sky ? Math.min(value, v) : Math.max(value, v);
        }
        return Math.max(value, 0);
    }

    /** Whether light queries in this world need composing (any fine tile exists). */
    public static @Nullable LatticeWorld composing(ServerLevel world) {
        LatticeWorld w = WORLDS.get(world);
        return w != null && w.hasFineTiles() ? w : null;
    }
}
