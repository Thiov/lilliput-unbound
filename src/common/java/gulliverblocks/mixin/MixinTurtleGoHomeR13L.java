package gulliverblocks.mixin;

import gulliverblocks.life.Turtles;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Position;
import net.minecraft.world.entity.animal.turtle.Turtle;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** A turtle goes home to within vanilla's distances in its own size (round 13, D516), a small one straight at the end. */
@Mixin(targets = "net.minecraft.world.entity.animal.turtle.Turtle$TurtleGoHomeGoal")
public abstract class MixinTurtleGoHomeR13L {
    @Shadow @Final private Turtle turtle;
    @Shadow @Final private double speedModifier;

    @Redirect(method = {"canUse", "canContinueToUse", "tick"}, at = @At(value = "INVOKE", target = "Lnet/minecraft/core/BlockPos;closerToCenterThan(Lnet/minecraft/core/Position;D)Z"))
    private boolean gb$r13lAwayFromHome(BlockPos home, Position at, double d) {
        return Turtles.near(this.turtle, home, at, d);
    }

    @Inject(method = "tick", at = @At("HEAD"), cancellable = true)
    private void gb$r13lStraightHome(CallbackInfo ci) {
        if (Turtles.straightHome(this.turtle, this.speedModifier)) ci.cancel();
    }
}
