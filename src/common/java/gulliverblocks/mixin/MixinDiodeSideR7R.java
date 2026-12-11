package gulliverblocks.mixin;

import gulliverblocks.seam.SeamRedstone;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.SignalGetter;
import net.minecraft.world.level.block.DiodeBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * A diode's side inputs across a seam (D370): vanilla's getControlInputSignal sees a marker as neither a
 * diode nor a redstone block, so a repeater beside a powered repeater of another scale was never locked and
 * a comparator ignored a redstone block or dust of another scale at its side. The real blocks touching the
 * side are read instead (seam/SeamRedstone.sideInput); the stronger answer wins.
 */
@Mixin(DiodeBlock.class)
public abstract class MixinDiodeSideR7R {
    @Shadow
    protected abstract boolean sideInputDiodesOnly();

    @Inject(method = "getAlternateSignal", at = @At("RETURN"), cancellable = true)
    private void gb$r7rSide(SignalGetter level, BlockPos pos, BlockState state, CallbackInfoReturnable<Integer> cir) {
        int across = SeamRedstone.sideInput(level, pos, state.getValue(HorizontalDirectionalBlock.FACING), this.sideInputDiodesOnly());
        if (across > cir.getReturnValueI()) cir.setReturnValue(across);
    }
}
