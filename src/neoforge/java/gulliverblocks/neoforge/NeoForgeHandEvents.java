package gulliverblocks.neoforge;

import gulliverblocks.hands.HandEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.neoforge.common.CommonHooks;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.block.BreakBlockEvent;
import org.jspecify.annotations.Nullable;

/**
 * NeoForge's events for actions on lattice blocks: {@code BreakBlockEvent},
 * {@code PlayerInteractEvent.LeftClickBlock} and
 * {@code PlayerInteractEvent.RightClickBlock}, with the world and the world
 * block position (D120). The break event is posted directly: the common
 * hook's own pre-checks are vanilla's, which {@code Hands.destroy} runs in
 * the block's lattice, and its "tell the client the block is still there"
 * would send the lattice block's state for a world position.
 */
public final class NeoForgeHandEvents implements HandEvents {
    /** Self-test only: real listeners on NeoForge's events that report to the probe (and cancel where it asks). */
    static void probe() {
        NeoForge.EVENT_BUS.addListener((BreakBlockEvent e) -> {
            if (e.getLevel() instanceof net.minecraft.world.level.Level level
                    && gulliverblocks.debug.EventProbe.seen("break", level, e.getPlayer(), e.getPos())) e.setCanceled(true);
        });
        NeoForge.EVENT_BUS.addListener((PlayerInteractEvent.LeftClickBlock e) -> {
            if (gulliverblocks.debug.EventProbe.seen("attack", e.getLevel(), e.getEntity(), e.getPos())) e.setCanceled(true);
        });
        NeoForge.EVENT_BUS.addListener((PlayerInteractEvent.RightClickBlock e) -> {
            if (gulliverblocks.debug.EventProbe.seen("use", e.getLevel(), e.getEntity(), e.getPos())) e.setCanceled(true);
        });
    }

    @Override
    public boolean allowBreak(ServerPlayer player, ServerLevel world, BlockPos pos, BlockState state, @Nullable BlockEntity be) {
        BreakBlockEvent event = new BreakBlockEvent(world, pos, state, player);
        NeoForge.EVENT_BUS.post(event);
        return !event.isCanceled();
    }

    @Override
    public boolean allowAttack(ServerPlayer player, ServerLevel world, BlockPos pos, Direction face) {
        return !CommonHooks.onLeftClickBlock(player, pos, face, ServerboundPlayerActionPacket.Action.START_DESTROY_BLOCK).isCanceled();
    }

    @Override
    public Use beforeUse(ServerPlayer player, ServerLevel world, InteractionHand hand, BlockHitResult worldHit) {
        PlayerInteractEvent.RightClickBlock event = CommonHooks.onRightClickBlock(player, hand, worldHit.getBlockPos(), worldHit);
        if (event.isCanceled()) return new Use(event.getCancellationResult(), false, false);
        return new Use(null, !event.getUseBlock().isFalse(), !event.getUseItem().isFalse());
    }
}
