package gulliverblocks.mixin;

import gulliverblocks.life.BlockGoals;
import gulliverblocks.life.Turtles;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Position;
import net.minecraft.world.entity.animal.turtle.Turtle;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** A turtle lays near its home, measured in its size (round 13, D516); the eggs are its lattice's, never the world's for a bigger one. */
@Mixin(targets = "net.minecraft.world.entity.animal.turtle.Turtle$TurtleLayEggGoal")
public abstract class MixinTurtleLayEggR13L implements BlockGoals.OwnScaleOnly {
    @Shadow @Final private Turtle turtle;

    @Redirect(method = {"canUse", "canContinueToUse"}, at = @At(value = "INVOKE", target = "Lnet/minecraft/core/BlockPos;closerToCenterThan(Lnet/minecraft/core/Position;D)Z"))
    private boolean gb$r13lNearHome(BlockPos home, Position at, double d) {
        return Turtles.near(this.turtle, home, at, d);
    }
}
