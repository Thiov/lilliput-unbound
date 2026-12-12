package gulliverblocks.mixin;

import gulliverblocks.lattice.LatticeTicks;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.material.FluidState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Fluid copies in the band rows of a page get no random ticks either (DESIGN.md 5.3, D176). */
@Mixin(FluidState.class)
public abstract class MixinFluidStateP8Bands {
    @Inject(method = "randomTick", at = @At("HEAD"), cancellable = true)
    //#if MC >= 1.21.2
    private void gb$p8sBandRandomTick(ServerLevel level, BlockPos pos, RandomSource random, CallbackInfo ci) {
    //#else
    //$$ private void gb$p8sBandRandomTick(net.minecraft.world.level.Level lvl, BlockPos pos, RandomSource random, CallbackInfo ci) {
    //$$     if (!(lvl instanceof ServerLevel level)) return;
    //#endif
        if (LatticeTicks.pageBand(level, pos.getY())) {
            LatticeTicks.bandRandomTicks++;
            ci.cancel();
        }
    }
}
