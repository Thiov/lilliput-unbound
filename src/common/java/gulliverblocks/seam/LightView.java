package gulliverblocks.seam;

import gulliverblocks.block.LatticeMarkerBlock;
import gulliverblocks.init.GBBlocks;
import gulliverblocks.lattice.LatticeLevel;
import gulliverblocks.lattice.LatticeWorld;
import gulliverblocks.lattice.octree.LatticeOctree.Cell;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LightChunk;
import org.jspecify.annotations.Nullable;

/**
 * The coarse-light shell (DESIGN.md 6.6, D39, D150): what the light engine
 * of a fine lattice level reads where the level stores air. A cell inside a
 * solid block of a coarser lattice (the world's floor under a 1/8 house, a
 * normal wall next to a 1/8 torch) is opaque to it, although nothing is
 * stored there beyond the one-cell cover shell (D36).
 *
 * The engine runs on the level's light thread, so everything here reads
 * only what vanilla's own engine reads off-thread: chunk sections through
 * {@code getChunkForLighting}, and each level's link to its coarser tiles
 * ({@link LatticeLevel#lightParent}).
 */
public final class LightView {
    private static volatile @Nullable BlockState solid;

    private LightView() {}

    /** The cover every solid coarse block presents to a fine light engine. */
    public static BlockState solid() {
        BlockState s = solid;
        if (s == null) solid = s = GBBlocks.cover().setValue(LatticeMarkerBlock.OPACITY, 15);
        return s;
    }

    private static @Nullable BlockState stored(ServerLevel level, int x, int y, int z) {
        if (y < level.getMinY() || y > level.getMaxY()) return null;
        LightChunk chunk = level.getChunkSource().getChunkForLighting(x >> 4, z >> 4);
        if (!(chunk instanceof ChunkAccess access)) return null;
        return access.getSection(access.getSectionIndex(y)).getBlockState(x & 15, y & 15, z & 15);
    }

    /**
     * Whether a cell of a fine level that stores air lies inside a solid
     * (light dampening 15) block of a coarser lattice. Blocks that let light
     * through, and everything about big light sources, stay the world
     * engine's business (the composed light takes them from there).
     */
    public static boolean inSolid(LatticeLevel l, int x, int y, int z) {
        int k = l.lattice();
        int ax = l.toAbsX(x), ay = l.geometry().toAbsY(y), az = l.toAbsZ(z);
        for (int j = k + 1; j <= 0; j++) {
            int s = j - k;
            BlockState st;
            if (j == 0) {
                st = stored(l.parent(), ax >> s, ay >> s, az >> s);
            } else {
                LatticeLevel p = l.lightParent(j);
                if (p == null) continue;
                st = stored(p, p.toLocalX(ax >> s), p.geometry().toLevelY(ay >> s), p.toLocalZ(az >> s));
            }
            if (st == null || st.isAir()) continue;
            if (st.getBlock() instanceof LatticeMarkerBlock marker) {
                // a split cell: its content is the finer lattices' own, so this cell is air; a fine shell cover: its owner is coarser still
                if (marker.isSplit()) return false;
                if (j < 0) continue;
                return st.getValue(LatticeMarkerBlock.OPACITY) >= 15;
            }
            return st.getLightDampening() >= 15;
        }
        return false;
    }

    /** The state a fine level's light engine reads at a position whose chunk stores {@code stored}. */
    public static BlockState view(LatticeLevel l, BlockPos pos, BlockState stored) {
        if (!stored.isAir() || !inSolid(l, pos.getX(), pos.getY(), pos.getZ())) return stored;
        return solid();
    }

    /** Whether a sky-light source node of a fine level sits inside a solid coarser block: it lights nothing. */
    public static boolean buried(LatticeLevel l, long node) {
        int x = BlockPos.getX(node), y = BlockPos.getY(node), z = BlockPos.getZ(node);
        BlockState st = stored(l, x, y, z);
        return (st == null || st.isAir()) && inSolid(l, x, y, z);
    }

    /**
     * A cell of lattice c.k() changed what it presents to finer light
     * engines (a solid block came or went, a cell was split or joined): the
     * finer lattices holding data there look at their cells inside it again.
     * Main thread.
     */
    public static void changed(LatticeWorld w, Cell c, BlockState old, BlockState now) {
        if (old == now || presents(old, c.k()) == presents(now, c.k())) return;
        for (int k = Math.min(c.k(), 0) - 1; k >= w.minLattice(); k--) {
            int s = c.k() - k, n = 1 << s;
            int x0 = c.x() << s, y0 = c.y() << s, z0 = c.z() << s;
            LatticeLevel l = w.tileAt(k, x0, y0, z0);
            if (l == null) continue;
            if (!(l.getChunkSource().getLightEngine() instanceof Batch batch)) continue;
            long lastChunk = ChunkPos.INVALID_CHUNK_POS;
            boolean near = false;
            it.unimi.dsi.fastutil.longs.LongArrayList nodes = new it.unimi.dsi.fastutil.longs.LongArrayList();
            for (int dx = 0; dx < n; dx++) {
                for (int dz = 0; dz < n; dz++) {
                    int lx = l.toLocalX(x0 + dx), lz = l.toLocalZ(z0 + dz);
                    long chunk = ChunkPos.pack(lx >> 4, lz >> 4);
                    if (chunk != lastChunk) {
                        lastChunk = chunk;
                        // only finished chunks: one still being generated lights itself (with this view) when it is done,
                        // and a check on it would read its sections while they are written
                        near = nearData(l, lx >> 4, lz >> 4) && l.getChunkSource().getChunkNow(lx >> 4, lz >> 4) != null;
                    }
                    if (!near) continue;
                    for (int dy = 0; dy < n; dy++) {
                        if (l.geometry().holdsAbsY(y0 + dy)) nodes.add(BlockPos.asLong(lx, l.geometry().toLevelY(y0 + dy), lz));
                    }
                }
            }
            if (!nodes.isEmpty()) batch.gb$r3mCheck(nodes.toLongArray(), l.toLocalX(x0) >> 4, l.toLocalZ(z0) >> 4);
        }
    }

    /** A level light engine that takes many nodes to check as one task (mixin/MixinThreadedLightBatch). */
    public interface Batch {
        void gb$r3mCheck(long[] nodes, int chunkX, int chunkZ);
    }

    /** Light is kept one section around content: a chunk matters when it or a neighbour holds data. */
    private static boolean nearData(LatticeLevel l, int cx, int cz) {
        for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) if (l.index().has(cx + dx, cz + dz)) return true;
        return false;
    }

    /** 0 lets light through, 1 solid, 2 a split cell (whatever is inside decides). A fine lattice's shell covers are air (their owner decides). */
    private static int presents(BlockState st, int k) {
        if (st.getBlock() instanceof LatticeMarkerBlock marker) {
            if (marker.isSplit()) return 2;
            return k >= 0 && st.getValue(LatticeMarkerBlock.OPACITY) >= 15 ? 1 : 0;
        }
        return !st.isAir() && st.getLightDampening() >= 15 ? 1 : 0;
    }
}
