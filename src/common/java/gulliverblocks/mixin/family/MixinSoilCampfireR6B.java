package gulliverblocks.mixin.family;

import gulliverblocks.family.Soil;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** A campfire placed on a hay bale of another scale is a signal fire (D350). */
@Mixin(CampfireBlock.class)
public abstract class MixinSoilCampfireR6B {
    @Redirect(method = "getStateForPlacement", at = @At(value = "INVOKE", 
            target = "Lnet/minecraft/world/level/LevelAccessor;getBlockState(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/block/state/BlockState;"))
    private BlockState gb$r6bHay(LevelAccessor level, BlockPos pos) {
        return Soil.read(level, pos);
    }
}
