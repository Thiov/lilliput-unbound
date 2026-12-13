package gulliverblocks.mixin;

import gulliverblocks.family.Soil;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** The soil under a 1/8 carrot crop may be a normal farmland (round 13, D517); the crop itself must be the rabbit's own lattice's. */
@Mixin(targets = "net.minecraft.world.entity.animal.rabbit.Rabbit$RaidGardenGoal")
public abstract class MixinRaidGardenR13L {
    @Redirect(method = "isValidTarget", at = @At(value = "INVOKE", ordinal = 0, target = "Lnet/minecraft/world/level/LevelReader;getBlockState(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/block/state/BlockState;"))
    private BlockState gb$r13lSoil(LevelReader level, BlockPos pos) {
        return Soil.read(level, pos);
    }
}
