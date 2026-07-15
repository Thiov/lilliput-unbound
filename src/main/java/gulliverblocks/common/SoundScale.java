package gulliverblocks.common;

import gulliverblocks.block.BigBlock;
import gulliverblocks.block.BigBlockEntity;
import gulliverblocks.block.MicroHostBlock;
import gulliverblocks.block.MicroHostBlockEntity;
import gulliverblocks.common.MicroEntry;
import gulliverblocks.init.GBBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Scales the sounds a scaled block makes to its size — a 1/8 chest squeaks
 * open quietly and only nearby, an 8x door groans low and carries far. Sound is
 * a client-side presentation, and every sound (local or received from the
 * server) funnels through ClientLevel.playSeededSound, so scaling there once —
 * by looking up the scaled block at the sound's position — catches chest lids,
 * door/trapdoor/gate/button/lever toggles, note blocks, bells and ambient
 * crackle alike, with no double-scaling.
 */
public final class SoundScale {
    private SoundScale() {}

    private static final ThreadLocal<Boolean> SUSPENDED = ThreadLocal.withInitial(() -> false);

    public static boolean suspended() {
        return SUSPENDED.get();
    }

    /** Re-emit the scaled sound without re-triggering the mixin. */
    public static void suspend(Runnable action) {
        SUSPENDED.set(true);
        try {
            action.run();
        } finally {
            SUSPENDED.set(false);
        }
    }

    /** Scale of the scaled block at the sound's position, or 1 if none. */
    public static float factorFor(Level level, double x, double y, double z) {
        BlockPos pos = BlockPos.containing(x, y, z);
        BlockState state = level.getBlockState(pos);
        if (state.is(GBBlocks.MICRO_HOST)) {
            MicroHostBlockEntity be = MicroHostBlock.host(level, pos);
            if (be != null && !be.entries.isEmpty()) {
                return nearestEntryScale(be, pos, x, y, z);
            }
        } else if (state.is(GBBlocks.BIG_BLOCK)) {
            BigBlockEntity be = BigBlock.cell(level, pos);
            BigBlockEntity master = be != null ? be.master() : null;
            if (master != null) return master.scale();
        }
        return 1.0F;
    }

    private static float nearestEntryScale(MicroHostBlockEntity be, BlockPos pos,
                                           double x, double y, double z) {
        double lx = (x - pos.getX()) * 8.0, ly = (y - pos.getY()) * 8.0, lz = (z - pos.getZ()) * 8.0;
        MicroEntry best = null;
        double bestDist = Double.MAX_VALUE;
        for (MicroEntry e : be.entries) {
            double cx = e.x + e.size / 2.0, cy = e.y + e.size / 2.0, cz = e.z + e.size / 2.0;
            double d = (cx - lx) * (cx - lx) + (cy - ly) * (cy - ly) + (cz - lz) * (cz - lz);
            if (d < bestDist) {
                bestDist = d;
                best = e;
            }
        }
        return best != null ? best.scale() : 1.0F;
    }
}
