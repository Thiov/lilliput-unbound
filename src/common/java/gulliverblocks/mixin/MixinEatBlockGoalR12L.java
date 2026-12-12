package gulliverblocks.mixin;

import gulliverblocks.life.Grazing;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.EatBlockGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * A sheep of another size grazes at its size (round 12, D435, {@code GB/life/Grazing}): the goal's check and its bite
 * run in the sheep's frame; vanilla's chance and its 40-tick animation stay as they are.
 */
@Mixin(EatBlockGoal.class)
public abstract class MixinEatBlockGoalR12L extends Goal {
    @Shadow @Final private Mob mob;
    @Shadow private int eatAnimationTick;

    @Inject(method = "canUse", at = @At("HEAD"), cancellable = true)
    private void gb$r12lGrazeCheck(CallbackInfoReturnable<Boolean> cir) {
        Mob m = this.mob;
        if (!(m.level() instanceof ServerLevel world) || !Grazing.framed(world, m)) return;
        if (m.getRandom().nextInt(this.adjustedTickDelay(m.isBaby() ? 50 : 1000)) != 0) cir.setReturnValue(false);
        else cir.setReturnValue(Grazing.canGraze(world, m));
    }

    @Inject(method = "tick", at = @At("HEAD"), cancellable = true)
    private void gb$r12lGrazeBite(CallbackInfo ci) {
        Mob m = this.mob;
        if (!(m.level() instanceof ServerLevel world) || !Grazing.framed(world, m)) return;
        int next = Math.max(0, this.eatAnimationTick - 1);
        if (next != this.adjustedTickDelay(4)) return; // vanilla only counts down
        int ate = Grazing.graze(world, m);
        if (ate < 0 || ate == 0 && Grazing.grazesWorld(m)) return; // vanilla's bite in the world
        this.eatAnimationTick = next;
        ci.cancel();
    }
}
