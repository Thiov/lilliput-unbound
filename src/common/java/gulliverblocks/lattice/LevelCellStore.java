package gulliverblocks.lattice;

import gulliverblocks.block.LatticeMarkerBlock;
import gulliverblocks.init.GBBlocks;
import gulliverblocks.lattice.octree.CellStore;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import org.jspecify.annotations.Nullable;

/**
 * The octree's storage in the game: lattice 0 is the world level, every
 * other lattice its {@link LatticeLevel} (created on the first write).
 * Records the world box of every write in {@link #touched}, for callers
 * that verify what they changed.
 */
final class LevelCellStore implements CellStore<BlockState> {
    private static final int FLAGS_PLACE = Block.UPDATE_ALL;
    //#if MC >= 1.21.2
    private static final int FLAGS_STRUCTURE = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE
            | Block.UPDATE_SUPPRESS_DROPS | Block.UPDATE_SKIP_BLOCK_ENTITY_SIDEEFFECTS;
    //#else
    //$$ private static final int FLAGS_STRUCTURE = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE
    //$$         | Block.UPDATE_SUPPRESS_DROPS | gulliverblocks.version.SideEffects.SKIP_BLOCK_ENTITY_SIDEEFFECTS;
    //#endif
    /** A placement that replays saved content (the 1.x migration): clients are told, neighbours are not. */
    private static final int FLAGS_QUIET = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
    private static final BlockState AIR = Blocks.AIR.defaultBlockState();
    /** Horizontal world bound (world blocks). */
    private static final long BOUND = 30_000_000L;

    private final LatticeWorld world;
    @Nullable Box touched;
    /** While set, PLACE writes use {@link #FLAGS_QUIET} ({@link LatticeWorld#placeQuiet}). */
    boolean quiet;
    /** While set, the split cells of a chunk aren't capped (the 1.x migration: content that exists is never dropped). */
    boolean uncapped;
    /** Split world cells per world chunk, counted once per loaded chunk and kept current by {@link #worldCellChanged}. */
    private final it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap<SplitCount> splitCounts = new it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap<>();

    private static final class SplitCount {
        final java.lang.ref.WeakReference<LevelChunk> chunk;
        int cells;

        SplitCount(LevelChunk chunk, int cells) {
            this.chunk = new java.lang.ref.WeakReference<>(chunk);
            this.cells = cells;
        }
    }

    /** Split world cells in a world chunk (DESIGN.md 19, maxSplitCellsPerChunk). */
    public int splitCells(int cx, int cz) {
        LevelChunk chunk = worldLevel().getChunk(cx, cz);
        long key = net.minecraft.world.level.ChunkPos.pack(cx, cz);
        SplitCount c = splitCounts.get(key);
        if (c == null || c.chunk.get() != chunk) {
            int n = 0;
            for (LevelChunkSection section : chunk.getSections()) {
                if (section.hasOnlyAir() || !section.maybeHas(this::isSplit)) continue;
                for (int x = 0; x < 16; x++)
                    for (int y = 0; y < 16; y++)
                        for (int z = 0; z < 16; z++) if (isSplit(section.getBlockState(x, y, z))) n++;
            }
            c = new SplitCount(chunk, n);
            splitCounts.put(key, c);
            if (splitCounts.size() > 4096) splitCounts.long2ObjectEntrySet().removeIf(e -> e.getValue().chunk.get() == null);
        }
        return c.cells;
    }

    /** A world block changed (every write, LevelChunk mixin): keeps the counts current. */
    void worldCellChanged(BlockPos pos, BlockState old, BlockState now) {
        boolean was = isSplit(old), is = isSplit(now);
        if (was == is) return;
        SplitCount c = splitCounts.get(net.minecraft.world.level.ChunkPos.pack(pos.getX() >> 4, pos.getZ() >> 4));
        if (c != null) c.cells += is ? 1 : -1;
    }

    @Override
    public boolean maySplitWorldCell(int x, int y, int z) {
        return uncapped || splitCells(x >> 4, z >> 4) < gulliverblocks.GBConfig.INSTANCE.maxSplitCellsPerChunk;
    }

    LevelCellStore(LatticeWorld world) {
        this.world = world;
    }

