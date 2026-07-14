package gulliverblocks.mixin;

import gulliverblocks.block.MicroHostBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Scheduled block ticks are dispatched as (pos, Block) and silently
 * dropped when the block at pos no longer matches. Contained blocks
 * schedule ticks under their OWN Block (buttons un-pressing, repeaters
 * advancing, observers pulsing) while the world position holds our
 * host — route those ticks into the matching entry.
 */
@Mixin(ServerLevel.class)
public abstract class MixinServerLevelTickDispatch {

    @Inject(method = "tickBlock(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/Block;)V",
            at = @At("HEAD"))
    private void gulliverblocks$forwardEntryTicks(BlockPos pos, Block block, CallbackInfo ci) {
        ServerLevel self = (ServerLevel) (Object) this;
        if (self.getBlockState(pos).is(block)) return; // vanilla will handle it
        BlockEntity be = self.getBlockEntity(pos);
        if (be instanceof MicroHostBlockEntity host) {
            host.forwardScheduledTick(block);
        }
    }
}
