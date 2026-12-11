package gulliverblocks.mixin;

import net.minecraft.world.entity.EntityFluidInteraction;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.List;

/** The fluids a body was found in by its last fluid update (each a {@link FluidTrackerFrameAccessor}). */
@Mixin(EntityFluidInteraction.class)
public interface FluidInteractionFrameAccessor {
    //#if MC >= 26.3
    @Accessor("fluidTrackers")
    List<?> gb$r5wTrackers();
    //#else
    //$$ /** Before 26.3 the trackers are a map by fluid (by fluid tag; NeoForge: by fluid type). */
    //$$ @Accessor("trackerByFluid")
    //$$ java.util.Map<?, ?> gb$r5wTrackerMap();
    //$$
    //$$ default java.util.Collection<?> gb$r5wTrackers() {
    //$$     return gb$r5wTrackerMap().values();
    //$$ }
    //#endif
}
