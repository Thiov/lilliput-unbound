package gulliverblocks.lattice;

import gulliverblocks.GBConfig;
import gulliverblocks.GulliverBlocks;
import gulliverblocks.lattice.octree.LatticeOctree;
import net.minecraft.server.level.ServerLevel;

import java.util.Map;
import java.util.WeakHashMap;

/**
 * Tick control of lattice levels (P8): the random-tick budget per lattice
 * (DESIGN.md 19) and the ticks swallowed in page band rows (5.3, D176).
 */
public final class LatticeTicks {
    /** Ticks swallowed in page band rows since the server started (self-test). */
    public static int bandBlockTicks, bandFluidTicks, bandRandomTicks;

    private LatticeTicks() {}

    /**
     * Time one lattice spent on random ticks in the current server tick.
     * Pure bookkeeping (unit tested): the caller supplies the clock.
     */
    public static final class Budget {
        private long tick = Long.MIN_VALUE;
        private long spent, started;
        private boolean running;
        private int skipped;
        private long warnedAt = Long.MIN_VALUE;

        /**
         * A chunk of this lattice is about to get its random ticks. False
         * when this tick's budget is used up (the chunk is skipped); a
         * budget of 0 or less never runs out.
         */
        public boolean begin(long serverTick, long now, long budgetNanos) {
            if (serverTick != tick) {
                tick = serverTick;
                spent = 0;
            }
            if (budgetNanos > 0 && spent >= budgetNanos) {
                skipped++;
                running = false;
                return false;
            }
            started = now;
            running = true;
            return true;
        }

        /** The chunk's random ticks are done. */
        public void end(long now) {
            if (!running) return;
            running = false;
            spent += Math.max(0, now - started);
        }

        public long spent() {
            return spent;
        }

        /** Chunks skipped since the last report; a report is due at most every {@code every} ticks. */
        public int report(long serverTick, long every) {
            if (skipped == 0 || (warnedAt != Long.MIN_VALUE && serverTick - warnedAt < every)) return 0;
            warnedAt = serverTick;
            int n = skipped;
            skipped = 0;
            return n;
        }
    }

    /** Per world dimension, one budget per lattice (index k + 8): all tiles and pages of a lattice share it. */
    private static final Map<ServerLevel, Budget[]> BUDGETS = new WeakHashMap<>();

    private static Budget budget(LatticeLevel l) {
        Budget[] all = BUDGETS.computeIfAbsent(l.parent(), p -> new Budget[17]);
        int i = l.lattice() + 8;
        if (all[i] == null) all[i] = new Budget();
        return all[i];
    }

    /** ServerLevel.tickChunk HEAD for a lattice level: false to skip this chunk's random ticks. */
    public static boolean beginChunk(LatticeLevel l) {
        int ms = GBConfig.INSTANCE.randomTickBudgetMs;
        Budget b = budget(l);
        long tick = l.getServer().getTickCount();
        if (b.begin(tick, System.nanoTime(), ms * 1_000_000L)) return true;
        int skipped = b.report(tick, 600);
        if (skipped > 0) {
            GulliverBlocks.LOGGER.warn("Lattice {} of {} used up its random-tick budget of {} ms per tick; {} chunk tick(s) skipped",
                    LatticeOctree.scaleName(l.lattice()), l.parent().dimension().identifier(), ms, skipped);
        }
        return false;
    }

    /** ServerLevel.tickChunk RETURN for a lattice level. */
    public static void endChunk(LatticeLevel l) {
        budget(l).end(System.nanoTime());
    }

    /** Whether a position is a band row of a page: a copy of the neighbouring page's cell, which ticks there. */
    public static boolean pageBand(ServerLevel level, int y) {
        return level instanceof LatticeLevel l && l.pages() != null && l.pages().isBandY(y);
    }
}
