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
        // the context doesn't say which cell is asked: the clicked one (while the context decides whether it replaces
        // it) or the one it places into; vanilla asks both with the same context
        BlockPos at = ctx.getClickedPos();
        if (!ctx.replacingClickedOnBlock()) {
            BlockPos hit = at.relative(ctx.getClickedFace().getOpposite());
            if (level.getBlockState(hit) == state) at = hit;
        }
        LatticeWorld w = LatticeWorld.of(l.parent());
        Cell cell = new Cell(l.lattice(), l.toAbsX(at.getX()), l.geometry().toAbsY(at.getY()), l.toAbsZ(at.getZ()));
        if (l.lattice() > 0) return split && w.volumeReplaceable(cell);
        if (split) return false;
        Info<BlockState> info = w.classify(cell.k(), cell.x(), cell.y(), cell.z());
        if (info.kind() != Kind.COVERED || info.owner().k() > 0 || !replaceable(info.state())) return false;
        return ctx.getItemInHand().isEmpty() || !ctx.getItemInHand().is(info.state().getBlock().asItem());
    }
}
