package gulliverblocks.mixin.family;

import gulliverblocks.family.Soil;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.entity.Mob;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Mobs spawned in a lattice check the block of another scale under them as that block (D350). */
@Mixin(Mob.class)
public abstract class MixinSoilMobSpawnR6B {
    @Redirect(method = "checkMobSpawnRules", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/LevelAccessor;getBlockState(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/block/state/BlockState;"))
    private static BlockState gb$r6bGround(LevelAccessor level, BlockPos pos) {
        return Soil.read(level, pos);
    }
}
