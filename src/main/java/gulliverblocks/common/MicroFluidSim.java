package gulliverblocks.common;

import gulliverblocks.block.MicroHostBlock;
import gulliverblocks.block.MicroHostBlockEntity;
import gulliverblocks.init.GBBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import static gulliverblocks.block.MicroHostBlockEntity.amt;
import static gulliverblocks.block.MicroHostBlockEntity.bit;
import static gulliverblocks.block.MicroHostBlockEntity.idx;
import static gulliverblocks.block.MicroHostBlockEntity.isFalling;
import static gulliverblocks.block.MicroHostBlockEntity.isSource;
import static gulliverblocks.block.MicroHostBlockEntity.set;

/**
 * Micro water and lava that look and behave like the real thing, scaled 1:1
 * onto the 8x8x8 grid. Each voxel is a vanilla fluid cell with an amount 1..8:
 * a placed voxel is a SOURCE, flow derives from sources with the level dropping
 * by the real vanilla amount per step (water 1, lava 2), water pours straight
 * down and spreads ~7 cells, lava ~3.
 *
 * The model is <b>pull-based</b>: a host derives every voxel from its own
 * sources and by READING its neighbours (the cell above, the four sides — into
 * adjacent hosts across the grid seam). It never writes into another host's
 * cells, so there is no push/clear oscillation across host boundaries. The one
 * exception is pouring DOWN into empty space, which must create a new host
 * once; that host then sustains itself by reading the fluid above it.
 */
public final class MicroFluidSim {
    private MicroFluidSim() {}

    private static final int WATER_DROP = 1;   // vanilla WaterFluid.getDropOff
    private static final int LAVA_DROP = 2;    // vanilla LavaFluid.getDropOff (overworld)
    private static final int WATER_DELAY = 5;  // vanilla WaterFluid.getTickDelay
    private static final int LAVA_DELAY = 30;  // vanilla LavaFluid.getTickDelay (overworld)
    private static final int G = 8;

    public static void tick(MicroHostBlockEntity be, int clock) {
        Level level = be.getLevel();
        if (level == null || level.isClientSide()) return;
        boolean changed = false;
        if (clock % WATER_DELAY == 0) changed |= step(be, false);
        if (clock % LAVA_DELAY == 0) changed |= step(be, true);
        changed |= interact(be);
        if (changed) be.markUpdated();
    }

    /** The six neighbouring hosts, resolved once per step (any may be null). */
    private record Neighbours(MicroHostBlockEntity up, MicroHostBlockEntity down,
                              MicroHostBlockEntity west, MicroHostBlockEntity east,
                              MicroHostBlockEntity north, MicroHostBlockEntity south) {}

    // ------------------------------------------------------------ one fluid step

    private static boolean step(MicroHostBlockEntity be, boolean isLava) {
        byte[] fluid = isLava ? be.lava : be.water;
        byte[] other = isLava ? be.water : be.lava;
        int dropOff = isLava ? LAVA_DROP : WATER_DROP;
        Level level = be.getLevel();
        BlockPos pos = be.getBlockPos();
        long[] solid = be.solidBits();
        Neighbours nb = neighbours(level, pos);
        byte[] next = new byte[512];

        // Which cells rest (through their own column) on actual solid ground.
        // A cell is grounded only if it sits on solid, on the other fluid, or on
        // a cell that is itself grounded — NOT merely on same-fluid that is still
        // falling. Only grounded cells spread horizontally; the rest keep falling
        // straight down, so a waterfall pours instead of ballooning into a slab.
        boolean[] grounded = computeGrounded(be, fluid, other, solid, nb, isLava);

        // Relax top-down so a falling column resolves in a single pass.
        for (int y = G - 1; y >= 0; y--) {
            for (int z = 0; z < G; z++) {
                for (int x = 0; x < G; x++) {
                    int i = idx(x, y, z);
                    if (bit(solid, i) || amt(other, i) > 0) continue;
                    if (isSource(fluid, i)) {
                        set(next, i, 8, true, false);
                        continue;
                    }
                    // fed from above? read the freshly-computed cell above, or the
                    // bottom row of the host directly above this one.
                    int aboveAmt = y < G - 1 ? amt(next, idx(x, y + 1, z))
                            : peek(nb.up, isLava, x, 0, z);
                    boolean fedAbove = aboveAmt > 0;

                    int best = fedAbove ? 8 : 0;

                    best = Math.max(best, sideFeed(fluid, grounded, nb, isLava, x, y, z, -1, 0, dropOff));
                    best = Math.max(best, sideFeed(fluid, grounded, nb, isLava, x, y, z, 1, 0, dropOff));
                    best = Math.max(best, sideFeed(fluid, grounded, nb, isLava, x, y, z, 0, -1, dropOff));
                    best = Math.max(best, sideFeed(fluid, grounded, nb, isLava, x, y, z, 0, 1, dropOff));

                    // a cell with fluid that does not rest on ground is falling
                    boolean falling = best > 0 && !grounded[i];

                    if (!isLava && best < 8 && sourceNeighbours(fluid, x, y, z) >= 2) {
                        boolean solidOrSourceBelow = y == 0 || bit(solid, idx(x, y - 1, z))
                                || (amt(fluid, idx(x, y - 1, z)) > 0 && isSource(fluid, idx(x, y - 1, z)));
                        if (solidOrSourceBelow) {
                            set(next, i, 8, true, false);
                            continue;
                        }
                    }
                    if (best > 0) set(next, i, best, false, falling);
                }
            }
        }

        boolean changed = false;
        for (int i = 0; i < 512; i++) {
            if (next[i] != fluid[i]) {
                fluid[i] = next[i];
                changed = true;
            }
        }
        // pour straight down into empty space, creating a host once (it then
        // sustains itself by reading this host's bottom row).
        for (int z = 0; z < G; z++) {
            for (int x = 0; x < G; x++) {
                if (amt(fluid, idx(x, 0, z)) > 0) {
                    changed |= pourDown(level, pos, nb.down, x, z, isLava);
                }
            }
        }
        return changed;
    }

