package gulliverblocks.mixin;

import gulliverblocks.life.BlockGoals;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.WrappedGoal;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Goals about blocks run in a framed mob's frame, from their check to their end (round 13, D517, {@code GB/life/BlockGoals}). */
@Mixin(WrappedGoal.class)
public abstract class MixinWrappedGoalR13L {
    @Redirect(method = "canUse", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/ai/goal/Goal;canUse()Z"))
    private boolean gb$r13lCanUse(Goal goal) {
        return BlockGoals.canUse(goal);
    }

    @Redirect(method = "canContinueToUse", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/ai/goal/Goal;canContinueToUse()Z"))
    private boolean gb$r13lContinue(Goal goal) {
        return BlockGoals.canContinueToUse(goal);
    }

    @Redirect(method = "start", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/ai/goal/Goal;start()V"))
    private void gb$r13lStart(Goal goal) {
        BlockGoals.run(goal, goal::start);
    }

    @Redirect(method = "tick", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/ai/goal/Goal;tick()V"))
    private void gb$r13lTick(Goal goal) {
        BlockGoals.run(goal, goal::tick);
    }

    @Redirect(method = "stop", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/ai/goal/Goal;stop()V"))
    private void gb$r13lStop(Goal goal) {
        BlockGoals.stop(goal);
    }
}
