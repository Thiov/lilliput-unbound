package gulliverblocks.mixin;

import gulliverblocks.common.EntryWriteGuard;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * The read half of growth capture (see {@link EntryWriteGuard}). While a
 * grower's tick is being captured, a tree feature (and cane/cactus/stem) reads
 * the world back mid-placement — "is there air above?", "is this a log I just
 * placed?", "is the ground below solid?". Those reads are served the synthetic
 * scaled-down view so the feature grows into empty space instead of seeing our
 * host block and aborting. Inactive (returns immediately) whenever nothing is
 * being captured, so the normal getBlockState hot path is untouched.
 */
@Mixin(Level.class)
public abstract class MixinLevelGetBlockRedirect {

    @Inject(method = "getBlockState(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/block/state/BlockState;",
            at = @At("HEAD"), cancellable = true)
    private void gulliverblocks$captureRead(BlockPos pos, CallbackInfoReturnable<BlockState> cir) {
        BlockState s = EntryWriteGuard.captureRead((Level) (Object) this, pos);
        if (s != null) cir.setReturnValue(s);
    }

    @Inject(method = "getFluidState(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/material/FluidState;",
            at = @At("HEAD"), cancellable = true)
    private void gulliverblocks$captureFluidRead(BlockPos pos, CallbackInfoReturnable<FluidState> cir) {
        BlockState s = EntryWriteGuard.captureRead((Level) (Object) this, pos);
        if (s != null) cir.setReturnValue(s.getFluidState());
    }
}
