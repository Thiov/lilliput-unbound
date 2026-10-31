package gulliverblocks.mixin;

import gulliverblocks.frame.Surfaces;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Speed and jump factors read through covers and splits (DESIGN.md 6.1, 6.2; D45). */
@Mixin(Entity.class)
public abstract class MixinEntitySurfaces {
    @Redirect(method = {"getBlockSpeedFactor", "getBlockJumpFactor"}, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/Level;getBlockState(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/block/state/BlockState;"))
    private BlockState gb$surface(Level level, BlockPos pos) {
        return Surfaces.surface(level, pos, level.getBlockState(pos));
    }
}
