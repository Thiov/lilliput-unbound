package gulliverblocks.mixin;

import gulliverblocks.lattice.LatticeTicks;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockBehaviour;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Copies in the band rows of a page get no random ticks: the page that owns the cell ticks it (DESIGN.md 5.3, D176). */
@Mixin(BlockBehaviour.BlockStateBase.class)
public abstract class MixinBlockStateP8Bands {
    @Inject(method = "randomTick", at = @At("HEAD"), cancellable = true)
    private void gb$p8sBandRandomTick(ServerLevel level, BlockPos pos, RandomSource random, CallbackInfo ci) {
        if (LatticeTicks.pageBand(level, pos.getY())) {
            LatticeTicks.bandRandomTicks++;
            ci.cancel();
        }
    }
}
