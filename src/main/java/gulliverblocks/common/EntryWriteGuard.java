package gulliverblocks.common;

import java.util.ArrayDeque;
import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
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

    // ============================================================ growth capture
    //
    // Growth blocks (saplings, sugar cane, cactus, stems, bamboo) grow by
    // WRITING blocks at other positions — a tree feature setBlocks logs and
    // leaves across a region, cane setBlocks a stalk above. The plain guard
    // above cancels those foreign writes (a scaled block must never spill
    // full-size blocks into the world). Capture mode does the opposite: while a
    // grower's tick runs, it RECORDS every write as a (relative-pos, state) pair
    // and hands the world a synthetic, scaled-down view of itself so the vanilla
    // feature grows normally into empty space. The recorded structure is then
    // rebuilt at the block's own scale (a 1/8 sapling -> a 1/8 tree).

    /** Supplies the caller's scaled world to a capturing feature: what block, if
     *  any, actually occupies the scaled cell {@code rel} blocks from the origin. */
    @FunctionalInterface
    public interface CaptureEnv {
        BlockState scaledAt(int rx, int ry, int rz);
    }

    private record CaptureFrame(Level level, BlockPos base,
                                LinkedHashMap<BlockPos, BlockState> writes, CaptureEnv env) {}

    private static final ThreadLocal<CaptureFrame> CAPTURE = new ThreadLocal<>();
    /** Global fast-path gate: getBlockState is one of the hottest methods in the
     *  game, and its mixin calls {@link #captureRead} every time. This volatile
     *  is >0 only during the brief growth ticks, so the common path is a single
     *  volatile read + branch instead of a ThreadLocal lookup per world read. */
    private static final java.util.concurrent.atomic.AtomicInteger CAPTURE_ACTIVE =
            new java.util.concurrent.atomic.AtomicInteger();

    /**
     * Run {@code action} (a forwarded grower tick) with all writes captured and
     * all reads served from {@code env}. Returns the captured writes keyed by
     * position relative to {@code base}. Reentrancy-safe (saves/restores frame).
     */
    public static Map<BlockPos, BlockState> runCapturing(Level level, BlockPos base,
                                                         CaptureEnv env, Runnable action) {
        CaptureFrame prev = CAPTURE.get();
        LinkedHashMap<BlockPos, BlockState> writes = new LinkedHashMap<>();
        CAPTURE.set(new CaptureFrame(level, base.immutable(), writes, env));
        CAPTURE_ACTIVE.incrementAndGet();
        try {
            action.run();
        } finally {
            CAPTURE_ACTIVE.decrementAndGet();
            CAPTURE.set(prev);
        }
        return writes;
    }

    /** setBlock mixin hook: record a write during capture. @return true if consumed. */
    public static boolean tryCapture(Level level, BlockPos pos, BlockState state, int flags) {
        if (CAPTURE_ACTIVE.get() == 0) return false;
        CaptureFrame f = CAPTURE.get();
        if (f == null || f.level != level) return false;
        if (isOwnBlock(state)) return false; // never happens mid-capture, but stay safe
        f.writes.put(pos.subtract(f.base), state);
        return true;
    }

    /**
     * getBlockState mixin hook: serve the synthetic scaled world during capture.
     * Priority: a write the feature already made > the real scaled block there >
     * a support floor one block down (so trees/plants always find ground) > air.
     * Returns null when no capture is active (mixin falls through to vanilla).
     */
    public static BlockState captureRead(Level level, BlockPos pos) {
        if (CAPTURE_ACTIVE.get() == 0) return null;
        CaptureFrame f = CAPTURE.get();
        if (f == null || f.level != level) return null;
        BlockPos rel = pos.subtract(f.base);
        BlockState written = f.writes.get(rel);
        if (written != null) return written;
        BlockState scaled = f.env != null ? f.env.scaledAt(rel.getX(), rel.getY(), rel.getZ()) : null;
        if (scaled != null) return scaled;
        return rel.getY() == -1 ? Blocks.DIRT.defaultBlockState() : Blocks.AIR.defaultBlockState();
    }

    public static boolean isCapturing() {
        return CAPTURE.get() != null;
    }
}
