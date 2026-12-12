//#if MC >= 1.21.2
package gulliverblocks.mixin;

import it.unimi.dsi.fastutil.objects.Object2IntMap;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.redstone.ExperimentalRedstoneWireEvaluator;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Power through a block of another scale with the redstone experiments flag (D374): the experimental wire
 * evaluator tells neighbours with direct neighborChanged calls, which skip the D330 hook; after it, every
 * wire it changed passes power through the markers it touches (seam/SeamRedstone.wireUpdated).
 */
@Mixin(ExperimentalRedstoneWireEvaluator.class)
public abstract class MixinExperimentalWireR7R {
    @Shadow
    @Final
    private Object2IntMap<BlockPos> updatedWires;

    @Inject(method = "causeNeighborUpdates", at = @At("TAIL"))
    private void gb$r7rCenter(Level level, CallbackInfo ci) {
        if (level.isClientSide() || this.updatedWires.isEmpty()) return;
        for (BlockPos wire : new java.util.ArrayList<>(this.updatedWires.keySet())) gulliverblocks.seam.SeamRedstone.wireUpdated(level, wire);
    }
}
//#endif
