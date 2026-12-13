//#if MC < 1.20.5
//$$ package gulliverblocks.mixin;
//$$
//$$ import gulliverblocks.api.Bodies;
//$$ import net.minecraft.world.entity.LivingEntity;
//$$ import net.minecraft.world.entity.Mob;
//$$ import org.spongepowered.asm.mixin.Mixin;
//$$ import org.spongepowered.asm.mixin.injection.At;
//$$ import org.spongepowered.asm.mixin.injection.Inject;
//$$ import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
//$$
//$$ /**
//$$  * {@code MixinMobReachR9} before 1.20.5 (D404, D477): the squared reach is (2 x own width)² plus the target's width, blocks
//$$  * added to square blocks; in the mob's own units the second term is the target's width times the mob's size.
//$$  */
//$$ @Mixin(Mob.class)
//$$ public abstract class MixinMobReachClassicR9 {
//$$     @Inject(method = "getMeleeAttackRangeSqr", at = @At("RETURN"), cancellable = true)
//$$     private void gb$r9Reach(LivingEntity target, CallbackInfoReturnable<Double> cir) {
//$$         double size = Bodies.size((Mob) (Object) this);
//$$         if (size != 1.0D) cir.setReturnValue(cir.getReturnValue() + target.getBbWidth() * (size - 1.0D));
//$$     }
//$$ }
//#endif
