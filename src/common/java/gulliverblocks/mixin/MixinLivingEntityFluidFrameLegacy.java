//#if MC < 26.1
package gulliverblocks.mixin;

import gulliverblocks.frame.FluidFrameLegacy;
import gulliverblocks.frame.ScaleFrame;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Before 26.1 a body that just moved into fluid has its water state updated
 * again from {@code LivingEntity.checkFallDamage} (26.1: a second
 * {@code updateFluidInteraction}, which MixinEntityFluidFrame frames); that
 * call runs in the fluid frame too (D416).
 */
@Mixin(LivingEntity.class)
public abstract class MixinLivingEntityFluidFrameLegacy {
    //#if NEOFORGE && MC >= 1.21.2
    //$$ private static final String GB_WATER_STATE = "Lnet/minecraft/world/entity/LivingEntity;updateInWaterStateAndDoWaterCurrentPushing(Z)V";
    //#else
    private static final String GB_WATER_STATE = "Lnet/minecraft/world/entity/LivingEntity;updateInWaterStateAndDoWaterCurrentPushing()V";
    //#endif

    @Inject(method = "checkFallDamage", at = @At(value = "INVOKE", target = GB_WATER_STATE))
    private void gb$r5wFallFluidEnterLegacy(double dy, boolean onGround, BlockState state, BlockPos pos, CallbackInfo ci) {
        ScaleFrame.enterFluid((Entity) (Object) this);
    }

    @Inject(method = "checkFallDamage", at = @At(value = "INVOKE", target = GB_WATER_STATE, shift = At.Shift.AFTER))
    private void gb$r5wFallFluidExitLegacy(double dy, boolean onGround, BlockState state, BlockPos pos, CallbackInfo ci) {
        FluidFrameLegacy.exit((Entity) (Object) this);
    }
}
//#endif
