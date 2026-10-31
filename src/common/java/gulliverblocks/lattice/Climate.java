package gulliverblocks.lattice;

import net.minecraft.core.BlockPos;
import org.jspecify.annotations.Nullable;

/**
 * Weather, temperature and biome of scaled content are the real world's at
 * that spot (DESIGN.md 13, 23): while a lattice level runs its precipitation
 * tick, biome temperature is taken at the mapped world position and the
 * world's sea level, not at the lattice's own (8x taller) y.
 */
public final class Climate {
    private static final ThreadLocal<LatticeLevel> ACTIVE = new ThreadLocal<>();

    private Climate() {}

    static void run(LatticeLevel level, Runnable tick) {
        LatticeLevel before = ACTIVE.get();
        ACTIVE.set(level);
        try {
            tick.run();
        } finally {
            ACTIVE.set(before);
        }
    }

    /** The lattice level whose precipitation is being ticked, or null. */
    public static @Nullable LatticeLevel active() {
        return ACTIVE.get();
    }

    /** World position of the centre of a lattice level position. */
    public static BlockPos toWorld(LatticeLevel l, BlockPos pos) {
        double s = l.scale();
        return BlockPos.containing((l.toAbsX(pos.getX()) + 0.5) * s, (l.geometry().toAbsY(pos.getY()) + 0.5) * s,
                (l.toAbsZ(pos.getZ()) + 0.5) * s);
    }
}
