package gulliverblocks.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.redstone.CollectingNeighborUpdater;
import net.minecraft.world.level.redstone.Orientation;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Power through a block of another scale (D330): when the block whose neighbours are told is a marker,
 * the neighbours of the real block it stands for are told too (seam/SeamRedstone.centerUpdated). Every
 * updateNeighborsAt and updateNeighborsAtExceptFromFacing of a level passes here.
 */
@Mixin(CollectingNeighborUpdater.class)
public abstract class MixinNeighborUpdaterR6R {
    @Shadow
    @Final
    private Level level;

    @Inject(method = "updateNeighborsAtExceptFromFacing", at = @At("HEAD"))
    private void gb$r6rCenter(BlockPos pos, Block block, @Nullable Direction skipDirection, @Nullable Orientation orientation, CallbackInfo ci) {
        gulliverblocks.seam.SeamRedstone.centerUpdated(this.level, pos, block, skipDirection);
    }
}
