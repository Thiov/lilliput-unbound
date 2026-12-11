package gulliverblocks.mixin.family;

import gulliverblocks.family.Soil;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.FarmlandBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Dry farmland stays farmland while crops of another scale stand on it (D350, the reverse direction). */
@Mixin(FarmlandBlock.class)
public abstract class MixinSoilFarmlandR6B {
    @Redirect(method = "shouldMaintainFarmland", at = @At(value = "INVOKE", 
            target = "Lnet/minecraft/world/level/BlockGetter;getBlockState(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/block/state/BlockState;"))
    private static BlockState gb$r6bAbove(BlockGetter level, BlockPos pos) {
        return Soil.readAbove(level, pos, s -> s.is(BlockTags.MAINTAINS_FARMLAND));
    }
}
