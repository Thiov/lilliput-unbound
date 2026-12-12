//#if MC >= 1.21.2
package gulliverblocks.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.redstone.RedstoneWireEvaluator;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Dust feeds dust across a seam, one step of decay charged by the receiving dust (D333). */
@Mixin(RedstoneWireEvaluator.class)
public abstract class MixinWireEvaluatorR6R {
    @Inject(method = "getIncomingWireSignal", at = @At("RETURN"), cancellable = true)
    private void gb$r6rAcross(Level level, BlockPos pos, CallbackInfoReturnable<Integer> cir) {
        int across = gulliverblocks.seam.SeamRedstone.wireAcross(level, pos) - 1;
        if (across > cir.getReturnValueI()) cir.setReturnValue(across);
    }
}
//#endif
