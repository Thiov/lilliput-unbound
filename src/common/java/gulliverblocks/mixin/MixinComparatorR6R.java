package gulliverblocks.mixin;

import gulliverblocks.block.LatticeMarkerBlock;
import gulliverblocks.seam.SeamRedstone;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.ComparatorBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.List;

/**
 * A comparator reading across a seam (D334): markers have no analog output of their own, so vanilla
 * keeps the redstone input; where the touching face holds a container, its analog output is read
 * instead, by vanilla's rules, directly or through one conductor.
 */
@Mixin(ComparatorBlock.class)
public abstract class MixinComparatorR6R {
    @Inject(method = "getInputSignal", at = @At("RETURN"), cancellable = true)
    private void gb$r6rAcross(Level level, BlockPos pos, BlockState state, CallbackInfoReturnable<Integer> cir) {
        Direction facing = state.getValue(HorizontalDirectionalBlock.FACING);
        BlockPos target = pos.relative(facing);
        BlockState ts = level.getBlockState(target);
        if (LatticeMarkerBlock.is(ts)) {
            int a = SeamRedstone.comparatorInput(level, target, facing);
            // a container there replaces the redstone input, as vanilla's analog output does
            if (a >= 0) cir.setReturnValue(a);
            return;
        }
        if (!ts.isRedstoneConductor(level, target)) return;
        BlockPos beyond = target.relative(facing);
        if (!LatticeMarkerBlock.is(level.getBlockState(beyond))) return;
        if (level.getSignal(target, facing) >= 15) return; // vanilla reads no further then
        int a = SeamRedstone.comparatorInput(level, beyond, facing);
        if (a < 0) return;
        List<ItemFrame> frames = level.getEntitiesOfClass(ItemFrame.class, new AABB(beyond), f -> f.getDirection() == facing);
        // with one item frame there vanilla already answered the frame's output and the stronger wins; else the container replaces the input
        cir.setReturnValue(frames.size() == 1 ? Math.max(cir.getReturnValueI(), a) : a);
    }
}
