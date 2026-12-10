package gulliverblocks.mixin;

import net.minecraft.world.entity.EntityFluidInteraction;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.List;

/** The fluids a body was found in by its last fluid update (each a {@link FluidTrackerFrameAccessor}). */
@Mixin(EntityFluidInteraction.class)
public interface FluidInteractionFrameAccessor {
    @Accessor("fluidTrackers")
    List<?> gb$r5wTrackers();
}
