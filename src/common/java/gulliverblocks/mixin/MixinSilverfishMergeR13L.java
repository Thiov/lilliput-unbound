package gulliverblocks.mixin;

import gulliverblocks.lattice.LatticeLevel;
import gulliverblocks.life.BlockGoals;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.RandomStrollGoal;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

/** A silverfish hides in a stone of its lattice (round 13, D517); its strolls between are in its frame, too. */
@Mixin(targets = "net.minecraft.world.entity.monster.Silverfish$SilverfishMergeWithStoneGoal")
public abstract class MixinSilverfishMergeR13L extends RandomStrollGoal implements BlockGoals.Framed, BlockGoals.OwnScaleOnly {
    private MixinSilverfishMergeR13L(PathfinderMob mob) {
        super(mob, 1.0D);
    }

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
