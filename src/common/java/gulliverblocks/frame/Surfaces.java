package gulliverblocks.frame;

import gulliverblocks.block.LatticeMarkerBlock;
import gulliverblocks.lattice.LatticeLevel;
import gulliverblocks.lattice.LatticeWorld;
import gulliverblocks.lattice.octree.LatticeOctree.Cell;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Surface properties through markers (DESIGN.md 6.1, 6.2): the friction,
 * speed factor and jump factor a body feels on a cover are its owner's, on
 * a split cell those of the majority of its (non-air) children. A body in
 * any frame, or a normal body on scaled content, slides on 1/8 ice, sinks
 * into normal soul sand seen from 1/8 and bounces on a 2x honey block's
 * absence of jump exactly as on the real block (D45).
 */
public final class Surfaces {
    private Surfaces() {}

    /** The client's answer for its own levels (R5 frames, D255): the real block behind a marker, or null. */
    public interface ClientSource {
        @org.jspecify.annotations.Nullable BlockState surface(Level level, BlockPos pos, BlockState marker);
    }

    public static volatile @org.jspecify.annotations.Nullable ClientSource client;

    /** The block whose surface properties a body feels at this position: the real one behind a marker. */
    public static BlockState surface(Level level, BlockPos pos, BlockState state) {
        if (!LatticeMarkerBlock.is(state)) return state;
        if (!(level instanceof ServerLevel sl)) {
            ClientSource c = level.isClientSide() ? client : null;
            BlockState real = c == null ? null : c.surface(level, pos, state);
            return real == null ? state : real;
        }
        Cell cell;
        LatticeWorld w;
        if (sl instanceof LatticeLevel l) {
            w = LatticeWorld.of(l.parent());
            cell = new Cell(l.lattice(), l.toAbsX(pos.getX()), l.geometry().toAbsY(pos.getY()), l.toAbsZ(pos.getZ()));
        } else {
            w = LatticeWorld.of(sl);
            cell = new Cell(0, pos.getX(), pos.getY(), pos.getZ());
        }
        BlockState real = resolve(w, cell, 6);
        return real == null ? state : real;
    }

    private static BlockState resolve(LatticeWorld w, Cell c, int depth) {
        LatticeWorld.At owner = w.ownerOf(c);
        if (owner != null) return owner.state();
        if (depth == 0 || c.k() <= w.minLattice()) return null;
        BlockState[] seen = new BlockState[8];
        int[] count = new int[8];
        int n = 0;
        for (int i = 0; i < 8; i++) {
            Cell ch = c.child(i);
            LatticeWorld.At at = w.at(ch);
            BlockState st = at == null ? Blocks.AIR.defaultBlockState() : at.state();
            if (LatticeMarkerBlock.is(st)) st = resolve(w, ch, depth - 1);
            if (st == null || st.isAir()) continue;
            int j = 0;
            while (j < n && seen[j] != st) j++;
            if (j == n) seen[n++] = st;
            count[j]++;
        }
        int best = -1;
        for (int j = 0; j < n; j++) if (best < 0 || count[j] > count[best]) best = j;
        return best < 0 ? null : seen[best];
    }
}
