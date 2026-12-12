package gulliverblocks.mixin;

import gulliverblocks.lattice.LatticeLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
//#if MC >= 1.21.2
import net.minecraft.world.level.ScheduledTickAccess;
//#else
//$$
//#endif
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
//#if MC >= 1.21.2
import net.minecraft.world.level.redstone.Orientation;
//#else
//$$
//#endif
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Band copies don't react to their neighbours: the tile that owns the cell
 * already reacted, and its result is mirrored here (DESIGN.md 5.3).
 */
@Mixin(BlockBehaviour.BlockStateBase.class)
public abstract class MixinBlockStateBands {
    @Inject(method = "handleNeighborChanged", at = @At("HEAD"), cancellable = true)
    //#if MC >= 1.21.2
    private void gb$inertNeighbour(Level level, BlockPos pos, Block block, @Nullable Orientation orientation, boolean movedByPiston,
                                   CallbackInfo ci) {
    //#else
    //$$ private void gb$inertNeighbour(Level level, BlockPos pos, Block block, BlockPos from, boolean movedByPiston, CallbackInfo ci) {
    //#endif
        if (level instanceof LatticeLevel l && l.isBand(pos.getX(), pos.getY(), pos.getZ())) ci.cancel();
    }

    @Inject(method = "updateShape", at = @At("HEAD"), cancellable = true)
    //#if MC >= 1.21.2
    private void gb$inertShape(LevelReader level, ScheduledTickAccess ticks, BlockPos pos, Direction direction, BlockPos neighbourPos,
                               BlockState neighbourState, RandomSource random, CallbackInfoReturnable<BlockState> cir) {
    //#else
    //$$ private void gb$inertShape(Direction direction, BlockState neighbourState, net.minecraft.world.level.LevelAccessor level, BlockPos pos,
    //$$                            BlockPos neighbourPos, CallbackInfoReturnable<BlockState> cir) {
    //#endif
        if (level instanceof LatticeLevel l && l.isBand(pos.getX(), pos.getY(), pos.getZ())) cir.setReturnValue((BlockState) (Object) this);
    }
}
