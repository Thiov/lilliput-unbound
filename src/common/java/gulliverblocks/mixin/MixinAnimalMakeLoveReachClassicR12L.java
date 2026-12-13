//#if MC < 1.20.5
//$$ package gulliverblocks.mixin;
//$$
//$$ import gulliverblocks.life.Breeding;
//$$ import net.minecraft.world.entity.Entity;
//$$ import net.minecraft.world.entity.LivingEntity;
//$$ import net.minecraft.world.entity.ai.behavior.AnimalMakeLove;
//$$ import net.minecraft.world.entity.ai.behavior.BehaviorUtils;
//$$ import net.minecraft.world.entity.animal.Animal;
//$$ import org.spongepowered.asm.mixin.Mixin;
//$$ import org.spongepowered.asm.mixin.injection.At;
//$$ import org.spongepowered.asm.mixin.injection.Redirect;
//$$
//$$ /** {@code MixinAnimalMakeLoveReachR12L} before 1.20.5, where "close enough" (2 blocks) is inside the shared walk helper. */
//$$ @Mixin(AnimalMakeLove.class)
//$$ public abstract class MixinAnimalMakeLoveReachClassicR12L {
//$$     @Redirect(method = "tick(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/entity/animal/Animal;J)V",
//$$             at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/animal/Animal;closerThan(Lnet/minecraft/world/entity/Entity;D)Z"))
//$$     private boolean gb$r12lMateReach(Animal body, Entity partner, double d) {
//$$         return body.closerThan(partner, Breeding.reach(body, d));
//$$     }
//$$
//$$     @Redirect(method = {"start(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/entity/animal/Animal;J)V",
//$$             "tick(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/entity/animal/Animal;J)V"},
//$$             at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/ai/behavior/BehaviorUtils;lockGazeAndWalkToEachOther(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/entity/LivingEntity;F)V"))
//$$     private void gb$r12lCloseEnough(LivingEntity body, LivingEntity partner, float speed) {
//$$         BehaviorUtils.lockGazeAndWalkToEachOther(body, partner, speed);
//$$         int close = Breeding.reach(body, 2);
//$$         if (close == 2) return;
//$$         BehaviorUtils.setWalkAndLookTargetMemories(body, partner, speed, close);
//$$         BehaviorUtils.setWalkAndLookTargetMemories(partner, body, speed, close);
//$$     }
//$$ }
//#endif