    private ServerLevel worldLevel() {
        return world.level();
    }

    @Override
    public int minLattice() {
        return world.minLattice();
    }

    @Override
    public int maxLattice() {
        return world.maxLattice();
    }

    @Override
    public BlockState get(int k, int x, int y, int z) {
        if (k == 0) {
            ServerLevel w = worldLevel();
            if (y < w.getMinY() || y > w.getMaxY()) return AIR;
            return w.getBlockState(new BlockPos(x, y, z));
        }
        LatticeLevel l = world.tileAt(k, x, y, z);
        if (l == null) return AIR;
        return l.readStored(l.toLocalX(x), l.geometry().toLevelY(y), l.toLocalZ(z));
    }

    @Override
    public void set(int k, int x, int y, int z, BlockState state, Write kind) {
        int flags = kind == Write.PLACE ? (quiet ? FLAGS_QUIET : FLAGS_PLACE) : FLAGS_STRUCTURE;
        Box b = Box.ofCell(k, x, y, z);
        touched = touched == null ? b : touched.union(b);
        if (k == 0) {
            ServerLevel w = worldLevel();
            BlockPos pos = new BlockPos(x, y, z);
            Trusted.write(w, pos, () -> w.setBlock(pos, state, flags));
            return;
        }
        // a split's air children are owned cells even where nothing is stored for them: the shell around them is due (D423)
        if (state.isAir() && kind == Write.STRUCTURE) world.structureWritten(k, x, y, z);
        LatticeLevel l = state.isAir() ? world.tileAt(k, x, y, z) : world.levelOrCreate(k, x, y, z);
        if (l == null) return;
        BlockPos pos = l.levelPos(x, y, z);
        if (state.isAir() && !l.index().has(pos.getX() >> 4, pos.getZ() >> 4)) return; // nothing stored there to clear
        Trusted.write(l, pos, () -> l.setBlock(pos, state, flags));
    }

    @Override
    public boolean inRange(int k, int x, int y, int z) {
        if (k == 0) {
            ServerLevel w = worldLevel();
            return y >= w.getMinY() && y <= w.getMaxY() && Math.abs((long) x) < BOUND && Math.abs((long) z) < BOUND;
        }
        LatticeGeometry g = world.geometry(k);
        LatticePages pages = world.pages(k);
        if (pages != null ? !pages.holds(y) : g == null || !g.holdsAbsY(y)) return false;
        // The world's bound in lattice units: with tiles, fine lattices reach as far as the world (DESIGN.md 5.4).
        long bound = k < 0 ? BOUND << -k : Math.max(1, BOUND >> k);
        return Math.abs((long) x) < bound && Math.abs((long) z) < bound;
    }

    @Override
    public void forEachStored(int k, Box box, Visitor<BlockState> visitor) {
        if (box.isEmpty()) return;
        int x0 = Box.cellMin(k, box.minX()), x1 = Box.cellMax(k, box.maxX());
        int y0 = Box.cellMin(k, box.minY()), y1 = Box.cellMax(k, box.maxY());
        int z0 = Box.cellMin(k, box.minZ()), z1 = Box.cellMax(k, box.maxZ());
        if (k == 0) {
            scan(worldLevel(), null, x0, y0, z0, x1, y1, z1, visitor);
            return;
        }
        if (k > 0) {
            LatticeLevel l = world.lattice(k);
            if (l != null) scan(l, l, x0, y0, z0, x1, y1, z1, visitor);
            return;
        }
        LatticePages pages = world.pages(k);
        int n0 = 0, n1 = 0;
        if (pages != null) {
            int py0 = Math.max(y0, pages.absMin()), py1 = Math.min(y1, pages.absMax() - 1);
            if (py0 > py1) return;
            n0 = pages.pageOf(py0);
            n1 = pages.pageOf(py1);
        }
        for (int tx = LatticeLevel.tileOf(x0); tx <= LatticeLevel.tileOf(x1); tx++) {
            for (int tz = LatticeLevel.tileOf(z0); tz <= LatticeLevel.tileOf(z1); tz++) {
                for (int n = n0; n <= n1; n++) {
                    LatticeLevel t = pages == null ? world.tile(k, tx, tz) : world.tile(k, tx, tz, n);
                    if (t == null) continue;
                    // Only the tile's own cells: its bands are copies of other tiles (and pages).
                    int ox0 = Math.max(x0, t.toAbsX(-LatticeLevel.HALF)), ox1 = Math.min(x1, t.toAbsX(LatticeLevel.HALF - 1));
                    int oz0 = Math.max(z0, t.toAbsZ(-LatticeLevel.HALF)), oz1 = Math.min(z1, t.toAbsZ(LatticeLevel.HALF - 1));
                    int oy0 = pages == null ? y0 : Math.max(y0, pages.pageMin(n));
                    int oy1 = pages == null ? y1 : Math.min(y1, pages.pageMax(n) - 1);
                    if (ox0 <= ox1 && oz0 <= oz1 && oy0 <= oy1) scan(t, t, ox0, oy0, oz0, ox1, oy1, oz1, visitor);
                }
            }
        }
    }

