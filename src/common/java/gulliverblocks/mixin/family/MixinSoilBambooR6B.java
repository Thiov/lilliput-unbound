package gulliverblocks.mixin.family;

import gulliverblocks.family.Soil;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BambooStalkBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Bamboo planted on soil of another scale (D350). */
@Mixin(BambooStalkBlock.class)
public abstract class MixinSoilBambooR6B {
    @Redirect(method = "getStateForPlacement", at = @At(value = "INVOKE", 
            target = "Lnet/minecraft/world/level/Level;getBlockState(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/block/state/BlockState;"))
    private BlockState gb$r6bSoil(Level level, BlockPos pos) {
        return Soil.read(level, pos);
    }
}
