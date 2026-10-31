package gulliverblocks.mixin;

import gulliverblocks.lattice.LatticeChunkTracker;
import gulliverblocks.lattice.LatticeLevel;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.BlockEventData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Block events in a lattice level (chest lids, note blocks, pistons) go to the players who see it (DESIGN.md 15). */
@Mixin(ServerLevel.class)
public abstract class MixinServerLevelTrack {
    @Inject(method = "doBlockEvent", at = @At("RETURN"))
    private void gb$trackLatticeEvent(BlockEventData event, CallbackInfoReturnable<Boolean> cir) {
        if (cir.getReturnValueZ() && (Object) this instanceof LatticeLevel l)
            LatticeChunkTracker.onBlockEvent(l, event.pos(), event.block(), event.paramA(), event.paramB());
    }
}
