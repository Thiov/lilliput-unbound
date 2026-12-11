package gulliverblocks.family;

import gulliverblocks.block.LatticeMarkerBlock;
import gulliverblocks.lattice.LatticeWorld;
import gulliverblocks.lattice.octree.LatticeOctree.Cell;
import gulliverblocks.seam.Seams;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

import java.util.function.Consumer;

/**
 * The shape port of DESIGN.md 6.3, coarse to fine (D350): when the block beside a split cell changes, the finer blocks
 * on that face of the split cell get vanilla's {@code updateShape} with what they now see there (the new block's
 * slice). A 1/8 wheat pops when the normal farmland under it turns to dirt or is broken, a 1/8 fence post joins a new
 * normal wall, a 1/8 observer facing a normal block sees it change. Structural changes (a marker as the new neighbour)
 * are not forwarded.
 */
public final class ShapePort {
    private static int depth;

    private ShapePort() {}

    /** A split cell's neighbour toward {@code toNeighbour} changed to {@code neighbour}. */
    public static void forward(LevelReader level, BlockPos pos, Direction toNeighbour, BlockState neighbour) {
        if (LatticeMarkerBlock.is(neighbour) || depth > 2) return;
        Seams.Site s = Seams.site(level, pos);
        if (s == null) return;
        depth++;
        try {
            face(s.world(), s.cell(), toNeighbour, at -> {
                ServerLevel fl = at.level();
                BlockPos fp = at.pos();
                BlockState st = fl.getBlockState(fp);
                if (st.isAir() || LatticeMarkerBlock.is(st)) return;
                BlockPos np = fp.relative(toNeighbour);
                BlockState updated = st.updateShape(fl, fl, fp, toNeighbour, np, fl.getBlockState(np), fl.getRandom());
                if (updated != st) Block.updateOrDestroy(st, updated, fl, fp, Block.UPDATE_ALL);
            });
        } finally {
            depth--;
        }
    }

    /** Owned, non-air cells of a split cell on its side toward {@code toward}, through finer split cells. */
    private static void face(LatticeWorld w, Cell cell, Direction toward, Consumer<LatticeWorld.At> out) {
        if (cell.k() - 1 < w.minLattice()) return;
        int axis = toward.getAxis().ordinal();
        int bit = toward.getAxisDirection() == Direction.AxisDirection.POSITIVE ? 1 : 0;
        for (int i = 0; i < 8; i++) {
            if (((i >> axis) & 1) != bit) continue;
            Cell c = cell.child(i);
            LatticeWorld.At at = w.at(c);
            if (at == null || at.state().isAir()) continue;
            if (at.state().getBlock() instanceof LatticeMarkerBlock m) {
                if (m.isSplit()) face(w, c, toward, out);
            } else {
                out.accept(at);
            }
        }
    }
}
