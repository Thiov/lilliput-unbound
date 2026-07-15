package gulliverblocks.common;

import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.core.BlockPos;

/**
 * Client-side counterpart of {@link EntryWriteGuard} for ambient particles.
 * A contained block's {@code animateTick} spawns particles in the [0,1] cube of
 * its logical world position (the host pos). While a frame is active, the
 * ClientLevel.addParticle mixin remaps each particle into the entry's actual
 * scaled sub-region so torch smoke, furnace glow, redstone dust etc. appear at
 * the right place and size on a scaled block.
 */
public final class ParticleRemap {
    private ParticleRemap() {}

    public record Frame(BlockPos base, double offX, double offY, double offZ, double scale) {
        public double tx(double x) { return base.getX() + offX + (x - base.getX()) * scale; }
        public double ty(double y) { return base.getY() + offY + (y - base.getY()) * scale; }
        public double tz(double z) { return base.getZ() + offZ + (z - base.getZ()) * scale; }
    }

    private static final ThreadLocal<Frame> FRAME = new ThreadLocal<>();
    private static final AtomicInteger ACTIVE = new AtomicInteger();

    /** Forward a contained block's animateTick with particles remapped into the
     *  entry's scaled sub-cell (offset in blocks, scale = fraction of a block). */
    public static void run(BlockPos base, double offX, double offY, double offZ, double scale,
                           Runnable action) {
        Frame prev = FRAME.get();
        FRAME.set(new Frame(base, offX, offY, offZ, scale));
        ACTIVE.incrementAndGet();
        try {
            action.run();
        } finally {
            ACTIVE.decrementAndGet();
            FRAME.set(prev);
        }
    }

    /** The active frame, or null (cheap volatile gate first for the addParticle hot path). */
    public static Frame active() {
        return ACTIVE.get() == 0 ? null : FRAME.get();
    }

    /** Run {@code action} with remapping temporarily disabled — used by the mixin
     *  to re-emit the transformed particle without re-triggering itself. */
    public static void suspend(Runnable action) {
        Frame prev = FRAME.get();
        int active = ACTIVE.get();
        FRAME.set(null);
        ACTIVE.set(0);
        try {
            action.run();
        } finally {
            ACTIVE.set(active);
            FRAME.set(prev);
        }
    }
}
