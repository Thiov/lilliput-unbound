package gulliverblocks.mixin;

import gulliverblocks.hands.Beds;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Sleeping in a bed of a lattice level (DESIGN.md 9.5): the level is noted
 * when a framed body lies down, and vanilla's bed check and getting up run
 * framed in it (the sleeping position is a position of that level).
 */
@Mixin(LivingEntity.class)
public abstract class MixinLivingEntityBeds {
    @Unique
    private boolean gb$p4bBedCheckFramed;
    @Unique
    private boolean gb$p4bBedLeaveFramed;

    @Inject(method = "startSleeping", at = @At("RETURN"))
    //#if MC >= 26.3
    private void gb$p4bStartSleeping(BlockPos bedPosition, CallbackInfoReturnable<Boolean> cir) {
        if (cir.getReturnValueZ()) Beds.onStartSleeping((LivingEntity) (Object) this);
    }
    //#else
    //$$ private void gb$p4bStartSleeping(BlockPos bedPosition, org.spongepowered.asm.mixin.injection.callback.CallbackInfo ci) {
    //$$     Beds.onStartSleeping((LivingEntity) (Object) this); // before 26.3 lying down always succeeds
    //$$ }
    //#endif

    @Inject(method = "checkBedExists", at = @At("HEAD"))
    private void gb$p4bBedCheckEnter(CallbackInfoReturnable<Boolean> cir) {
        gb$p4bBedCheckFramed = Beds.enter((LivingEntity) (Object) this);
    }

    @Inject(method = "checkBedExists", at = @At("RETURN"))
    private void gb$p4bBedCheckLeave(CallbackInfoReturnable<Boolean> cir) {
        if (gb$p4bBedCheckFramed) {
            gb$p4bBedCheckFramed = false;
            Beds.leave((LivingEntity) (Object) this);
        }
    }

    @Inject(method = "stopSleeping", at = @At("HEAD"))
    private void gb$p4bStopSleepingEnter(CallbackInfo ci) {
        gb$p4bBedLeaveFramed = Beds.enter((LivingEntity) (Object) this);
    }

    @Inject(method = "stopSleeping", at = @At("RETURN"))
    private void gb$p4bStopSleepingLeave(CallbackInfo ci) {
        if (gb$p4bBedLeaveFramed) {
            gb$p4bBedLeaveFramed = false;
            Beds.leave((LivingEntity) (Object) this);
        }
        Beds.onStopSleeping((LivingEntity) (Object) this);
    }
}
