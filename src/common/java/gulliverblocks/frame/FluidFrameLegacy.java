//#if MC < 26.1
package gulliverblocks.frame;

import gulliverblocks.mixin.EntityFluidHeightsAccessorLegacy;
import it.unimi.dsi.fastutil.objects.Object2DoubleMap;
import net.minecraft.world.entity.Entity;

import java.util.ArrayList;

/** The fluid frame's exit before 26.1 (D416): leaves the frame and brings the measured heights to world units. */
public final class FluidFrameLegacy {
    private FluidFrameLegacy() {}

    public static void exit(Entity e) {
        int k = ScaleFrame.exitFluid(e);
        if (k == 0) return;
        double f = Math.scalb(1.0D, k);
        EntityFluidHeightsAccessorLegacy a = (EntityFluidHeightsAccessorLegacy) e;
        scale(a.gb$r5wFluidHeights(), f);
        //#if NEOFORGE || FORGE
        //$$ scale(a.gb$r5wFluidTypeHeights(), f);
        //#endif
    }

    @SuppressWarnings("unchecked")
    private static void scale(Object2DoubleMap<?> heights, double f) {
        Object2DoubleMap<Object> m = (Object2DoubleMap<Object>) heights;
        for (Object key : new ArrayList<>(m.keySet())) m.put(key, m.getDouble(key) * f);
    }
}
//#endif
