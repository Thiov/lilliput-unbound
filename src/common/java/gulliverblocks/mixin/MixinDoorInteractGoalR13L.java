package gulliverblocks.mixin;

import gulliverblocks.lattice.LatticeLevel;
import gulliverblocks.life.BlockGoals;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.DoorInteractGoal;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;

/** Breaking and opening doors happens in the mob's frame: doors of its lattice (round 13, D517, {@code GB/life/BlockGoals}). */
@Mixin(DoorInteractGoal.class)
public abstract class MixinDoorInteractGoalR13L implements BlockGoals.Framed {
    @Shadow protected Mob mob;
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
        return true;
    }
}
