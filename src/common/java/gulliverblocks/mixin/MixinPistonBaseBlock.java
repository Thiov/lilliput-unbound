package gulliverblocks.mixin;

import gulliverblocks.matter.PistonMatter;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.piston.PistonBaseBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Pistons push split cells as rigid groups (DESIGN.md 12.5, PistonMatter). */
@Mixin(PistonBaseBlock.class)
public abstract class MixinPistonBaseBlock {
    @Inject(method = "isPushable", at = @At("HEAD"), cancellable = true)
    private static void gb$splitPushable(BlockState state, Level level, BlockPos pos, Direction direction, boolean allowDestroyable,
                                         Direction connectionDirection, CallbackInfoReturnable<Boolean> cir) {
        Boolean pushable = PistonMatter.pushable(state, level, pos, direction, connectionDirection);
        if (pushable != null) cir.setReturnValue(pushable);
    }

    @Inject(method = "moveBlocks", at = @At("HEAD"))
    private void gb$beginMove(Level level, BlockPos pistonPos, Direction direction, boolean extending, CallbackInfoReturnable<Boolean> cir) {
        PistonMatter.beginMove(level, pistonPos);
    }

    @Inject(method = "moveBlocks", at = @At("RETURN"))
    private void gb$endMove(Level level, BlockPos pistonPos, Direction direction, boolean extending, CallbackInfoReturnable<Boolean> cir) {
        PistonMatter.endMove(level);
    }
}
