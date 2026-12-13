//#if MC < 26.1
package gulliverblocks.mixin;

import it.unimi.dsi.fastutil.objects.Object2DoubleMap;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Before 26.1: the fluid heights a body's last fluid update measured (D416; 26.1+: EntityFluidFrameAccessor). */
@Mixin(Entity.class)
public interface EntityFluidHeightsAccessorLegacy {
    @Accessor("fluidHeight")
    Object2DoubleMap<?> gb$r5wFluidHeights();

    //#if NEOFORGE || FORGE
    //$$ /** NeoForge measures by fluid type. */
    //#if NEOFORGE
    //$$ @Accessor("forgeFluidTypeHeight")
    //#else
    //$$ @Accessor(value = "forgeFluidTypeHeight", remap = false)
    //#endif
    //$$ Object2DoubleMap<?> gb$r5wFluidTypeHeights();
    //#endif
}
//#endif
