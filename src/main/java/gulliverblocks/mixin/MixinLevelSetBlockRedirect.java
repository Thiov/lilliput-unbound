package gulliverblocks.mixin;

import gulliverblocks.common.EntryWriteGuard;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * While a forwarded callback of a contained block is running (see
 * EntryWriteGuard), setBlock calls targeting the host position are
 * routed into the containing entry instead of replacing the host —
 * this is what lets furnaces light up, levers flip, repeaters tick
 * and crops grow at 1/8 scale.
 */
@Mixin(Level.class)
public abstract class MixinLevelSetBlockRedirect {

    @Inject(method = "setBlock(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;II)Z",
            at = @At("HEAD"), cancellable = true)
    private void gulliverblocks$redirectGuardedWrites(BlockPos pos, BlockState state, int flags,
                                                      int recursionLeft,
                                                      CallbackInfoReturnable<Boolean> cir) {
        if (EntryWriteGuard.tryRedirect((Level) (Object) this, pos, state, flags)) {
            cir.setReturnValue(true);
        }
    }
}