    /** Amount a grounded neighbour (in this host, or across the seam into an
     *  adjacent host) would push into this cell: its amount minus the dropoff.
     *  A neighbour that is still falling (not grounded) never spreads sideways. */
    private static int sideFeed(byte[] fluid, boolean[] grounded, Neighbours nb, boolean isLava,
                                int x, int y, int z, int dx, int dz, int dropOff) {
        int nx = x + dx, nz = z + dz;
        if (nx >= 0 && nx < G && nz >= 0 && nz < G) {
            int n = idx(nx, y, nz);
            int a = amt(fluid, n);
            if (a <= 0 || !grounded[n]) return 0;
            return a - dropOff;
        }
        // across the grid seam into the neighbour host (assumed settled)
        MicroHostBlockEntity h = dx < 0 ? nb.west : dx > 0 ? nb.east : dz < 0 ? nb.north : nb.south;
        if (h == null) return 0;
        byte[] nf = isLava ? h.lava : h.water;
        int n = idx((nx + G) & 7, y, (nz + G) & 7);
        int a = amt(nf, n);
        if (a <= 0 || isFalling(nf, n)) return 0;
        return a - dropOff;
    }

    /**
     * Bottom-up "does this cell rest on solid ground" pass over the OLD state.
     * A cell is grounded if it sits on solid, on the other fluid, or on a cell
     * that is itself grounded; at the grid floor it is grounded only when the
     * world/host below actually supports it (not open air it pours into).
     */
    private static boolean[] computeGrounded(MicroHostBlockEntity be, byte[] fluid, byte[] other,
                                             long[] solid, Neighbours nb, boolean isLava) {
        boolean[] grounded = new boolean[512];
        boolean[] floorKnown = new boolean[G * G];
        boolean[] floor = new boolean[G * G];
        for (int y = 0; y < G; y++) {
            for (int z = 0; z < G; z++) {
                for (int x = 0; x < G; x++) {
                    int i = idx(x, y, z);
                    if (bit(solid, i) || amt(other, i) > 0) continue; // can't hold this fluid
                    if (y == 0) {
                        int c = z * G + x;
                        if (!floorKnown[c]) {
                            floor[c] = floorSupported(be, nb, x, z, isLava);
                            floorKnown[c] = true;
                        }
                        grounded[i] = floor[c];
                    } else {
                        int b = idx(x, y - 1, z);
                        grounded[i] = bit(solid, b) || amt(other, b) > 0
                                || (amt(fluid, b) > 0 && grounded[b]);
                    }
                }
            }
        }
        return grounded;
    }