    /** Visits stored cells of one level inside an absolute cell range (lattice == null for the world). */
    private void scan(ServerLevel level, @Nullable LatticeLevel lattice, int x0, int y0, int z0, int x1, int y1, int z1,
                      Visitor<BlockState> visitor) {
        boolean world = lattice == null;
        int yOffset = world ? 0 : lattice.geometry().yOffset();
        int lx0 = world ? x0 : lattice.toLocalX(x0), lx1 = world ? x1 : lattice.toLocalX(x1);
        int lz0 = world ? z0 : lattice.toLocalZ(z0), lz1 = world ? z1 : lattice.toLocalZ(z1);
        int ly0 = Math.max(y0 - yOffset, level.getMinY());
        int ly1 = Math.min(y1 - yOffset, level.getMaxY());
        if (ly0 > ly1) return;
        for (int cx = lx0 >> 4; cx <= lx1 >> 4; cx++) {
            for (int cz = lz0 >> 4; cz <= lz1 >> 4; cz++) {
                if (!world && !lattice.index().has(cx, cz)) continue;
                LevelChunk chunk = level.getChunk(cx, cz);
                for (int sy = ly0 >> 4; sy <= ly1 >> 4; sy++) {
                    LevelChunkSection section = chunk.getSection(chunk.getSectionIndexFromSectionY(sy));
                    if (section.hasOnlyAir()) continue;
                    if (world && !section.maybeHas(LatticeMarkerBlock::is)) continue;
                    int bx0 = Math.max(lx0, cx << 4), bx1 = Math.min(lx1, (cx << 4) + 15);
                    int bz0 = Math.max(lz0, cz << 4), bz1 = Math.min(lz1, (cz << 4) + 15);
                    int by0 = Math.max(ly0, sy << 4), by1 = Math.min(ly1, (sy << 4) + 15);
                    for (int x = bx0; x <= bx1; x++) {
                        for (int y = by0; y <= by1; y++) {
                            for (int z = bz0; z <= bz1; z++) {
                                BlockState st = section.getBlockState(x & 15, y & 15, z & 15);
                                if (st.isAir() || (world && !LatticeMarkerBlock.is(st))) continue;
                                if (world) visitor.visit(x, y, z, st);
                                else visitor.visit(lattice.toAbsX(x), y + yOffset, lattice.toAbsZ(z), st);
                            }
                        }
                    }
                }
            }
        }
    }

    @Override
    public BlockState air() {
        return AIR;
    }

    @Override
    public BlockState split() {
        return GBBlocks.split();
    }

    @Override
    public BlockState cover() {
        return GBBlocks.cover();
    }

    @Override
    public boolean isAir(BlockState state) {
        return state.isAir();
    }

    @Override
    public boolean isSplit(BlockState state) {
        return state.getBlock() == GBBlocks.SPLIT;
    }

    @Override
    public boolean isCover(BlockState state) {
        return state.getBlock() == GBBlocks.COVER;
    }

    @Override
    public boolean divisible(BlockState state) {
        return Divisibility.divisible(state);
    }

    @Override
    public boolean replaceable(BlockState state) {
        return !LatticeMarkerBlock.is(state) && state.canBeReplaced();
    }
}
