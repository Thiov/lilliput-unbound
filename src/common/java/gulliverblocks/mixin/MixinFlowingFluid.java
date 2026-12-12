package gulliverblocks.mixin;

import gulliverblocks.block.LatticeMarkerBlock;
import gulliverblocks.init.GBBlocks;
import gulliverblocks.lattice.LatticeLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FlowingFluid;
import net.minecraft.world.level.material.FluidState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * A fluid tick at a marker (DESIGN.md 6.5): a cover in a fine lattice is a
 * slice of coarse fluid, which spreads into the fine cells around it but is
 * never rewritten by fine fluid logic (the coarse cell owns it); anywhere
 * else a marker's fluid doesn't flow (fine fluid claims coarse space only by
 * splitting air).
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
}
