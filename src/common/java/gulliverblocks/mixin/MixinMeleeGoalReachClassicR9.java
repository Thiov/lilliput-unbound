//#if MC < 1.20.5
//$$ package gulliverblocks.mixin;
//$$
//$$ import gulliverblocks.api.Bodies;
//$$ import net.minecraft.world.entity.LivingEntity;
//$$ import net.minecraft.world.entity.PathfinderMob;
//$$ import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
//$$ import org.spongepowered.asm.mixin.Final;
//$$ import org.spongepowered.asm.mixin.Mixin;
//$$ import org.spongepowered.asm.mixin.Shadow;
//$$ import org.spongepowered.asm.mixin.injection.At;
//$$ import org.spongepowered.asm.mixin.injection.Inject;
//$$ import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
//$$
//$$ /** The melee goal's own copy of the mob's reach before 1.20.5 ({@code MixinMobReachClassicR9}, D404, D477). */
//$$ @Mixin(MeleeAttackGoal.class)
//$$ public abstract class MixinMeleeGoalReachClassicR9 {
//$$     @Shadow
//$$     @Final
//$$     protected PathfinderMob mob;
//$$
//$$     @Inject(method = "getAttackReachSqr", at = @At("RETURN"), cancellable = true)
//$$     private void gb$r9Reach(LivingEntity target, CallbackInfoReturnable<Double> cir) {
//$$         double size = Bodies.size(mob);
//$$         if (size != 1.0D) cir.setReturnValue(cir.getReturnValue() + target.getBbWidth() * (size - 1.0D));
//$$     }
//$$ }
//#endif
