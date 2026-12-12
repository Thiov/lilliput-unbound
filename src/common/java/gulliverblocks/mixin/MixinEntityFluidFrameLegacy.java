//#if MC < 26.1
package gulliverblocks.mixin;

import gulliverblocks.frame.FluidFrameLegacy;
import gulliverblocks.frame.FrameSpace;
import gulliverblocks.frame.ScaleFrame;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * The fluid frame before 26.1 (R5 fluid frames D274/D276, the port D416).
 * 26.1 gathers a body's fluid update in {@code Entity.updateFluidInteraction}
 * (MixinEntityFluidFrame); before, {@code baseTick} calls
 * {@code updateInWaterStateAndDoFluidPushing} (heights, the current's push,
 * the in-water flag, splash and fall reset) and then {@code updateFluidOnEyes}:
 * each runs in the frame of the body's size. The heights the scan measured
 * ({@code fluidHeight}; NeoForge also {@code forgeFluidTypeHeight}) leave the
 * frame in world units. The scan's loaded check stands in for 26.1's
 * {@code hasFluidAndLoaded} (MixinEntityFluidInteractionFrame): a lattice
 * level holds no chunk where no lattice content is stored, but the view
 * answers its fluids there, so in the fluid frame the body counts as loaded.
 * The fall-damage path's own call is framed in MixinLivingEntityFluidFrameLegacy;
 * the heights leave through {@link FluidFrameLegacy#exit}.
 */
@Mixin(Entity.class)
public abstract class MixinEntityFluidFrameLegacy {
    @Inject(method = "updateInWaterStateAndDoFluidPushing", at = @At("HEAD"))
    private void gb$r5wFluidEnterLegacy(CallbackInfoReturnable<Boolean> cir) {
        ScaleFrame.enterFluid((Entity) (Object) this);
    }

    @Inject(method = "updateInWaterStateAndDoFluidPushing", at = @At("RETURN"))
    private void gb$r5wFluidExitLegacy(CallbackInfoReturnable<Boolean> cir) {
        FluidFrameLegacy.exit((Entity) (Object) this);
    }

    @Inject(method = "updateFluidOnEyes", at = @At("HEAD"))
    private void gb$r5wEyesEnterLegacy(CallbackInfo ci) {
        ScaleFrame.enterFluid((Entity) (Object) this);
    }

    @Inject(method = "updateFluidOnEyes", at = @At("RETURN"))
    private void gb$r5wEyesExitLegacy(CallbackInfo ci) {
        ScaleFrame.exitFluid((Entity) (Object) this);
    }

    @Inject(method = "touchingUnloadedChunk", at = @At("HEAD"), cancellable = true)
    private void gb$r5wLoadedInViewLegacy(CallbackInfoReturnable<Boolean> cir) {
        Entity self = (Entity) (Object) this;
        if (self.level() instanceof FrameSpace && ScaleFrame.framedBody() == self && ScaleFrame.inFluidFrame(self)) cir.setReturnValue(false);
    }
}
//#endif
