package gulliverblocks.common;

import gulliverblocks.block.MicroHostBlock;
import gulliverblocks.block.MicroHostBlockEntity;
import gulliverblocks.init.GBBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import static gulliverblocks.block.MicroHostBlockEntity.bit;
import static gulliverblocks.block.MicroHostBlockEntity.idx;
import static gulliverblocks.block.MicroHostBlockEntity.setBit;

/**
 * Finite micro-fluid: every water/lava voxel is 1/512 of a block and is
 * CONSERVED. Voxels fall, settle sideways like a granular fluid, pour
 * down into the world (creating new hosts under themselves), flow
 * sideways into adjacent existing hosts, and get absorbed by touching
 * full-size fluid. Lava voxels meeting water voxels freeze into
 * 1/8-scale cobblestone — the classic interaction, miniaturized.
 */
public final class MicroFluidSim {
    private MicroFluidSim() {}

    public static void tick(MicroHostBlockEntity be) {
        Level level = be.getLevel();
        if (level == null || level.isClientSide()) return;
        RandomSource random = level.getRandom();
        boolean changed = false;
        changed |= tickFluid(be, be.water, be.lava, false, random);
        changed |= tickFluid(be, be.lava, be.water, true, random);
        changed |= interact(be);
        if (changed) {
            be.markUpdated();
        }
    }

    private static boolean tickFluid(MicroHostBlockEntity be, long[] fluid, long[] other,
                                     boolean isLava, RandomSource random) {
        Level level = be.getLevel();
        BlockPos pos = be.getBlockPos();
        long[] solid = be.solidBits();
        boolean changed = false;

        // gravity, bottom-up so columns cascade quickly
        for (int y = 0; y < 8; y++) {
            for (int z = 0; z < 8; z++) {
                for (int x = 0; x < 8; x++) {
                    int i = idx(x, y, z);
                    if (!bit(fluid, i)) continue;

                    if (y > 0) {
                        int below = idx(x, y - 1, z);
                        if (!bit(solid, below) && !bit(fluid, below) && !bit(other, below)) {
                            setBit(fluid, i, false);
                            setBit(fluid, below, true);
                            changed = true;
                            continue;
                        }
                    } else if (pourIntoWorldBelow(be, fluid, isLava, x, z)) {
                        setBit(fluid, i, false);
                        changed = true;
                        continue;
                    }

                    // settle sideways when supported: pick a random free side
                    int dir = random.nextInt(4);
                    for (int k = 0; k < 4; k++) {
                        int d = (dir + k) & 3;
                        int nx = x + (d == 0 ? 1 : d == 1 ? -1 : 0);
                        int nz = z + (d == 2 ? 1 : d == 3 ? -1 : 0);
                        if (nx >= 0 && nx < 8 && nz >= 0 && nz < 8) {
                            int n = idx(nx, y, nz);
                            if (!bit(solid, n) && !bit(fluid, n) && !bit(other, n)) {
                                // only move if it levels out (target can fall or we sit on a heap)
                                boolean targetFalls = y > 0 && !bit(solid, idx(nx, y - 1, nz))
                                        && !bit(fluid, idx(nx, y - 1, nz)) && !bit(other, idx(nx, y - 1, nz));
                                boolean onHeap = y > 0 && bit(fluid, idx(x, y - 1, z));
                                if (targetFalls || onHeap) {
                                    setBit(fluid, i, false);
                                    setBit(fluid, n, true);
                                    changed = true;
                                    break;
                                }
                            }
                        } else {
                            // same settling gate as in-host moves — without it a
                            // boundary voxel ping-pongs A->B->A every tick forever,
                            // spamming BE-sync packets on both hosts.
                            boolean onHeap = y > 0 && bit(fluid, idx(x, y - 1, z));
                            if (flowIntoNeighborHost(level, pos, isLava, x, y, z, nx, nz, onHeap)) {
                                setBit(fluid, i, false);
                                changed = true;
                                break;
                            }
                        }
                    }
                }
            }
        }
        return changed;
    }

