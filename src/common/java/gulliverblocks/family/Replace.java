package gulliverblocks.family;

import gulliverblocks.block.LatticeMarkerBlock;
import gulliverblocks.lattice.LatticeLevel;
import gulliverblocks.lattice.LatticeWorld;
import gulliverblocks.lattice.octree.LatticeOctree.Cell;
import gulliverblocks.lattice.octree.LatticeOctree.Info;
import gulliverblocks.lattice.octree.LatticeOctree.Kind;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Placing into replaceable cells across scales (R7, D369). Vanilla places a block into a cell holding short grass, a
 * flower, one snow layer or another replaceable block by replacing it (no drops). Across scales the same holds: a
 * 1/8 block placed into a world cell of short grass takes the grass's place (the grass goes, the cell splits to hold
 * the 1/8 block), and a 2x block may stand where its volume holds only air and replaceable world blocks. The cover of a
 * replaceable owner answers {@code canBeReplaced} like its owner (not for the owner's own item: short grass isn't
 * replaced by short grass, snow only at one layer); the lattice's guard removes the owner before splitting.
 */
public final class Replace {
    private Replace() {}

    /** A block another lattice's block may replace: vanilla-replaceable, no fluid, no block entity, snow at one layer. */
    public static boolean replaceable(BlockState s) {
        if (s == null || s.isAir() || LatticeMarkerBlock.is(s) || !s.canBeReplaced() || !s.getFluidState().isEmpty() || s.hasBlockEntity()) return false;
        return !(s.getBlock() instanceof SnowLayerBlock) || s.getValue(SnowLayerBlock.LAYERS) == 1;
    }

    /**
     * {@code LatticeMarkerBlock.canBeReplaced(state, context)}: a cover in a fine lattice whose owner (the world's or a
     * finer lattice's block) is replaceable, or a coarse lattice's split cell whose volume holds only air and
     * replaceable world blocks. Never in the world (markers there are only the octree's).
     */
    public static boolean marker(boolean split, BlockState state, BlockPlaceContext ctx) {
        Level level = ctx.getLevel();
        if (!(level instanceof LatticeLevel l) || level.isClientSide()) return false;
        // the context doesn't say which cell is asked (D389): its own asks are always its clicked position (while the
        // constructor asks the clicked cell, replaceClicked is still true), other asks (a door's upper half, a bed's
        // head, a tall plant's top) are a neighbour of it: the one neighbour presenting the asked state, else refused
        BlockPos at = ctx.getClickedPos();
        if (level.getBlockState(at) != state) {
            BlockPos found = null;
            for (net.minecraft.core.Direction d : net.minecraft.core.Direction.values()) {
                BlockPos n = at.relative(d);
                if (level.getBlockState(n) != state) continue;
                if (found != null) return false;
                found = n;
            }
            if (found == null) return false;
            at = found;
        }
        LatticeWorld w = LatticeWorld.of(l.parent());
        Cell cell = new Cell(l.lattice(), l.toAbsX(at.getX()), l.geometry().toAbsY(at.getY()), l.toAbsZ(at.getZ()));
        boolean ok;
        if (l.lattice() > 0) {
            ok = split && w.volumeReplaceable(cell);
        } else {
            Info<BlockState> info = split ? null : w.classify(cell.k(), cell.x(), cell.y(), cell.z());
            ok = info != null && info.kind() == Kind.COVERED && info.owner().k() <= 0 && replaceable(info.state())
                    && (ctx.getItemInHand().isEmpty() || !ctx.getItemInHand().is(info.state().getBlock().asItem()));
        }
        if (ok) APPROVED.set(new Approval(l, at.immutable()));
        return ok;
    }

    private record Approval(Level level, BlockPos pos) {
    }

    /** The cell a placement context was last told it may replace (the guard removes a replaceable owner only there). */
    private static final ThreadLocal<Approval> APPROVED = new ThreadLocal<>();

    /** Whether a write into this lattice cell follows a placement context that may replace its owner (consumed). */
    public static boolean approved(Level level, BlockPos pos) {
        Approval a = APPROVED.get();
        if (a == null || a.level() != level || !a.pos().equals(pos)) return false;
        APPROVED.remove();
        return true;
    }
}
