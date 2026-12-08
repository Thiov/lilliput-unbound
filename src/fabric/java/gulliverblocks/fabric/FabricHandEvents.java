package gulliverblocks.fabric;

import gulliverblocks.hands.HandEvents;
import net.fabricmc.fabric.api.event.player.AttackBlockCallback;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import org.jspecify.annotations.Nullable;

/**
 * Fabric API's player events for actions on lattice blocks:
 * {@code PlayerBlockBreakEvents} (before, canceled, after),
 * {@code AttackBlockCallback} and {@code UseBlockCallback}, with the world
 * and the world block position (D120).
 */
public final class FabricHandEvents implements HandEvents {
    /** Self-test only: real listeners on Fabric's events that report to the probe (and cancel where it asks). */
    static void probe() {
        PlayerBlockBreakEvents.BEFORE.register((level, player, pos, state, be) -> !gulliverblocks.debug.EventProbe.seen("break", level, player, pos));
        PlayerBlockBreakEvents.AFTER.register((level, player, pos, state, be) -> gulliverblocks.debug.EventProbe.seen("after", level, player, pos));
        PlayerBlockBreakEvents.CANCELED.register((level, player, pos, state, be) -> gulliverblocks.debug.EventProbe.seen("canceled", level, player, pos));
        AttackBlockCallback.EVENT.register((player, level, hand, pos, face) ->
                gulliverblocks.debug.EventProbe.seen("attack", level, player, pos) ? InteractionResult.FAIL : InteractionResult.PASS);
        UseBlockCallback.EVENT.register((player, level, hand, hit) ->
                gulliverblocks.debug.EventProbe.seen("use", level, player, hit.getBlockPos()) ? InteractionResult.FAIL : InteractionResult.PASS);
    }

    @Override
    public boolean allowBreak(ServerPlayer player, ServerLevel world, BlockPos pos, BlockState state, @Nullable BlockEntity be) {
        if (PlayerBlockBreakEvents.BEFORE.invoker().beforeBlockBreak(world, player, pos, state, be)) return true;
        // Fabric API's own listener resends the world block to the player's connection (fake players have none)
        if (player.connection != null) PlayerBlockBreakEvents.CANCELED.invoker().onBlockBreakCanceled(world, player, pos, state, be);
        return false;
    }

    @Override
    public void afterBreak(ServerPlayer player, ServerLevel world, BlockPos pos, BlockState state, @Nullable BlockEntity be) {
        PlayerBlockBreakEvents.AFTER.invoker().afterBlockBreak(world, player, pos, state, be);
    }

    @Override
    public boolean allowAttack(ServerPlayer player, ServerLevel world, BlockPos pos, Direction face) {
        return AttackBlockCallback.EVENT.invoker().interact(player, world, InteractionHand.MAIN_HAND, pos, face) == InteractionResult.PASS;
    }

    @Override
    public Use beforeUse(ServerPlayer player, ServerLevel world, InteractionHand hand, BlockHitResult worldHit) {
        InteractionResult r = UseBlockCallback.EVENT.invoker().interact(player, world, hand, worldHit);
        return r == InteractionResult.PASS ? Use.DEFAULT : new Use(r, false, false);
    }
}
