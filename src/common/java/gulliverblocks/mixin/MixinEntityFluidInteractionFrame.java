//#if MC >= 26.1
package gulliverblocks.mixin;

import gulliverblocks.frame.FrameSpace;
import gulliverblocks.frame.ScaleFrame;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityFluidInteraction;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * A framed body's fluid state reads the view (R5 frames, D257). Vanilla
 * first asks the chunk sections whether there is any fluid around the body
 * and skips the scan when they hold none; the sections of a lattice level
 * hold neither the slices of world water (a pond is an ocean to a 1/8
 * body) nor anything where no lattice chunk is stored, so a framed body
 * stood dry in normal water, on the server and on the client. For the body
 * framed in the level the scan always runs; it reads
 * {@code Level.getFluidState}, which answers through the view.
 */
@Mixin(EntityFluidInteraction.class)
public abstract class MixinEntityFluidInteractionFrame {
    @Inject(method = "hasFluidAndLoaded", at = @At("HEAD"), cancellable = true)
    private static void gb$r5fFluidsInView(Level level, int x0, int y0, int z0, int x1, int y1, int z1, CallbackInfoReturnable<Boolean> cir) {
        if (!(level instanceof FrameSpace)) return;
        Entity framed = ScaleFrame.framedBody();
        if (framed != null && framed.level() == level) cir.setReturnValue(true);
    }
}
//#endif