    /** Whether fluid at the grid floor of this host rests on something (solid,
     *  a solid micro entry below, or fluid) rather than pouring into open air. */
    private static boolean floorSupported(MicroHostBlockEntity be, Neighbours nb,
                                          int x, int z, boolean isLava) {
        if (nb.down != null) {
            byte[] belowFluid = isLava ? nb.down.lava : nb.down.water;
            return amt(belowFluid, idx(x, G - 1, z)) > 0
                    || bit(nb.down.solidBits(), idx(x, G - 1, z));
        }
        BlockState s = be.getLevel().getBlockState(be.getBlockPos().below());
        return !s.getFluidState().isEmpty() || !(s.isAir() || s.canBeReplaced());
    }

    private static int peek(MicroHostBlockEntity h, boolean isLava, int x, int y, int z) {
        if (h == null) return 0;
        return amt(isLava ? h.lava : h.water, idx(x, y, z));
    }

    private static int sourceNeighbours(byte[] fluid, int x, int y, int z) {
        int c = 0;
        if (x > 0 && isSource(fluid, idx(x - 1, y, z)) && amt(fluid, idx(x - 1, y, z)) > 0) c++;
        if (x < G - 1 && isSource(fluid, idx(x + 1, y, z)) && amt(fluid, idx(x + 1, y, z)) > 0) c++;
        if (z > 0 && isSource(fluid, idx(x, y, z - 1)) && amt(fluid, idx(x, y, z - 1)) > 0) c++;
        if (z < G - 1 && isSource(fluid, idx(x, y, z + 1)) && amt(fluid, idx(x, y, z + 1)) > 0) c++;
        return c;
    }

    private static boolean pourDown(Level level, BlockPos pos, MicroHostBlockEntity belowHost,
                                    int x, int z, boolean isLava) {
        if (belowHost != null) {
            return false; // an existing host below pulls the fluid itself — don't push
        }
        BlockPos below = pos.below();
        if (level.isOutsideBuildHeight(below)) return false;
        BlockState state = level.getBlockState(below);
        if (!state.getFluidState().isEmpty()) return false; // swallowed by real fluid
        if (state.isAir() || state.canBeReplaced()) {
            level.setBlock(below, GBBlocks.MICRO_HOST.defaultBlockState()
                    .setValue(MicroHostBlock.LIGHT, isLava ? 10 : 0), 3);
            if (level.getBlockEntity(below) instanceof MicroHostBlockEntity host) {
                set(isLava ? host.lava : host.water, idx(x, G - 1, z), 8, false, true);
                host.markUpdated();
                return true;
            }
        }
        return false;
    }

    private static Neighbours neighbours(Level level, BlockPos pos) {
        return new Neighbours(
                MicroHostBlock.host(level, pos.above()), MicroHostBlock.host(level, pos.below()),
                MicroHostBlock.host(level, pos.west()), MicroHostBlock.host(level, pos.east()),
                MicroHostBlock.host(level, pos.north()), MicroHostBlock.host(level, pos.south()));
    }

    // ------------------------------------------------------------ lava + water

    /** Lava touching water solidifies: a source turns to obsidian, flow to
     *  cobblestone — the vanilla rule, at 1/8 scale. */
    private static boolean interact(MicroHostBlockEntity be) {
        boolean changed = false;
        for (int y = 0; y < G; y++) {
            for (int z = 0; z < G; z++) {
                for (int x = 0; x < G; x++) {
                    int i = idx(x, y, z);
                    if (amt(be.lava, i) <= 0) continue;
                    if (!touchesWater(be, x, y, z)) continue;
                    boolean source = isSource(be.lava, i);
                    be.lava[i] = 0;
                    BlockState stone = (source ? Blocks.OBSIDIAN : Blocks.COBBLESTONE).defaultBlockState();
                    be.addEntry(x, y, z, 1, stone, null);
                    Level level = be.getLevel();
                    level.playSound(null, be.getBlockPos(), SoundEvents.LAVA_EXTINGUISH,
                            SoundSource.BLOCKS, 0.3F, 2.0F + level.getRandom().nextFloat() * 0.4F);
                    changed = true;
                }
            }
        }
        return changed;
    }

    private static boolean touchesWater(MicroHostBlockEntity be, int x, int y, int z) {
        return (x > 0 && amt(be.water, idx(x - 1, y, z)) > 0)
                || (x < G - 1 && amt(be.water, idx(x + 1, y, z)) > 0)
                || (y > 0 && amt(be.water, idx(x, y - 1, z)) > 0)
                || (y < G - 1 && amt(be.water, idx(x, y + 1, z)) > 0)
                || (z > 0 && amt(be.water, idx(x, y, z - 1)) > 0)
                || (z < G - 1 && amt(be.water, idx(x, y, z + 1)) > 0);
    }
}
