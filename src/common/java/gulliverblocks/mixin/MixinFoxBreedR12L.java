package gulliverblocks.mixin;

import gulliverblocks.life.Breeding;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Foxes make their baby in their own breeding goal (it trusts the players who fed them): at the parents' lattice (D434). */
@Mixin(targets = "net.minecraft.world.entity.animal.fox.Fox$FoxBreedGoal")
public abstract class MixinFoxBreedR12L {
    @Inject(method = "breed()V", at = @At("HEAD"))
    private void gb$r12lFoxBegin(CallbackInfo ci) {
        BreedGoalAccessorR12L goal = (BreedGoalAccessorR12L) (Object) this;
        Breeding.beginParents(goal.gb$r12lAnimal(), goal.gb$r12lPartner());
    }

    @Inject(method = "breed()V", at = @At("RETURN"))
    private void gb$r12lFoxEnd(CallbackInfo ci) {
        Breeding.end();
    }
}
