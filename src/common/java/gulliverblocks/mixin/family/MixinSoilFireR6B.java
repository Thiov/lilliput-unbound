package gulliverblocks.mixin.family;

import gulliverblocks.family.Soil;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.BaseFireBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Fire lit on soul sand or soul soil of another scale is soul fire (D350). */
@Mixin(BaseFireBlock.class)
public abstract class MixinSoilFireR6B {
    @Redirect(method = "getState", at = @At(value = "INVOKE", 
            target = "Lnet/minecraft/world/level/BlockGetter;getBlockState(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/block/state/BlockState;"))
    private static BlockState gb$r6bSoil(BlockGetter level, BlockPos pos) {
        return Soil.read(level, pos);
    }
}
