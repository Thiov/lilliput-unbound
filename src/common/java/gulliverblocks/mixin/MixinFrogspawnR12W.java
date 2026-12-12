package gulliverblocks.mixin;

import gulliverblocks.matter.FluidMatter;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.FrogspawnBlock;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Finer frogspawn lies on a coarser water source's surface film as on its top source (D425, D422). */
@Mixin(FrogspawnBlock.class)
public abstract class MixinFrogspawnR12W {
    @Inject(method = "mayPlaceOn", at = @At("HEAD"), cancellable = true)
    private static void gb$r12wOnTheFilm(BlockGetter level, BlockPos pos, CallbackInfoReturnable<Boolean> cir) {
        if (FluidMatter.sourceFilm(level, pos)) cir.setReturnValue(level.getFluidState(pos.above()).isEmpty());
    }
}
