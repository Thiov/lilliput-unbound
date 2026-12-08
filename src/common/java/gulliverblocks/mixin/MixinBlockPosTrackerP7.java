package gulliverblocks.mixin;

import gulliverblocks.lattice.LatticeLevel;
import gulliverblocks.life.FrameBehaviors;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.ai.behavior.BlockPosTracker;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Walk and look targets made by a behaviour that runs in a frame (P7, D136)
 * are positions of that lattice level: read in the same frame they are the
 * frame position, read in world units (the look control, a walk that is
 * decided outside) they are its world position.
 */
@Mixin(BlockPosTracker.class)
public abstract class MixinBlockPosTrackerP7 implements FrameBehaviors.Tagged {
    @Shadow @Final private BlockPos blockPos;
    @Shadow @Final private Vec3 centerPosition;

    @Unique
    private @Nullable LatticeLevel gb$p7bLattice;

    @Override
    public @Nullable LatticeLevel gb$p7bLevel() {
        return gb$p7bLattice;
    }

    @Inject(method = "<init>(Lnet/minecraft/core/BlockPos;)V", at = @At("RETURN"))
    private void gb$p7bTagBlock(BlockPos pos, CallbackInfo ci) {
        gb$p7bLattice = FrameBehaviors.current();
    }

    @Inject(method = "<init>(Lnet/minecraft/world/phys/Vec3;)V", at = @At("RETURN"))
    private void gb$p7bTagVec(Vec3 pos, CallbackInfo ci) {
        gb$p7bLattice = FrameBehaviors.current();
    }

    @Inject(method = "currentPosition", at = @At("HEAD"), cancellable = true)
    private void gb$p7bPosition(CallbackInfoReturnable<Vec3> cir) {
        LatticeLevel l = gb$p7bLattice;
        if (l != null && FrameBehaviors.current() != l) cir.setReturnValue(FrameBehaviors.position(l, centerPosition));
    }

    @Inject(method = "currentBlockPosition", at = @At("HEAD"), cancellable = true)
    private void gb$p7bBlockPosition(CallbackInfoReturnable<BlockPos> cir) {
        LatticeLevel l = gb$p7bLattice;
        if (l != null && FrameBehaviors.current() != l) cir.setReturnValue(BlockPos.containing(FrameBehaviors.position(l, centerPosition)));
    }
}
