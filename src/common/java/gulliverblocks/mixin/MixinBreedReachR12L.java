package gulliverblocks.mixin;

import gulliverblocks.life.Breeding;
import net.minecraft.world.entity.ai.goal.BreedGoal;
import net.minecraft.world.entity.animal.Animal;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

/**
 * A breeding goal's distances in the animal's size (round 12, D434): it looks for a partner within vanilla's 8 of its
 * own blocks and mates within 3 of them, so two 1/8 cows two blocks apart (16 of theirs) don't find each other.
 */
@Mixin(BreedGoal.class)
public abstract class MixinBreedReachR12L {
    @Shadow @Final protected Animal animal;

    @ModifyConstant(method = "getFreePartner", constant = @Constant(doubleValue = 8.0D))
    private double gb$r12lSearch(double d) {
        return Breeding.reach(animal, d);
    }

    @ModifyConstant(method = "tick", constant = @Constant(doubleValue = 9.0D))
    private double gb$r12lMateSq(double sq) {
        double r = Breeding.reach(animal, 3.0D);
        return sq * (r * r) / 9.0D;
    }
}
