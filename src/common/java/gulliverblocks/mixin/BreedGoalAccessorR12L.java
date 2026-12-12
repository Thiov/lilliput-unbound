package gulliverblocks.mixin;

import net.minecraft.world.entity.ai.goal.BreedGoal;
import net.minecraft.world.entity.animal.Animal;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Round 12 life: the two animals of a breeding goal (a fox's goal makes its own baby, D434). */
@Mixin(BreedGoal.class)
public interface BreedGoalAccessorR12L {
    @Accessor("animal")
    Animal gb$r12lAnimal();

    @Accessor("partner")
    Animal gb$r12lPartner();
}
