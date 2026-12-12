//#if MC >= 26.1
package gulliverblocks.mixin;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityFluidInteraction;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** A body's fluid state, for the fluid frame's conversion of the measured heights (R5 fluid frames, D276). */
@Mixin(Entity.class)
public interface EntityFluidFrameAccessor {
    @Accessor("fluidInteraction")
    EntityFluidInteraction gb$r5wFluidInteraction();
}
//#endif
