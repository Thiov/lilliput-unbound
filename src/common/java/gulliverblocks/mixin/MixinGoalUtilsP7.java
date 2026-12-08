package gulliverblocks.mixin;

import gulliverblocks.lattice.LatticeLevel;
import gulliverblocks.life.FramePaths;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.util.GoalUtils;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Random walk targets chosen in a frame (P7, D136: strolls of the framed
 * behaviours) are moved up out of solid ground as the lattice's view shows
 * it: a cover of the world's stone is stone, not an empty marker.
 */
@Mixin(GoalUtils.class)
public abstract class MixinGoalUtilsP7 {
    @Inject(method = "isSolid", at = @At("HEAD"), cancellable = true)
    private static void gb$p7bSolidInFrame(PathfinderMob mob, BlockPos pos, CallbackInfoReturnable<Boolean> cir) {
        if (mob.level() instanceof LatticeLevel l) cir.setReturnValue(FramePaths.surface(l, pos).isSolid());
    }
}
