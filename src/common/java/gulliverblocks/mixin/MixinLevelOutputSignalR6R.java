package gulliverblocks.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** A container changing tells the comparators of other lattices that read it (D335). */
@Mixin(Level.class)
public abstract class MixinLevelOutputSignalR6R {
    @Inject(method = "updateNeighbourForOutputSignal", at = @At("TAIL"))
    private void gb$r6rAcross(BlockPos pos, Block changedBlock, CallbackInfo ci) {
        gulliverblocks.seam.SeamRedstone.outputChanged((Level) (Object) this, pos, changedBlock);
    }
}
