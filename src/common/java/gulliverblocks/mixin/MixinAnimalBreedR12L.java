package gulliverblocks.mixin;

import gulliverblocks.life.Breeding;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.animal.sniffer.Sniffer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Two animals breed at their lattice (round 12, D434): the baby (or a sniffer's egg) born meanwhile is matter of the
 * parents' lattice. The sniffer lays its egg in its own override.
 */
@Mixin({Animal.class, Sniffer.class})
public abstract class MixinAnimalBreedR12L {
    @Inject(method = "spawnChildFromBreeding(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/entity/animal/Animal;)V", at = @At("HEAD"))
    private void gb$r12lBreedBegin(ServerLevel level, Animal partner, CallbackInfo ci) {
        Breeding.beginParents((Animal) (Object) this, partner);
    }

    @Inject(method = "spawnChildFromBreeding(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/entity/animal/Animal;)V", at = @At("RETURN"))
    private void gb$r12lBreedEnd(ServerLevel level, Animal partner, CallbackInfo ci) {
        Breeding.end();
    }
}
