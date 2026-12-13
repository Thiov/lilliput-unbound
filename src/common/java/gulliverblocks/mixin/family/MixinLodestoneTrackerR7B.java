//#if MC >= 1.20.5
package gulliverblocks.mixin.family;

import gulliverblocks.family.Targets;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ai.village.poi.PoiManager;
import net.minecraft.world.entity.ai.village.poi.PoiType;
import net.minecraft.world.item.component.LodestoneTracker;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** A lodestone compass keeps its target while the world cell there holds a lodestone of some lattice (D369). */
@Mixin(LodestoneTracker.class)
public abstract class MixinLodestoneTrackerR7B {
    @Redirect(method = "tick", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/ai/village/poi/PoiManager;existsAtPosition(Lnet/minecraft/resources/ResourceKey;Lnet/minecraft/core/BlockPos;)Z"))
    private boolean gb$r7bLodestoneThere(PoiManager poi, ResourceKey<PoiType> type, BlockPos pos, ServerLevel level) {
        return poi.existsAtPosition(type, pos) || Targets.scaledLodestone(level, pos);
    }
}
//#endif
