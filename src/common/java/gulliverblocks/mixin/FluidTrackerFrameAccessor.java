//#if MC >= 26.1
package gulliverblocks.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** How high one fluid stands above a body's feet, as its last fluid update measured it. */
@Mixin(targets = "net.minecraft.world.entity.EntityFluidInteraction$Tracker")
public interface FluidTrackerFrameAccessor {
    @Accessor("height")
    double gb$r5wHeight();

    @Accessor("height")
    void gb$r5wSetHeight(double height);
}
//#endif
