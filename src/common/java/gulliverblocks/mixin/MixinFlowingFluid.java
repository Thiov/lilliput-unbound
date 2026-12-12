package gulliverblocks.mixin;

import gulliverblocks.block.LatticeMarkerBlock;
import gulliverblocks.init.GBBlocks;
import gulliverblocks.lattice.LatticeLevel;
import gulliverblocks.lattice.LatticeWorld;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FlowingFluid;
import net.minecraft.world.level.material.FluidState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * A fluid tick at a marker (DESIGN.md 6.5): a cover in a fine lattice is a
 * slice of coarse fluid, which spreads into the fine cells around it but is
 * never rewritten by fine fluid logic (the coarse cell owns it); anywhere
 * else a marker's fluid doesn't flow (fine fluid claims coarse space only by
 * splitting air).
 *
 * A slice spreads only into cells its lattice owns (D423): the space beside it that the coarse fluid can't enter
 * (a split cell's inside). A cell covered by coarse content, air included, is the coarse lattice's, where the coarse
 * fluid flows by itself at its own scale; a slice splitting that air would let the same water flow twice.
 */
@Mixin(FlowingFluid.class)
public abstract class MixinFlowingFluid {
    //#if MC >= 1.21.2
    @Shadow
    protected abstract void spread(ServerLevel level, BlockPos pos, BlockState state, FluidState fluidState);

    @Inject(method = "tick(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/material/FluidState;)V",
            at = @At("HEAD"), cancellable = true)
    private void gb$markerTick(ServerLevel level, BlockPos pos, BlockState state, FluidState fluid, CallbackInfo ci) {
        if (!LatticeMarkerBlock.is(state)) return;
        ci.cancel();
        if (level instanceof LatticeLevel l && l.lattice() < 0 && state.getBlock() == GBBlocks.COVER) spread(level, pos, state, fluid);
    }
    //#else
    //$$ @Shadow
    //$$ protected abstract void spread(net.minecraft.world.level.Level level, BlockPos pos, FluidState fluidState);
    //$$
    //$$ // before 1.21.2 the tick has no block state: the level's
    //$$ @Inject(method = "tick(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/material/FluidState;)V",
    //$$         at = @At("HEAD"), cancellable = true)
    //$$ private void gb$markerTick(net.minecraft.world.level.Level level, BlockPos pos, FluidState fluid, CallbackInfo ci) {
    //$$     BlockState state = level.getBlockState(pos);
    //$$     if (!LatticeMarkerBlock.is(state)) return;
    //$$     ci.cancel();
    //$$     if (level instanceof LatticeLevel l && l.lattice() < 0 && state.getBlock() == GBBlocks.COVER) spread(level, pos, fluid);
    //$$ }
    //#endif

    //#if MC >= 1.21.2
    @Inject(method = "canMaybePassThrough", at = @At("HEAD"), cancellable = true)
    private void gb$r12wSliceIntoOwned(BlockGetter level, BlockPos sourcePos, BlockState sourceState, Direction direction, BlockPos testPos,
                                       BlockState testState, FluidState testFluidState, CallbackInfoReturnable<Boolean> cir) {
        if (sourceState.getBlock() != GBBlocks.COVER || !(level instanceof LatticeLevel l) || l.lattice() >= 0) return;
        if (!LatticeWorld.of(l.parent()).ownedAt(l, testPos)) cir.setReturnValue(false);
    }
    //#else
    //$$ // before 1.21.2 every spread passes canSpreadTo last and the path search asks canPassThrough (no canMaybePassThrough)
    //$$ @Inject(method = "canSpreadTo", at = @At("HEAD"), cancellable = true)
    //$$ private void gb$r12wSliceIntoOwned(BlockGetter level, BlockPos sourcePos, BlockState sourceState, Direction direction, BlockPos testPos,
    //$$                                    BlockState testState, FluidState testFluidState, net.minecraft.world.level.material.Fluid fluid,
    //$$                                    CallbackInfoReturnable<Boolean> cir) {
    //$$     if (!gb$r12wOwned(level, sourceState, testPos)) cir.setReturnValue(false);
    //$$ }
    //$$
    //$$ @Inject(method = "canPassThrough", at = @At("HEAD"), cancellable = true)
    //$$ private void gb$r12wSlicePathIntoOwned(BlockGetter level, net.minecraft.world.level.material.Fluid fluid, BlockPos sourcePos, BlockState sourceState,
    //$$                                        Direction direction, BlockPos testPos, BlockState testState, FluidState testFluidState,
    //$$                                        CallbackInfoReturnable<Boolean> cir) {
    //$$     if (!gb$r12wOwned(level, sourceState, testPos)) cir.setReturnValue(false);
    //$$ }
    //$$
    //$$ private static boolean gb$r12wOwned(BlockGetter level, BlockState sourceState, BlockPos testPos) {
    //$$     if (sourceState.getBlock() != GBBlocks.COVER || !(level instanceof LatticeLevel l) || l.lattice() >= 0) return true;
    //$$     return LatticeWorld.of(l.parent()).ownedAt(l, testPos);
    //$$ }
    //#endif
}
