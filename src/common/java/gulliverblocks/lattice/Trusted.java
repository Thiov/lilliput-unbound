package gulliverblocks.lattice;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;

import java.util.ArrayDeque;
import java.util.function.BooleanSupplier;

/**
 * Marks the octree's own block writes. Only those may write markers, write
 * into cells the writing lattice doesn't own, or overwrite markers in the
 * world without a repair.
 *
 * Trust covers exactly one chunk write: the first write of the block being
 * written, at its level and position. Everything vanilla does in reaction
 * (neighbour updates, blocks popping off, even a later write to the same
 * position, such as a just-placed plant that can't survive) is ordinary
 * code and passes the guard like any other write. The self-test's property
 * run found both ways the looser versions of this rule leak.
 */
public final class Trusted {
    private static final int PENDING = 0, ACTIVE = 1, DONE = 2;

    private static final class Write {
        final Level level;
        final BlockPos pos;
        int state = PENDING;

        Write(Level level, BlockPos pos) {
            this.level = level;
            this.pos = pos;
        }

        boolean is(Level l, BlockPos p) {
            return level == l && pos.equals(p);
        }
    }

    private static final ThreadLocal<ArrayDeque<Write>> STACK = ThreadLocal.withInitial(ArrayDeque::new);
    /** Open trusted writes (server thread only); lets the world's hot path skip the thread-local. */
    private static int open;

    private Trusted() {}

    public static boolean write(Level level, BlockPos pos, BooleanSupplier write) {
        ArrayDeque<Write> stack = STACK.get();
        stack.push(new Write(level, pos.immutable()));
        open++;
        try {
            return write.getAsBoolean();
        } finally {
            open--;
            stack.pop();
        }
    }

    /** LatticeLevel.setBlock: whether this call is the octree's own write (and not a reaction to it). */
    public static boolean begin(Level level, BlockPos pos) {
        if (open == 0) return false;
        Write top = STACK.get().peek();
        if (top == null || top.state != PENDING || !top.is(level, pos)) return false;
        top.state = ACTIVE;
        return true;
    }

    /** Whether the innermost open trusted write (or the reactions to it) is at this level and position (seam/SeamRedstone, D330). */
    public static boolean isWriting(Level level, BlockPos pos) {
        if (open == 0) return false;
        Write top = STACK.get().peek();
        return top != null && top.is(level, pos);
    }

    /** LevelChunk.setBlockState, after the write: whether this chunk write was the octree's own. */
    public static boolean chunkWritten(Level level, BlockPos pos) {
        if (open == 0) return false;
        Write top = STACK.get().peek();
        if (top == null || top.state == DONE || !top.is(level, pos)) return false;
        top.state = DONE;
        return true;
    }
}
