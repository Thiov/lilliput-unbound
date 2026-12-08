package gulliverblocks.mixin;

import gulliverblocks.lattice.LatticeLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.navigation.GroundPathNavigation;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.pathfinder.Path;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * A ground mob that asks for a path while it is in its frame (P7, D136)
 * gives a frame position: vanilla's adjustment of the target to the surface
 * reads the navigation's own level (the world) at that position and is
 * skipped.
 */
@Mixin(GroundPathNavigation.class)
public abstract class MixinGroundPathNavigationP7 extends PathNavigation {
    private MixinGroundPathNavigationP7(Mob mob, Level level) {
        super(mob, level);
    }

    @Inject(method = "createPath(Lnet/minecraft/core/BlockPos;I)Lnet/minecraft/world/level/pathfinder/Path;", at = @At("HEAD"), cancellable = true)
    private void gb$p7bFrameTarget(BlockPos pos, int reachRange, CallbackInfoReturnable<Path> cir) {
        if (this.mob.level() instanceof LatticeLevel) cir.setReturnValue(super.createPath(pos, reachRange));
    }
}
