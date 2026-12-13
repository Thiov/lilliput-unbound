package gulliverblocks.mixin;

import gulliverblocks.family.Soil;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.TurtleEggBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Turtle eggs lie on (and hatch on) sand of any scale: a marker under them is the real block behind it (round 13, D516, as D350). */
@Mixin(TurtleEggBlock.class)
public abstract class MixinTurtleEggSandR13L {
    @Redirect(method = "isSand", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/BlockGetter;getBlockState(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/block/state/BlockState;"))
    private static BlockState gb$r13lSand(BlockGetter level, BlockPos pos) {
        return Soil.read(level, pos);
    }
}
