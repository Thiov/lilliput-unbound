package gulliverblocks.mixin;

import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.GoalSelector;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** A mob's own goals (the self-test drives them). */
@Mixin(Mob.class)
public interface MobGoalsAccessorR13L {
    @Accessor("goalSelector")
    GoalSelector gb$r13lGoals();
}
