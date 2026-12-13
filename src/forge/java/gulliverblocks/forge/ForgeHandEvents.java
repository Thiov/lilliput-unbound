package gulliverblocks.forge;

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
//#if MC >= 1.21.2
import net.minecraftforge.common.util.Result;
//#else
//$$ import net.minecraftforge.common.MinecraftForge;
//$$ import net.minecraftforge.eventbus.api.Event.Result;
//#endif
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.level.BlockEvent;
import org.jspecify.annotations.Nullable;

/**
 * Forge's events for actions on lattice blocks: {@code BlockEvent.BreakEvent},
 * {@code PlayerInteractEvent.LeftClickBlock} and
 * {@code PlayerInteractEvent.RightClickBlock}, with the world and the world
 * block position (D120). The break event is posted directly, as on NeoForge
 * ({@code NeoForgeHandEvents}): the common hook's own checks are vanilla's,
 * which {@code Hands.destroy} runs in the block's lattice.
 */
public final class ForgeHandEvents implements HandEvents {
    /** Self-test only: real listeners on Forge's events that report to the probe (and cancel where it asks). */
    static void probe() {
        //#if MC >= 1.21.2
        BlockEvent.BreakEvent.BUS.addListener(e -> {
            return e.getLevel() instanceof net.minecraft.world.level.Level level
                    && gulliverblocks.debug.EventProbe.seen("break", level, e.getPlayer(), e.getPos());
        });
        PlayerInteractEvent.LeftClickBlock.BUS.addListener(e -> {
            return gulliverblocks.debug.EventProbe.seen("attack", e.getLevel(), e.getEntity(), e.getPos());
        });
        PlayerInteractEvent.RightClickBlock.BUS.addListener(e -> {
            return gulliverblocks.debug.EventProbe.seen("use", e.getLevel(), e.getEntity(), e.getPos());
        });
        //#else
        //$$ MinecraftForge.EVENT_BUS.addListener((BlockEvent.BreakEvent e) -> {
        //$$     if (e.getLevel() instanceof net.minecraft.world.level.Level level
        //$$             && gulliverblocks.debug.EventProbe.seen("break", level, e.getPlayer(), e.getPos())) e.setCanceled(true);
        //$$ });
        //$$ MinecraftForge.EVENT_BUS.addListener((PlayerInteractEvent.LeftClickBlock e) -> {
        //$$     if (gulliverblocks.debug.EventProbe.seen("attack", e.getLevel(), e.getEntity(), e.getPos())) e.setCanceled(true);
        //$$ });
        //$$ MinecraftForge.EVENT_BUS.addListener((PlayerInteractEvent.RightClickBlock e) -> {
        //$$     if (gulliverblocks.debug.EventProbe.seen("use", e.getLevel(), e.getEntity(), e.getPos())) e.setCanceled(true);
        //$$ });
        //#endif
    }

    @Override
    public boolean allowBreak(ServerPlayer player, ServerLevel world, BlockPos pos, BlockState state, @Nullable BlockEntity be) {
        //#if MC >= 1.21.2
        BlockEvent.BreakEvent event = new BlockEvent.BreakEvent(world, pos, state, player, Result.DEFAULT);
        return !BlockEvent.BreakEvent.BUS.post(event) && !event.getResult().isDenied();
        //#else
        //$$ return !MinecraftForge.EVENT_BUS.post(new BlockEvent.BreakEvent(world, pos, state, player));
        //#endif
    }

    @Override
    public boolean allowAttack(ServerPlayer player, ServerLevel world, BlockPos pos, Direction face) {
        PlayerInteractEvent.LeftClickBlock event = new PlayerInteractEvent.LeftClickBlock(player, pos, face,
                PlayerInteractEvent.LeftClickBlock.Action.convert(ServerboundPlayerActionPacket.Action.START_DESTROY_BLOCK));
        //#if MC >= 1.21.2
        return !PlayerInteractEvent.LeftClickBlock.BUS.post(event);
        //#else
        //$$ return !MinecraftForge.EVENT_BUS.post(event);
        //#endif
    }

    @Override
    public Use beforeUse(ServerPlayer player, ServerLevel world, InteractionHand hand, BlockHitResult worldHit) {
        PlayerInteractEvent.RightClickBlock event = new PlayerInteractEvent.RightClickBlock(player, hand, worldHit.getBlockPos(), worldHit);
        //#if MC >= 1.21.2
        boolean canceled = PlayerInteractEvent.RightClickBlock.BUS.post(event);
        //#else
        //$$ boolean canceled = MinecraftForge.EVENT_BUS.post(event);
        //#endif
        if (canceled) return new Use(event.getCancellationResult(), false, false);
        return new Use(null, event.getUseBlock() != Result.DENY, event.getUseItem() != Result.DENY);
    }
}
