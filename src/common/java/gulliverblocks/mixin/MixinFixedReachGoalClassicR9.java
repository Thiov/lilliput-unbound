//#if MC < 1.20.5
//$$ package gulliverblocks.mixin;
//$$
//$$ import gulliverblocks.api.Bodies;
//$$ import net.minecraft.world.entity.LivingEntity;
//$$ import net.minecraft.world.entity.PathfinderMob;
//$$ import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
//$$ import org.spongepowered.asm.mixin.Mixin;
//$$ import org.spongepowered.asm.mixin.injection.At;
//$$ import org.spongepowered.asm.mixin.injection.Inject;
//$$ import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
//$$
//$$ /** Spiders, killer rabbits and polar bears reach a fixed 4 square blocks plus the target's width before 1.20.5: in their own blocks (D477). */
//$$ @Mixin(targets = {"net.minecraft.world.entity.monster.Spider$SpiderAttackGoal", "net.minecraft.world.entity.animal.Rabbit$EvilRabbitAttackGoal",
//$$         "net.minecraft.world.entity.animal.PolarBear$PolarBearMeleeAttackGoal"})
//$$ public abstract class MixinFixedReachGoalClassicR9 extends MeleeAttackGoal {
//$$     private MixinFixedReachGoalClassicR9(PathfinderMob mob, double speed, boolean follow) {
//$$         super(mob, speed, follow);
//$$     }
//$$
//$$     @Inject(method = "getAttackReachSqr", at = @At("RETURN"), cancellable = true)
//$$     private void gb$r9Reach(LivingEntity target, CallbackInfoReturnable<Double> cir) {
//$$         double size = Bodies.size(mob), width = target.getBbWidth();
//$$         if (size != 1.0D) cir.setReturnValue((cir.getReturnValueD() - width) * size * size + width * size);
//$$     }
//$$ }
//#endif