    /** Bottom voxel leaves the cell: absorbed by fluid below, or poured into a host below. */
    private static boolean pourIntoWorldBelow(MicroHostBlockEntity be, long[] fluid,
                                              boolean isLava, int x, int z) {
        Level level = be.getLevel();
        BlockPos below = be.getBlockPos().below();
        if (level.isOutsideBuildHeight(below)) return true; // spills into the void
        BlockState state = level.getBlockState(below);
        if (!state.getFluidState().isEmpty()) return true;  // absorbed by big fluid
        if (level.getBlockEntity(below) instanceof MicroHostBlockEntity host) {
            int top = idx(x, 7, z);
            long[] target = isLava ? host.lava : host.water;
            long[] otherT = isLava ? host.water : host.lava;
            if (!bit(host.solidBits(), top) && !bit(target, top) && !bit(otherT, top)) {
                setBit(target, top, true);
                host.markUpdated();
                return true;
            }
            return false;
        }
        if (state.isAir() || state.canBeReplaced()) {
            level.setBlock(below, GBBlocks.MICRO_HOST.defaultBlockState()
                    .setValue(MicroHostBlock.LIGHT, isLava ? 10 : 0), 3);
            if (level.getBlockEntity(below) instanceof MicroHostBlockEntity host) {
                setBit(isLava ? host.lava : host.water, idx(x, 7, z), true);
                host.markUpdated();
                return true;
            }
        }
        return false;
    }

    /** Sideways overflow into an EXISTING adjacent host (never creates new hosts laterally). */
    private static boolean flowIntoNeighborHost(Level level, BlockPos pos, boolean isLava,
                                                int x, int y, int z, int nx, int nz, boolean sourceOnHeap) {
        BlockPos npos = pos.offset(nx < 0 ? -1 : nx > 7 ? 1 : 0, 0, nz < 0 ? -1 : nz > 7 ? 1 : 0);
        if (!(level.getBlockEntity(npos) instanceof MicroHostBlockEntity host)) return false;
        int wx = (nx + 8) & 7;
        int wz = (nz + 8) & 7;
        int i = idx(wx, y, wz);
        long[] target = isLava ? host.lava : host.water;
        long[] otherT = isLava ? host.water : host.lava;
        long[] solid = host.solidBits();
        if (bit(solid, i) || bit(target, i) || bit(otherT, i)) return false;
        // settling gate: only overflow if the destination will fall inside the
        // neighbor, or the source voxel sits on its own fluid. Without this the
        // voxel oscillates across the boundary forever.
        boolean targetFalls = y > 0 && !bit(solid, idx(wx, y - 1, wz))
                && !bit(target, idx(wx, y - 1, wz)) && !bit(otherT, idx(wx, y - 1, wz));
        if (!targetFalls && !sourceOnHeap) return false;
        setBit(target, i, true);
        host.markUpdated();
        return true;
    }

    /** Lava voxel orthogonally touching water: freeze into 1/8-scale cobblestone. */
    private static boolean interact(MicroHostBlockEntity be) {
        boolean changed = false;
        for (int y = 0; y < 8; y++) {
            for (int z = 0; z < 8; z++) {
                for (int x = 0; x < 8; x++) {
                    int i = idx(x, y, z);
                    if (!bit(be.lava, i)) continue;
                    if (touchesWater(be, x, y, z)) {
                        setBit(be.lava, i, false);
                        be.addEntry(x, y, z, 1, Blocks.COBBLESTONE.defaultBlockState(), null);
                        Level level = be.getLevel();
                        level.playSound(null, be.getBlockPos(), SoundEvents.LAVA_EXTINGUISH,
                                SoundSource.BLOCKS, 0.3F, 2.0F + level.getRandom().nextFloat() * 0.4F);
                        changed = true;
                    }
                }
            }
        }
        return changed;
    }

    private static boolean touchesWater(MicroHostBlockEntity be, int x, int y, int z) {
        return (x > 0 && bit(be.water, idx(x - 1, y, z))) || (x < 7 && bit(be.water, idx(x + 1, y, z)))
                || (y > 0 && bit(be.water, idx(x, y - 1, z))) || (y < 7 && bit(be.water, idx(x, y + 1, z)))
                || (z > 0 && bit(be.water, idx(x, y, z - 1))) || (z < 7 && bit(be.water, idx(x, y, z + 1)));
    }
}
