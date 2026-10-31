package gulliverblocks.mixin;

import gulliverblocks.block.LatticeMarkerBlock;
import gulliverblocks.matter.Explosions;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.ExplosionDamageCalculator;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Optional;

/**
 * Markers in an explosion's way (DESIGN.md 8.5, D74): they never explode
 * (the lattice that owns the content runs its own pass), and a ray through
 * one loses what the content it stands for would take.
 */
@Mixin(ExplosionDamageCalculator.class)
public abstract class MixinExplosionDamageCalculator {
    @Inject(method = "getBlockExplosionResistance", at = @At("HEAD"), cancellable = true)
    private void gb$markerResistance(Explosion explosion, BlockGetter level, BlockPos pos, BlockState block, FluidState fluid,
                                     CallbackInfoReturnable<Optional<Float>> cir) {
        if (LatticeMarkerBlock.is(block)) cir.setReturnValue(Optional.of(Explosions.markerResistance(level, pos, block)));
    }

    @Inject(method = "shouldBlockExplode", at = @At("HEAD"), cancellable = true)
    private void gb$markersStay(Explosion explosion, BlockGetter level, BlockPos pos, BlockState state, float power,
                                CallbackInfoReturnable<Boolean> cir) {
        if (LatticeMarkerBlock.is(state)) cir.setReturnValue(false);
    }
}
