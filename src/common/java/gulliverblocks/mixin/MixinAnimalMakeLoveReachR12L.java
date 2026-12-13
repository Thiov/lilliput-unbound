//#if MC >= 1.20.5
package gulliverblocks.mixin;

import gulliverblocks.life.Breeding;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.behavior.AnimalMakeLove;
import net.minecraft.world.entity.animal.Animal;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * The brains' love-making (goats, axolotls, frogs, camels, armadillos, sniffers, hoglins) in the animal's size (round
 * 12, D434): the two walk to each other until vanilla's 2 of their own blocks apart and mate within 3 of them.
 */
@Mixin(AnimalMakeLove.class)
public abstract class MixinAnimalMakeLoveReachR12L {
    @Redirect(method = "tick(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/entity/animal/Animal;J)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/animal/Animal;closerThan(Lnet/minecraft/world/entity/Entity;D)Z"))
    private boolean gb$r12lMateReach(Animal body, Entity partner, double d) {
        return body.closerThan(partner, Breeding.reach(body, d));
    }

    @ModifyArg(method = {"start(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/entity/animal/Animal;J)V",
            "tick(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/entity/animal/Animal;J)V"},
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/ai/behavior/BehaviorUtils;lockGazeAndWalkToEachOther(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/entity/LivingEntity;FI)V"),
            index = 3)
    private int gb$r12lCloseEnough(LivingEntity body, LivingEntity partner, float speed, int close) {
        return Breeding.reach(body, close);
    }
}
//#endif
