package gulliverblocks.mixin;

import gulliverblocks.lattice.LatticeLevel;
import gulliverblocks.life.BlockGoals;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Enderman;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;

/** Endermen take and leave blocks of their own lattice only (round 13, D517): a block has no scale in their hands but theirs. */
@Mixin(targets = "net.minecraft.world.entity.monster.Enderman$EndermanLeaveBlockGoal")
public abstract class MixinEndermanLeaveR13L implements BlockGoals.Framed, BlockGoals.OwnScaleOnly {
    @Shadow @Final private Enderman enderman;
    @Unique private @Nullable LatticeLevel gb$r13lLevel;

    @Override
    public Mob gb$r13lMob() {
        return this.enderman;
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
