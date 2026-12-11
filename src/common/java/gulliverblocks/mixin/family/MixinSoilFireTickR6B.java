package gulliverblocks.mixin.family;

import gulliverblocks.family.Soil;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.FireBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Fire on the dimension's infiniburn blocks of another scale burns on (D350): the tick's first read is the block below. */
@Mixin(FireBlock.class)
public abstract class MixinSoilFireTickR6B {
    @Redirect(method = "tick", at = @At(value = "INVOKE", ordinal = 0, 
            target = "Lnet/minecraft/server/level/ServerLevel;getBlockState(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/block/state/BlockState;"))
    private BlockState gb$r6bInfiniburn(ServerLevel level, BlockPos pos) {
        return Soil.read(level, pos);
    }
}
