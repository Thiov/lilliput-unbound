package gulliverblocks.mixin;

import gulliverblocks.seam.SeamRedstone;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.RedstoneWireBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.RedstoneSide;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Step-up/step-down dust connections across scales (D381): vanilla asks the diagonal block without a direction,
 * which a marker can't answer; the seam finds the dust of another scale there by the face it touches
 * (seam/SeamRedstone.stepSide), and dust placed, changed or removed reshapes the dust of another scale it steps to
 * (seam/SeamRedstone.wireStepNeighbours), as vanilla's updateIndirectNeighbourShapes does at one scale.
 */
@Mixin(RedstoneWireBlock.class)
public abstract class MixinWireStepR8R {
    @Inject(method = "getConnectingSide(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;Lnet/minecraft/core/Direction;Z)Lnet/minecraft/world/level/block/state/properties/RedstoneSide;",
            at = @At("RETURN"), cancellable = true)
    private void gb$r8rStep(BlockGetter level, BlockPos pos, Direction direction, boolean canConnectUp, CallbackInfoReturnable<RedstoneSide> cir) {
        RedstoneSide vanilla = cir.getReturnValue();
        RedstoneSide side = SeamRedstone.stepSide(level, pos, direction, vanilla);
        if (side != vanilla) cir.setReturnValue(side);
    }

    @Inject(method = "updateIndirectNeighbourShapes", at = @At("TAIL"))
    private void gb$r8rIndirect(BlockState state, LevelAccessor level, BlockPos pos, int updateFlags, int updateLimit, CallbackInfo ci) {
        SeamRedstone.wireStepNeighbours(level, pos, state);
    }
}
