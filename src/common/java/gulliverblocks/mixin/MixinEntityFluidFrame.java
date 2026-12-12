//#if MC >= 26.1
package gulliverblocks.mixin;

import gulliverblocks.frame.ScaleFrame;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * The fluid frame (R5 fluid frames, D274): a small Gulliver player keeps
 * Gulliver's own movement in the world (D270), but its fluid update runs in
 * the Scale Frame of its size. {@code Entity.updateFluidInteraction} is all
 * of it in 26.3: the scan that measures fluid heights and whether the eyes
 * are in fluid ({@code EntityFluidInteraction.update}), the in-water flag
 * with the fall reset and the splash, and the current's push. It is called
 * from {@code Entity.baseTick} and again from
 * {@code LivingEntity.checkFallDamage} (a body that just moved into water).
 * Everything that asks later (swimming, the pose, air, the overlay, jumping
 * in liquid, travel in water) reads those results.
 *
 * Leaving the frame, the measured heights become world units (D276): they
 * are compared with world lengths by the movement code, which runs in the
 * world.
 */
@Mixin(Entity.class)
public abstract class MixinEntityFluidFrame {
    @Inject(method = "updateFluidInteraction", at = @At("HEAD"))
    private void gb$r5wFluidEnter(CallbackInfoReturnable<Boolean> cir) {
        ScaleFrame.enterFluid((Entity) (Object) this);
    }

    @Inject(method = "updateFluidInteraction", at = @At("RETURN"))
    private void gb$r5wFluidExit(CallbackInfoReturnable<Boolean> cir) {
        int k = ScaleFrame.exitFluid((Entity) (Object) this);
        if (k == 0) return;
        double f = Math.scalb(1.0D, k);
        //#if MC >= 26.3
        for (Object t : ((FluidInteractionFrameAccessor) ((EntityFluidFrameAccessor) this).gb$r5wFluidInteraction()).gb$r5wTrackers()) {
        //#else
        //$$ for (Object t : ((FluidInteractionFrameAccessor) ((EntityFluidFrameAccessor) this).gb$r5wFluidInteraction()).gb$r5wTrackerMap().values()) {
        //#endif
            FluidTrackerFrameAccessor tracker = (FluidTrackerFrameAccessor) t;
            tracker.gb$r5wSetHeight(tracker.gb$r5wHeight() * f);
        }
    }
}
//#endif
