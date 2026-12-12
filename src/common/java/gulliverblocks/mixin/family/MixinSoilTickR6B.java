package gulliverblocks.mixin.family;

import gulliverblocks.family.Soil;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.BubbleColumnBlock;
//#if MC >= 26.1
import net.minecraft.world.level.block.LiquidBlock;
//#endif
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Water over soul sand or magma of another scale makes a bubble column (D350): the water's and the column's tick read
 * below. Before 26.1 water has no tick of its own (soul sand and magma start the column from theirs): the column's.
 */
//#if MC >= 26.1
@Mixin({LiquidBlock.class, BubbleColumnBlock.class})
//#else
//$$ @Mixin(BubbleColumnBlock.class)
//#endif
public abstract class MixinSoilTickR6B {
    @Redirect(method = "tick", at = @At(value = "INVOKE", 
            target = "Lnet/minecraft/server/level/ServerLevel;getBlockState(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/block/state/BlockState;"))
    private BlockState gb$r6bBelow(ServerLevel level, BlockPos pos) {
        return Soil.read(level, pos);
    }
}
