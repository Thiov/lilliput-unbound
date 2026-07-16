package gulliverblocks.common;

import gulliverblocks.block.BigBlock;
import gulliverblocks.block.BigBlockEntity;
import gulliverblocks.block.MicroHostBlock;
import gulliverblocks.block.MicroHostBlockEntity;
import gulliverblocks.init.GBBlocks;
import gulliverblocks.item.ScaledBlockItem;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Container;
import net.minecraft.world.Containers;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Player-driven breaking of scaled blocks: a micro host loses only the
 * ENTRY under the crosshair (dropping its scaled item), and a big block
 * fells its whole structure and drops one scaled item — both with
 * correctly pitched sounds and correctly sized particle bursts.
 */
public final class BreakHandler {
    private BreakHandler() {}

    public static void register() {
        PlayerBlockBreakEvents.BEFORE.register(BreakHandler::beforeBreak);
    }

    private static boolean beforeBreak(Level level, Player player, BlockPos pos,
                                       BlockState state, BlockEntity blockEntity) {
        if (state.is(GBBlocks.MICRO_HOST)) {
            return handleMicro(level, player, pos, blockEntity);
        }
        if (state.is(GBBlocks.BIG_BLOCK)) {
            return handleBig(level, player, pos, blockEntity);
        }
        return true;
    }

    private static boolean handleMicro(Level level, Player player, BlockPos pos, BlockEntity be) {
        if (!(be instanceof MicroHostBlockEntity host)) return true;
        if (host.entries.isEmpty()) return false; // fluid-only host: not mineable, like real water
        if (level.isClientSide()) return false;  // server decides which entry goes

        MicroEntry e = MicroHostBlock.targetEntry(host, player);
        if (e == null) e = host.entries.get(0);

        // two-part blocks (doors/beds/tall plants): remove the paired half too,
        // and only the base half yields an item so one door -> one drop.
        net.minecraft.core.Direction pairDir =
                gulliverblocks.common.DoubleBlocks.pairDirection(e.state);
        if (pairDir != null) {
            int size = e.size;
            int gx = pos.getX() * 8 + e.x + pairDir.getStepX() * size;
            int gy = pos.getY() * 8 + e.y + pairDir.getStepY() * size;
            int gz = pos.getZ() * 8 + e.z + pairDir.getStepZ() * size;
            MicroHostBlockEntity.removeMicroAt(level, gx, gy, gz, size);
        }

        // drop exactly one item whichever half is broken: both halves are the
        // same block, and the paired half is removed above WITHOUT dropping, so
        // dropping unconditionally here yields one door/bed/plant (guarding on
        // isSecondaryHalf would drop nothing when the top half is mined).
        if (!player.getAbilities().instabuild) {
            Block.popResource(level, pos, ScaledBlockItem.of(e.state.getBlock(), e.step()));
        }
        breakEffects(level, pos, e.state, e.localBounds().move(pos), e.scale());
        host.removeEntry(e, true);
        if (host.isEmpty()) {
            level.removeBlock(pos, false);
        }
        return false;
    }

    private static boolean handleBig(Level level, Player player, BlockPos pos, BlockEntity be) {
        if (!(be instanceof BigBlockEntity cellBe)) return true;
        if (level.isClientSide()) return false;
        BigBlockEntity master = cellBe.master();
        if (master == null) {
            return true; // orphaned filler: let vanilla clean it up
        }

        // drop one item whichever half is mined (paired structure is torn down
        // below without dropping) — guarding on isSecondaryHalf would drop nothing.
        if (!player.getAbilities().instabuild) {
            Block.popResource(level, pos,
                    ScaledBlockItem.of(master.contained.getBlock(), master.step));
        }
        BlockEntity guest = master.getGuest();
        if (guest instanceof Container container) {
            Containers.dropContents(level, master.getBlockPos(), container);
        }
        int n = master.edgeCells();
        AABB bounds = new AABB(Vec3.atLowerCornerOf(master.getBlockPos()),
                Vec3.atLowerCornerOf(master.getBlockPos().offset(n, n, n)));
        breakEffects(level, pos, master.contained, bounds, master.scale());
        // two-part blocks: tear down the paired structure too
        net.minecraft.core.Direction pairDir =
                gulliverblocks.common.DoubleBlocks.pairDirection(master.contained);
        if (pairDir != null) {
            BlockPos pairedMaster = master.getBlockPos().relative(pairDir, n);
            if (level.getBlockEntity(pairedMaster) instanceof BigBlockEntity pbe && pbe.isMaster()) {
                BigBlock.teardown(level, pbe);
            }
        }
        BigBlock.teardown(level, master);
        return false;
    }

    /**
     * Scaled break sound + a particle burst made of the block's OWN texture,
     * with each shard sized to the block's scale and the count scaled with it:
     * a big block hurls a few large chunks, a micro block puffs a handful of
     * tiny specks — never the fixed-size 400-particle cloud vanilla would make.
     */
    public static void breakEffects(Level level, BlockPos pos, BlockState state,
                                    AABB bounds, float scale) {
        // Play the RAW break sound; MixinClientLevelSound scales pitch+range by
        // the block still present at pos (scaling here too would double it).
        SoundType sound = state.getSoundType();
        level.playSound(null, pos, sound.getBreakSound(), SoundSource.BLOCKS,
                (sound.getVolume() + 1.0F) / 2.0F,
                sound.getPitch() * 0.8F);
        if (level instanceof ServerLevel server) {
            float sizeMul = Mth.clamp(scale, 0.4F, 5.0F);
            int count = Mth.clamp(Math.round(24.0F * scale), 6, 100);
            Vec3 c = bounds.getCenter();
            server.sendParticles(new gulliverblocks.common.ScaledBlockParticleOption(state, sizeMul),
                    c.x, c.y, c.z, count,
                    bounds.getXsize() / 3.0, bounds.getYsize() / 3.0, bounds.getZsize() / 3.0,
                    0.05);
        }
    }
}
