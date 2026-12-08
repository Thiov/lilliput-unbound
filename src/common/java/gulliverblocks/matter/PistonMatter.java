package gulliverblocks.matter;

import gulliverblocks.init.GBBlocks;
import gulliverblocks.lattice.LatticeLevel;
import gulliverblocks.lattice.LatticeWorld;
import gulliverblocks.lattice.octree.LatticeOctree.Cell;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.piston.PistonBaseBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.PushReaction;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * A piston pushing a split cell (DESIGN.md 12.5): the cell's whole finer
 * content moves as one rigid group by one cell of the piston's lattice. It
 * is immovable when any fine block inside is immovable by vanilla rules
 * (block entities, obsidian, extended pistons); fine blocks that pop when
 * pushed are destroyed and drop at their scale. A split cell counts as one
 * block against vanilla's push limit (a filled fraction, rounded up).
 *
 * How (D77): when the moving piston's structure resolves, each split cell in
 * it is taken out of vanilla's list, its content is read and cleared from
 * the octree (so vanilla's moving blocks find air there), and when vanilla
 * has moved the rest, the content is placed again one cell further. The fine
 * content arrives at once instead of sliding (no moving-piston animation in
 * the fine lattices yet). Only world and fine lattices: in a coarse lattice a
 * split cell is a view of world content and stays immovable.
 */
public final class PistonMatter {
    private record Leaf(Cell cell, BlockState state) {
    }

    private record Move(LatticeWorld world, Cell from, Direction dir, List<Leaf> leaves) {
    }

    private static int moving;
    /** The piston whose moveBlocks is resolving its structure now (other resolves meanwhile are dry runs). */
    private static @Nullable Level tokenLevel;
    private static @Nullable BlockPos tokenPos;
    private static final List<Move> PENDING = new ArrayList<>();

    private PistonMatter() {}

    // ------------------------------------------------------------------ PistonBaseBlock.isPushable

    /** Whether a split marker at this spot can be pushed; null for everything that isn't one. */
    public static @Nullable Boolean pushable(BlockState state, Level level, BlockPos pos, Direction dir, Direction connection) {
        if (state.getBlock() != GBBlocks.SPLIT || !(level instanceof ServerLevel sl)) return null;
        if (sl instanceof LatticeLevel l && l.lattice() > 0) return false;
        if (pos.getY() <= level.getMinY() || pos.getY() >= level.getMaxY() || !level.getWorldBorder().isWithinBounds(pos)) return false;
        LatticeWorld w = LatticeWorld.of(sl);
        List<Leaf> leaves = new ArrayList<>();
        Cell cell = cellOf(sl, pos);
        collect(w, cell, leaves, 0);
        if (connection != dir && !glued(sl, pos, cell, leaves, connection.getOpposite())) return false;
        for (Leaf leaf : leaves) {
            LatticeWorld.At at = w.at(leaf.cell());
            if (at == null) return false;
            if (leaf.state().getPistonPushReaction() == PushReaction.POPPED) continue;
            if (!PistonBaseBlock.isPushable(leaf.state(), at.level(), at.pos(), dir, false, dir)) return false;
        }
        return true;
    }

    /**
     * Glue (12.5, D155): a split cell dragged along by the slime or honey block
     * on its {@code face} (beside or behind it in the push) comes only when a
     * fine block inside touches that face and sticks to the block by vanilla's
     * rule (anything but the other glue: honey and slime don't stick to each
     * other, across scales too). It then moves whole, as the rigid group it is.
     * A cell that is pulled by a sticky piston's head, or simply pushed, isn't
     * asked.
     */
    private static boolean glued(ServerLevel level, BlockPos pos, Cell cell, List<Leaf> leaves, Direction face) {
        BlockState glue = level.getBlockState(pos.relative(face));
        boolean slime = glue.is(net.minecraft.world.level.block.Blocks.SLIME_BLOCK), honey = glue.is(net.minecraft.world.level.block.Blocks.HONEY_BLOCK);
        if (!slime && !honey) return true;
        for (Leaf leaf : leaves) {
            if (!onFace(cell, leaf.cell(), face)) continue;
            BlockState st = leaf.state();
            if (slime && st.is(net.minecraft.world.level.block.Blocks.HONEY_BLOCK) || honey && st.is(net.minecraft.world.level.block.Blocks.SLIME_BLOCK)) continue;
            return true;
        }
        return false;
    }

    private static boolean onFace(Cell top, Cell c, Direction face) {
        int shift = top.k() - c.k(), max = (1 << shift) - 1;
        int lx = c.x() - (top.x() << shift), ly = c.y() - (top.y() << shift), lz = c.z() - (top.z() << shift);
        return switch (face) {
            case WEST -> lx == 0;
            case EAST -> lx == max;
            case DOWN -> ly == 0;
            case UP -> ly == max;
            case NORTH -> lz == 0;
            case SOUTH -> lz == max;
        };
    }

    // ------------------------------------------------------------------ PistonBaseBlock.moveBlocks / PistonStructureResolver.resolve

    public static void beginMove(Level level, BlockPos pistonPos) {
        // Server thread only: clients run moveBlocks too, on their own thread.
        if (!(level instanceof ServerLevel)) return;
        moving++;
        tokenLevel = level;
        tokenPos = pistonPos.immutable();
    }

    /** The resolved structure of a real push: takes the split cells out of it and clears them. */
    public static void takeSplits(Level level, BlockPos pistonPos, List<BlockPos> toPush, Direction pushDirection) {
        if (!(level instanceof ServerLevel) || tokenLevel != level || !pistonPos.equals(tokenPos)) return;
        tokenLevel = null;
        tokenPos = null;
        if (!(level instanceof ServerLevel sl) || (sl instanceof LatticeLevel l && l.lattice() > 0)) return;
        LatticeWorld w = LatticeWorld.of(sl);
        for (int i = toPush.size() - 1; i >= 0; i--) {
            BlockPos pos = toPush.get(i);
            if (sl.getBlockState(pos).getBlock() != GBBlocks.SPLIT) continue;
            toPush.remove(i);
            Cell c = cellOf(sl, pos);
            List<Leaf> leaves = new ArrayList<>();
            collect(w, c, leaves, 0);
            List<Leaf> kept = new ArrayList<>();
            for (Leaf leaf : leaves) {
                if (leaf.state().getPistonPushReaction() == PushReaction.POPPED) {
                    LatticeWorld.At at = w.at(leaf.cell());
                    if (at != null) at.level().destroyBlock(at.pos(), true);
                } else {
                    kept.add(leaf);
                }
            }
            w.remove(c.k(), c.x(), c.y(), c.z());
            PENDING.add(new Move(w, c, pushDirection, kept));
        }
    }

    /** After vanilla moved the rest: the split cells' content arrives one cell further. */
    public static void endMove(Level level) {
        if (!(level instanceof ServerLevel)) return;
        tokenLevel = null;
        tokenPos = null;
        if (--moving > 0 || PENDING.isEmpty()) return;
        List<Move> todo = List.copyOf(PENDING);
        PENDING.clear();
        for (Move m : todo) {
            LatticeWorld w = m.world();
            List<Leaf> leaves = new ArrayList<>(m.leaves());
            // Supports first: full blocks, then the rest, bottom up.
            leaves.sort(Comparator.<Leaf>comparingInt(l -> l.state().isCollisionShapeFullBlock(EmptyBlockGetter.INSTANCE, BlockPos.ZERO) ? 0 : 1)
                    .thenComparingInt(l -> l.cell().y() << (l.cell().k() - w.minLattice())));
            for (Leaf leaf : leaves) {
                int shift = m.from().k() - leaf.cell().k();
                Cell c = leaf.cell();
                Direction d = m.dir();
                w.place(c.k(), c.x() + (d.getStepX() << shift), c.y() + (d.getStepY() << shift), c.z() + (d.getStepZ() << shift), leaf.state(), true);
            }
        }
    }

    // ------------------------------------------------------------------ helpers

    private static Cell cellOf(ServerLevel level, BlockPos pos) {
        if (level instanceof LatticeLevel l) {
            return new Cell(l.lattice(), l.toAbsX(pos.getX()), l.geometry().toAbsY(pos.getY()), l.toAbsZ(pos.getZ()));
        }
        return new Cell(0, pos.getX(), pos.getY(), pos.getZ());
    }

    /** Every non-air real block inside a split cell. */
    private static void collect(LatticeWorld w, Cell c, List<Leaf> out, int depth) {
        if (depth > 8 || c.k() - 1 < w.minLattice()) return;
        for (int i = 0; i < 8; i++) {
            Cell ch = c.child(i);
            LatticeWorld.At at = w.at(ch);
            if (at == null || at.state().isAir()) continue;
            if (at.state().getBlock() == GBBlocks.SPLIT) collect(w, ch, out, depth + 1);
            else out.add(new Leaf(ch, at.state()));
        }
    }
}
