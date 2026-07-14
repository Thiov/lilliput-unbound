package gulliverblocks.common;

import gulliverblocks.block.BigBlock;
import gulliverblocks.block.BigBlockEntity;
import gulliverblocks.block.MicroHostBlock;
import gulliverblocks.block.MicroHostBlockEntity;
import gulliverblocks.init.GBBlocks;
import gulliverblocks.item.ScaledBlockItem;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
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
        if (host.entries.isEmpty()) return true; // fluid-only host: break it whole
        if (level.isClientSide()) return false;  // server decides which entry goes

        MicroEntry e = MicroHostBlock.targetEntry(host, player);
        if (e == null) e = host.entries.get(0);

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
        BigBlock.teardown(level, master);
        return false;
    }

    /** Scaled break sound + a particle burst sized to the broken volume. */
    public static void breakEffects(Level level, BlockPos pos, BlockState state,
                                    AABB bounds, float scale) {
        SoundType sound = state.getSoundType();
        level.playSound(null, pos, sound.getBreakSound(), SoundSource.BLOCKS,
                (sound.getVolume() + 1.0F) / 2.0F * ScaleMath.volumeFor(scale),
                sound.getPitch() * 0.8F * ScaleMath.pitchFor(scale));
        if (level instanceof ServerLevel server) {
            int count = Math.max(4, (int) (24 * scale * scale));
            server.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, state),
                    bounds.getCenter().x, bounds.getCenter().y, bounds.getCenter().z,
                    Math.min(count, 400),
                    bounds.getXsize() / 3.0, bounds.getYsize() / 3.0, bounds.getZsize() / 3.0,
                    0.05);
        }
    }
}
