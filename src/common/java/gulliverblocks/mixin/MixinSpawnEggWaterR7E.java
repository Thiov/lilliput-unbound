package gulliverblocks.mixin;

import gulliverblocks.lattice.LatticeLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * A scaled spawn egg on coarser water (round 7, D378): its use runs framed in the egg's lattice (D340), where a world
 * water block is a cover that holds water, not a {@code LiquidBlock}; the egg sees the source block its fluid is.
 */
@Mixin(SpawnEggItem.class)
public abstract class MixinSpawnEggWaterR7E {
    @Redirect(method = "use", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/Level;getBlockState(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/block/state/BlockState;"))
    private BlockState gb$r7eWaterSeenFromFrame(Level level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        if (!(level instanceof LatticeLevel) || state.getBlock() instanceof LiquidBlock) return state;
        FluidState fluid = level.getFluidState(pos);
        return fluid.isSource() ? fluid.createLegacyBlock() : state;
    }
}
