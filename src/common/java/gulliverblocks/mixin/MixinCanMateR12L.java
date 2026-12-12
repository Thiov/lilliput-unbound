package gulliverblocks.mixin;

import gulliverblocks.life.Breeding;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.animal.camel.Camel;
import net.minecraft.world.entity.animal.equine.AbstractHorse;
import net.minecraft.world.entity.animal.equine.Donkey;
import net.minecraft.world.entity.animal.equine.Horse;
import net.minecraft.world.entity.animal.equine.Llama;
import net.minecraft.world.entity.animal.wolf.Wolf;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Animals of different lattices don't mate (round 12, D434): vanilla's rule and every override that doesn't call it
 * (horses, donkeys, llamas, camels, wolves; cats and sniffers call Animal's). Both breeding goals and the brains'
 * love-making ask {@code canMate}, so a normal cow in love doesn't walk to a 1/8 one.
 */
@Mixin({Animal.class, AbstractHorse.class, Horse.class, Donkey.class, Llama.class, Camel.class, Wolf.class})
public abstract class MixinCanMateR12L {
    @Inject(method = "canMate(Lnet/minecraft/world/entity/animal/Animal;)Z", at = @At("RETURN"), cancellable = true)
    private void gb$r12lSameLattice(Animal partner, CallbackInfoReturnable<Boolean> cir) {
        if (cir.getReturnValueZ() && !Breeding.mayMate((Animal) (Object) this, partner)) cir.setReturnValue(false);
    }
}
