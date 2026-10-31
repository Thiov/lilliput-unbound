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
    private static final int FLAGS_STRUCTURE = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE
            | Block.UPDATE_SUPPRESS_DROPS | Block.UPDATE_SKIP_BLOCK_ENTITY_SIDEEFFECTS;
    private static final BlockState AIR = Blocks.AIR.defaultBlockState();
    /** Horizontal level bound, the same for world and lattice coordinates. */
    private static final long BOUND = 30_000_000L;

    private final LatticeWorld world;
    @Nullable Box touched;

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
        LatticeLevel l = world.lattice(k);
        if (l == null) return AIR;
        return l.readStored(x, l.geometry().toLevelY(y), z);
    }

    @Override
    public void set(int k, int x, int y, int z, BlockState state, Write kind) {
        int flags = kind == Write.PLACE ? FLAGS_PLACE : FLAGS_STRUCTURE;
        Box b = Box.ofCell(k, x, y, z);
        touched = touched == null ? b : touched.union(b);
        if (k == 0) {
            ServerLevel w = worldLevel();
            BlockPos pos = new BlockPos(x, y, z);
            Trusted.write(w, pos, () -> w.setBlock(pos, state, flags));
            return;
        }
        LatticeLevel l = state.isAir() ? world.lattice(k) : world.latticeOrCreate(k);
        if (l == null) return;
        int levelY = l.geometry().toLevelY(y);
        if (state.isAir() && !l.index().has(x >> 4, z >> 4)) return; // nothing stored there to clear
        BlockPos pos = new BlockPos(x, levelY, z);
        Trusted.write(l, pos, () -> l.setBlock(pos, state, flags));
    }

    @Override
    public boolean inRange(int k, int x, int y, int z) {
        if (k == 0) {
            ServerLevel w = worldLevel();
            return y >= w.getMinY() && y <= w.getMaxY() && Math.abs((long) x) < BOUND && Math.abs((long) z) < BOUND;
        }
        LatticeGeometry g = world.geometry(k);
        if (g == null || !g.holdsAbsY(y)) return false;
        return Math.abs((long) x) < BOUND && Math.abs((long) z) < BOUND;
    }

    @Override
    public void forEachStored(int k, Box box, Visitor<BlockState> visitor) {
        if (box.isEmpty()) return;
        int x0 = Box.cellMin(k, box.minX()), x1 = Box.cellMax(k, box.maxX());
        int y0 = Box.cellMin(k, box.minY()), y1 = Box.cellMax(k, box.maxY());
        int z0 = Box.cellMin(k, box.minZ()), z1 = Box.cellMax(k, box.maxZ());
        ServerLevel level;
        int yOffset = 0;
        if (k == 0) {
            level = worldLevel();
        } else {
            LatticeLevel l = world.lattice(k);
            if (l == null) return;
            level = l;
            yOffset = l.geometry().yOffset();
        }
        int ly0 = Math.max(y0 - yOffset, level.getMinY());
        int ly1 = Math.min(y1 - yOffset, level.getMaxY());
        if (ly0 > ly1) return;
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int cx = x0 >> 4; cx <= x1 >> 4; cx++) {
            for (int cz = z0 >> 4; cz <= z1 >> 4; cz++) {
                if (level instanceof LatticeLevel l && !l.index().has(cx, cz)) continue;
                LevelChunk chunk = level.getChunk(cx, cz);
                for (int sy = ly0 >> 4; sy <= ly1 >> 4; sy++) {
                    LevelChunkSection section = chunk.getSection(chunk.getSectionIndexFromSectionY(sy));
                    if (section.hasOnlyAir()) continue;
                    if (k == 0 && !section.maybeHas(LatticeMarkerBlock::is)) continue;
                    int bx0 = Math.max(x0, cx << 4), bx1 = Math.min(x1, (cx << 4) + 15);
                    int bz0 = Math.max(z0, cz << 4), bz1 = Math.min(z1, (cz << 4) + 15);
                    int by0 = Math.max(ly0, sy << 4), by1 = Math.min(ly1, (sy << 4) + 15);
                    for (int x = bx0; x <= bx1; x++) {
                        for (int y = by0; y <= by1; y++) {
                            for (int z = bz0; z <= bz1; z++) {
                                BlockState st = section.getBlockState(x & 15, y & 15, z & 15);
                                if (st.isAir() || (k == 0 && !LatticeMarkerBlock.is(st))) continue;
                                visitor.visit(x, y + yOffset, z, st);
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
