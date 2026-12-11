package gulliverblocks.mixin;

import gulliverblocks.frame.ScaleFrame;
import gulliverblocks.lattice.LatticeLevel;
import gulliverblocks.life.FrameBehaviors;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * A framed mob sleeps in a bed of its lattice (P7, D137): its sleeping
 * position is a frame position, so lying down, the "is my bed still there"
 * check of every tick and getting up run in the mob's frame, where the bed
 * is a block of the level. Mobs only: players' beds are P4's.
 */
@Mixin(LivingEntity.class)
public abstract class MixinLivingEntityP7 {
    //#if MC >= 26.3
    @Shadow
    public abstract boolean startSleeping(BlockPos bedPosition);
    //#else
    //$$ @Shadow
    //$$ public abstract void startSleeping(BlockPos bedPosition);
    //#endif

    @Shadow
    public abstract void stopSleeping();

    @Shadow
    private boolean checkBedExists() {
        throw new AssertionError();
    }

    @Inject(method = "startSleeping", at = @At("HEAD"), cancellable = true)
    //#if MC >= 26.3
    private void gb$p7bLieDownInFrame(BlockPos bedPosition, CallbackInfoReturnable<Boolean> cir) {
    //#else
    //$$ private void gb$p7bLieDownInFrame(BlockPos bedPosition, CallbackInfo cir) {
    //#endif
        LivingEntity self = (LivingEntity) (Object) this;
        if (!(self instanceof Mob) || self.level() instanceof LatticeLevel) return;
        LatticeLevel l = FrameBehaviors.enter(self);
        if (l == null) return;
        try {
            //#if MC >= 26.3
            cir.setReturnValue(startSleeping(FrameBehaviors.frameBlock(l, bedPosition)));
            //#else
            //$$ startSleeping(FrameBehaviors.frameBlock(l, bedPosition));
            //$$ cir.cancel();
            //#endif
        } finally {
            ScaleFrame.exit(self);
        }
    }

    @Inject(method = "stopSleeping", at = @At("HEAD"), cancellable = true)
    private void gb$p7bGetUpInFrame(CallbackInfo ci) {
        LivingEntity self = (LivingEntity) (Object) this;
        if (!(self instanceof Mob) || self.level() instanceof LatticeLevel) return;
        LatticeLevel l = FrameBehaviors.enter(self);
        if (l == null) return;
        try {
            stopSleeping();
            ci.cancel();
        } finally {
            ScaleFrame.exit(self);
        }
    }

    @Inject(method = "checkBedExists", at = @At("HEAD"), cancellable = true)
    private void gb$p7bBedInFrame(CallbackInfoReturnable<Boolean> cir) {
        LivingEntity self = (LivingEntity) (Object) this;
        if (!(self instanceof Mob) || self.level() instanceof LatticeLevel) return;
        LatticeLevel l = FrameBehaviors.enter(self);
        if (l == null) return;
        try {
            cir.setReturnValue(checkBedExists());
        } finally {
            ScaleFrame.exit(self);
        }
    }
}
