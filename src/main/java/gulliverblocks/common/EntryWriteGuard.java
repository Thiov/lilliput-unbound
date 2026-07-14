package gulliverblocks.common;

import java.util.ArrayDeque;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

/**
 * The trick that lets contained blocks BEHAVE while living inside a
 * host: whenever we forward a vanilla callback (use, scheduled tick,
 * random tick, neighborChanged, guest block-entity ticker...) to a
 * contained BlockState, the contained code may call
 * level.setBlock(hostPos, newState, flags) — a furnace toggling LIT, a
 * lever flipping POWERED, a repeater updating DELAY, a crop advancing
 * AGE. Unguarded, that would REPLACE our host block with a full-size
 * block.
 *
 * While a guard frame is active for (level, pos), MixinLevelSetBlockRedirect
 * routes those writes back into the owning entry instead of the world.
 * Writes of a *different* block (fire spread, block destruction) are
 * swallowed for safety; air means "the contained block broke itself"
 * (redstone torch burnout has no analog here — we just remove the entry).
 */
public final class EntryWriteGuard {

    @FunctionalInterface
    public interface Sink {
        /** @return true if the write was consumed. */
        boolean accept(BlockState newState, int flags);
    }

    private record Frame(Level level, BlockPos pos, Sink sink) {}

    private static final ThreadLocal<ArrayDeque<Frame>> FRAMES =
            ThreadLocal.withInitial(ArrayDeque::new);

    public static void push(Level level, BlockPos pos, Sink sink) {
        FRAMES.get().push(new Frame(level, pos.immutable(), sink));
    }

    public static void pop() {
        FRAMES.get().pop();
    }

    /** Run a callback with writes to (level,pos) redirected into the sink. */
    public static void run(Level level, BlockPos pos, Sink sink, Runnable action) {
        push(level, pos, sink);
        try {
            action.run();
        } finally {
            pop();
        }
    }

    /**
     * Called from the Level.setBlock mixin. Returns true when the write
     * was intercepted (the mixin then cancels with a "success" result).
     */
    public static boolean tryRedirect(Level level, BlockPos pos, BlockState newState, int flags) {
        ArrayDeque<Frame> stack = FRAMES.get();
        if (stack.isEmpty()) return false;
        boolean frameOnThisLevel = false;
        for (Frame f : stack) {
            if (f.level == level) {
                frameOnThisLevel = true;
                if (f.pos.equals(pos)) {
                    return f.sink.accept(newState, flags);
                }
            }
        }
        // A contained block tried to write to a DIFFERENT position while its
        // callback is being forwarded — e.g. sugar cane growing a full-size
        // cane on top, or a sapling exploding into a full-size tree. Cancel
        // it: a scaled block must never spill full-size blocks into the world.
        // Our OWN structure writes (host / big-block cells, e.g. light
        // propagation across filler cells) pass through untouched.
        if (frameOnThisLevel && !isOwnBlock(newState)) {
            return true;
        }
        return false;
    }

    private static boolean isOwnBlock(BlockState state) {
        return state.is(gulliverblocks.init.GBBlocks.MICRO_HOST)
                || state.is(gulliverblocks.init.GBBlocks.BIG_BLOCK);
    }
}
