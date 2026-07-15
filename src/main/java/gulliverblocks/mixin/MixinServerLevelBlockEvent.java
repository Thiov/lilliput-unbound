package gulliverblocks.mixin;

import gulliverblocks.block.BigBlock;
import gulliverblocks.block.MicroHostBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.BlockEventData;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * A guest block entity (a scaled chest) emits its lid-open block event for its
 * OWN block (ChestBlock) at the host position. Vanilla ServerLevel.doBlockEvent
 * checks {@code state.is(eventBlock)}, which fails on our host block, drops the
 * event, and — because the client packet is only broadcast when doBlockEvent
 * returns true — never tells clients to open. This forwards the event to the
 * host block's triggerEvent and returns its result so the packet is sent.
 */
@Mixin(ServerLevel.class)
public abstract class MixinServerLevelBlockEvent {

    @Inject(method = "doBlockEvent", at = @At("HEAD"), cancellable = true)
    private void gulliverblocks$forwardHostBlockEvent(BlockEventData data,
                                                      CallbackInfoReturnable<Boolean> cir) {
        ServerLevel self = (ServerLevel) (Object) this;
        BlockPos pos = data.pos();
        BlockState state = self.getBlockState(pos);
        if ((state.getBlock() instanceof MicroHostBlock || state.getBlock() instanceof BigBlock)
                && !state.is(data.block())) {
            cir.setReturnValue(state.triggerEvent(self, pos, data.paramA(), data.paramB()));
        }
    }
}
