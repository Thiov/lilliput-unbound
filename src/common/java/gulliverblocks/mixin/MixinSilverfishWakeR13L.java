package gulliverblocks.mixin;

import gulliverblocks.lattice.LatticeLevel;
import gulliverblocks.life.BlockGoals;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Silverfish;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;

/** A hurt silverfish wakes the ones in infested blocks of its lattice (round 13, D517). */
@Mixin(targets = "net.minecraft.world.entity.monster.Silverfish$SilverfishWakeUpFriendsGoal")
public abstract class MixinSilverfishWakeR13L implements BlockGoals.Framed, BlockGoals.OwnScaleOnly {
    @Shadow @Final private Silverfish silverfish;
    @Unique private @Nullable LatticeLevel gb$r13lLevel;

    @Override
    public Mob gb$r13lMob() {
        return this.silverfish;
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
