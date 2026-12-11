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
//#if MC < 26.3 && FABRIC
//$$ import org.spongepowered.asm.mixin.injection.Redirect;
//#endif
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

    //#if MC < 26.3 && FABRIC
    //$$ /**
    //$$  * Before 26.3 vanilla asks a static {@code shouldConnectTo(state, direction)} whether dust connects to a side,
    //$$  * without the level: a marker answers by the face it touches (D332) through LatticeMarkerBlock.wireConnects
    //$$  * (D409). NeoForge asks the block itself (canRedstoneConnectTo), which the marker overrides.
    //$$  */
    //$$ @Redirect(method = "getConnectingSide(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;Lnet/minecraft/core/Direction;Z)Lnet/minecraft/world/level/block/state/properties/RedstoneSide;",
    //$$         at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/block/RedstoneWireBlock;shouldConnectTo(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/core/Direction;)Z"))
    //$$ private boolean gb$r8rMarkerFace(BlockState state, Direction direction, BlockGetter level, BlockPos pos, Direction side, boolean canConnectUp) {
    //$$     if (state.getBlock() instanceof gulliverblocks.block.LatticeMarkerBlock m) return m.wireConnects(level, pos.relative(side), direction);
    //$$     return SeamRedstone.wireConnectsVanilla(state, direction);
    //$$ }
    //$$
    //#endif
    @Inject(method = "updateIndirectNeighbourShapes", at = @At("TAIL"))
    private void gb$r8rIndirect(BlockState state, LevelAccessor level, BlockPos pos, int updateFlags, int updateLimit, CallbackInfo ci) {
        SeamRedstone.wireStepNeighbours(level, pos, state);
    }
}
