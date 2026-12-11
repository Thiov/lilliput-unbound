package gulliverblocks.mixin;

import gulliverblocks.block.LatticeMarkerBlock;
import gulliverblocks.frame.Surfaces;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * A body walking on scaled content (a cover or a split cell in the world) hears and kicks up the block it walks
 * on, not the marker standing for it (D329): steps sounded like stone, and sprinting made no particles.
 */
@Mixin(Entity.class)
public abstract class MixinEntityStepSurfaceR6 {
    @Shadow
    public abstract Level level();

    @Shadow
    private void walkingStepSound(BlockPos onPos, BlockState onState) {
        throw new AssertionError();
    }

    @Inject(method = "walkingStepSound", at = @At("HEAD"), cancellable = true)
    private void gb$r6StepSurface(BlockPos pos, BlockState state, CallbackInfo ci) {
        if (!LatticeMarkerBlock.is(state)) return;
        BlockState real = Surfaces.surface(level(), pos, state);
        if (real == state || LatticeMarkerBlock.is(real) || real.isAir()) return;
        ci.cancel();
        walkingStepSound(pos, real);
    }

    @Redirect(method = "spawnSprintParticle", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/Level;getBlockState(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/block/state/BlockState;"))
    private BlockState gb$r6SprintSurface(Level level, BlockPos pos) {
        return Surfaces.surface(level, pos, level.getBlockState(pos));
    }
}
