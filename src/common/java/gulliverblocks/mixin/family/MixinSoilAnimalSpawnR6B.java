package gulliverblocks.mixin.family;

import gulliverblocks.family.Soil;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.entity.animal.Animal;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Animals spawned by a lattice spawner stand on grass of another scale (D350: what a body stands on). */
@Mixin(Animal.class)
public abstract class MixinSoilAnimalSpawnR6B {
    @Redirect(method = "checkAnimalSpawnRules", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/LevelAccessor;getBlockState(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/block/state/BlockState;"))
    private static BlockState gb$r6bGround(LevelAccessor level, BlockPos pos) {
        return Soil.read(level, pos);
    }
}
