package gulliverblocks.mixin;

import gulliverblocks.seam.Seams;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.redstone.NeighborUpdater;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Which side a neighbour update comes from (D372): vanilla's neighborChanged no longer carries the source,
 * but updateNeighborsAt's queued update knows it. While it tells one neighbour, Seams knows the source, so a
 * split cell tells only the finer blocks on the face toward it (a quasi-connected 1/8 piston on another face
 * stays put). Not covered by the static mixin checker (inner class): self-test part 26 proves it.
 */
@Mixin(targets = "net.minecraft.world.level.redstone.CollectingNeighborUpdater$MultiNeighborUpdate")
public abstract class MixinMultiNeighborR7R {
    @Shadow
    @Final
    private BlockPos sourcePos;

    @Shadow
    private int idx;

    @Inject(method = "runNext", at = @At("HEAD"))
    private void gb$r7rFrom(Level level, CallbackInfoReturnable<Boolean> cir) {
        if (!level.isClientSide()) Seams.updating(level, this.sourcePos, NeighborUpdater.UPDATE_ORDER[this.idx]);
    }

    @Inject(method = "runNext", at = @At("RETURN"))
    private void gb$r7rDone(Level level, CallbackInfoReturnable<Boolean> cir) {
        if (!level.isClientSide()) Seams.updating(null, null, null);
    }
}
