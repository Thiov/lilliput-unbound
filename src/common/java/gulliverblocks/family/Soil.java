package gulliverblocks.family;

import gulliverblocks.block.LatticeMarkerBlock;
import gulliverblocks.lattice.LatticeWorld;
import gulliverblocks.lattice.octree.LatticeOctree.Cell;
import gulliverblocks.seam.Seams;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import org.jspecify.annotations.Nullable;

import java.util.function.Predicate;

/**
 * What a block of one scale stands on, grows in and is lit by when the block next to it is of another scale
 * (D350; DESIGN.md 13, "soil read through slices"). Vanilla asks "what is below me" with {@code getBlockState}
 * and checks the answer's identity (farmland, dirt, sand, soul sand, netherrack, hay, a lodestone...). At a seam
 * that answer is a marker. Where such identity questions are asked (the mixins in {@code mixin/family}) the marker
 * reads as the real block behind it:
 * <ul>
 * <li>a <b>cover</b> (finer lattice, coarser block) reads as its owner: the top slice of a normal farmland is
 * farmland, with the owner's moisture; a 1/8 wheat grows on it;</li>
 * <li>a <b>split cell</b> (coarser lattice, finer blocks) reads as a block X when its whole top face is X (a normal
 * sapling on a split cell full of 1/8 dirt), else stays the marker; for what stands <i>above</i> a block (farmland
 * kept by the crops on it) a split cell reads as the first block on its bottom face that answers the question.</li>
 * </ul>
 * Shapes are never asked through this: support and collision stay the slices' and aggregates' (6.1, 6.2).
 */
public final class Soil {
    private Soil() {}

    /** {@code level.getBlockState(pos)}, with a marker read as the real block for an identity question (see the class). */
    public static BlockState read(BlockGetter level, BlockPos pos) {
        BlockState st = level.getBlockState(pos);
        if (!(st.getBlock() instanceof LatticeMarkerBlock m)) return st;
        BlockState real = real(level, pos, m.isSplit());
        return real == null ? st : real;
    }

    /**
     * What stands on a block, read at {@code above}: a split cell reads as the first block on its bottom face that
     * {@code wanted} accepts (a 1/8 crop keeps the normal farmland under it), a cover as its owner.
     */
    public static BlockState readAbove(BlockGetter level, BlockPos above, Predicate<BlockState> wanted) {
        BlockState st = level.getBlockState(above);
        if (!(st.getBlock() instanceof LatticeMarkerBlock m)) return st;
        Seams.Site s = Seams.site(level, above);
        if (s == null) return st;
        BlockState real = m.isSplit() ? face(s.world(), s.cell(), false, wanted) : owner(s.world(), s.cell());
        return real == null ? st : real;
    }

    /** The real block a marker at {@code pos} stands for in an identity question, or null when it has none. */
    public static @Nullable BlockState real(BlockGetter level, BlockPos pos, boolean split) {
        Seams.Site s = Seams.site(level, pos);
        if (s == null) return null;
        return split ? uniformTop(s.world(), s.cell()) : owner(s.world(), s.cell());
    }

    private static @Nullable BlockState owner(LatticeWorld w, Cell cell) {
        LatticeWorld.At o = w.ownerOf(cell);
        return o == null ? null : o.state();
    }

    /** The block a split cell's whole top face is made of, or null when it isn't one block all over. */
    public static @Nullable BlockState uniformTop(LatticeWorld w, Cell cell) {
        if (cell.k() - 1 < w.minLattice()) return null;
        BlockState found = null;
        for (int i = 0; i < 8; i++) {
            if (((i >> 1) & 1) == 0) continue;
            Cell c = cell.child(i);
            LatticeWorld.At at = w.at(c);
            if (at == null) return null;
            BlockState s = at.state();
            if (s.getBlock() instanceof LatticeMarkerBlock mk) {
                if (!mk.isSplit()) return null;
                s = uniformTop(w, c);
                if (s == null) return null;
            }
            if (s.isAir()) return null;
            if (found == null) found = s;
            else if (found.getBlock() != s.getBlock()) return null;
        }
        return found;
    }

    /** The first real block on a split cell's top (or bottom) face that {@code wanted} accepts, or null. */
    private static @Nullable BlockState face(LatticeWorld w, Cell cell, boolean top, Predicate<BlockState> wanted) {
        if (cell.k() - 1 < w.minLattice()) return null;
        for (int i = 0; i < 8; i++) {
            if ((((i >> 1) & 1) == 1) != top) continue;
            Cell c = cell.child(i);
            LatticeWorld.At at = w.at(c);
            if (at == null || at.state().isAir()) continue;
            BlockState s = at.state();
            if (s.getBlock() instanceof LatticeMarkerBlock mk) {
                if (!mk.isSplit()) continue;
                s = face(w, c, top, wanted);
                if (s != null) return s;
                continue;
            }
            if (wanted.test(s)) return s;
        }
        return null;
    }
}
