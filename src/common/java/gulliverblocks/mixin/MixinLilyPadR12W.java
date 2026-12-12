package gulliverblocks.mixin;

import gulliverblocks.matter.FluidMatter;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
//#if MC >= 26.1
import net.minecraft.world.level.block.LilyPadBlock;
//#else
//$$ import net.minecraft.world.level.block.WaterlilyBlock;
//#endif
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** A finer lily pad lies on a coarser water source's surface film (D425): the film is the top of the source body (D422). */
//#if MC >= 26.1
@Mixin(LilyPadBlock.class)
//#else
//$$ @Mixin(WaterlilyBlock.class)
//#endif
public abstract class MixinLilyPadR12W {
    @Inject(method = "mayPlaceOn", at = @At("HEAD"), cancellable = true)
    private void gb$r12wOnTheFilm(BlockState state, BlockGetter level, BlockPos pos, CallbackInfoReturnable<Boolean> cir) {
        if (FluidMatter.sourceFilm(level, pos)) cir.setReturnValue(level.getFluidState(pos.above()).isEmpty());
    }
}
