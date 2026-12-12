//#if MC >= 26.1
package gulliverblocks.mixin.family;

import gulliverblocks.family.Soil;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Water placed over soul sand or magma of another scale schedules its bubble column (D350). Before 26.1 water
 * schedules no bubble column when placed (soul sand and magma do it on their own tick): no such call to redirect.
 */
@Mixin(LiquidBlock.class)
public abstract class MixinSoilLiquidR6B {
    @Redirect(method = "onPlace", at = @At(value = "INVOKE", 
            target = "Lnet/minecraft/world/level/Level;getBlockState(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/block/state/BlockState;"))
    private BlockState gb$r6bBelow(Level level, BlockPos pos) {
        return Soil.read(level, pos);
    }
}
//#endif
