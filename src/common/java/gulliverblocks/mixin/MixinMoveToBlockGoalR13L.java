package gulliverblocks.mixin;

import gulliverblocks.frame.ScaleFrame;
import gulliverblocks.lattice.LatticeLevel;
import gulliverblocks.life.BlockGoals;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.MoveToBlockGoal;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Goals that go to a block and do something there (rabbits' carrots, foxes' berries, turtles' eggs, trampled eggs, cats'
 * beds, striders' lava) run in their mob's frame (round 13, D517, {@code GB/life/BlockGoals}).
 */
@Mixin(MoveToBlockGoal.class)
public abstract class MixinMoveToBlockGoalR13L implements BlockGoals.Framed {
    @Shadow @Final protected PathfinderMob mob;
    @Shadow protected int nextStartTick;
    /** The last check searched and found nothing (it didn't just wait for its next turn). */
    @Unique private boolean gb$r13lSearched;
    @Unique private @Nullable LatticeLevel gb$r13lLevel;

    @Override
    public Mob gb$r13lMob() {
        return this.mob;
    }

    @Override
    public @Nullable LatticeLevel gb$r13lLevel() {
        return this.gb$r13lLevel;
    }

    @Override
    public void gb$r13lLevel(@Nullable LatticeLevel level) {
        this.gb$r13lLevel = level;
    }

    @Override
    public boolean gb$r13lAgain() {
        if (!this.gb$r13lSearched) return false;
        this.gb$r13lSearched = false;
        this.nextStartTick = 0;
        return true;
    }

    @Inject(method = "findNearestBlock", at = @At("RETURN"))
    private void gb$r13lSearchedHere(CallbackInfoReturnable<Boolean> cir) {
        this.gb$r13lSearched = !cir.getReturnValueZ();
    }

    /** The place a mob is tied to is a world block (a leash, a hut). */
    @Redirect(method = "findNearestBlock", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/PathfinderMob;isWithinHome(Lnet/minecraft/core/BlockPos;)Z"))
    private boolean gb$r13lWithinHome(PathfinderMob mob, BlockPos pos) {
        LatticeLevel l = BlockGoals.active(mob);
        return mob.isWithinHome(l == null ? pos : BlockPos.containing(ScaleFrame.toWorld(l, Vec3.atCenterOf(pos))));
    }
}
