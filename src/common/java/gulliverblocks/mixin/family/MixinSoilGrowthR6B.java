package gulliverblocks.mixin.family;

import gulliverblocks.family.Soil;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Crop growth speed reads the farmland (and its moisture) under a crop through the marker (D350). */
@Mixin(CropBlock.class)
public abstract class MixinSoilGrowthR6B {
    @Redirect(method = "getGrowthSpeed", at = @At(value = "INVOKE", 
            target = "Lnet/minecraft/world/level/BlockGetter;getBlockState(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/block/state/BlockState;"))
    private static BlockState gb$r6bSoil(BlockGetter level, BlockPos pos) {
        return Soil.read(level, pos);
    }
}
