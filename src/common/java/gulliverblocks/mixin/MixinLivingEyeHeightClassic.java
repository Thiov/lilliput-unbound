//#if MC < 1.20.5
//$$ package gulliverblocks.mixin;
//$$
//$$ import gulliverblocks.frame.ScaleFrame;
//$$ import net.minecraft.world.entity.EntityDimensions;
//$$ import net.minecraft.world.entity.LivingEntity;
//$$ import net.minecraft.world.entity.Pose;
//$$ import org.spongepowered.asm.mixin.Mixin;
//$$ import org.spongepowered.asm.mixin.Shadow;
//$$ import org.spongepowered.asm.mixin.injection.At;
//$$ import org.spongepowered.asm.mixin.injection.Inject;
//$$ import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
//$$
//$$ /**
//$$  * A body's eye height before 1.20.5 is asked with its dimensions, and many bodies answer blocks of their own (a player 1.62):
//$$  * a scaled or framed body is asked with its unscaled dimensions and the answer is scaled, as the newer versions scale the
//$$  * eye height in the dimensions (D475).
//$$  */
//$$ @Mixin(LivingEntity.class)
//$$ public abstract class MixinLivingEyeHeightClassic {
//$$     @Shadow
//$$     protected abstract float getStandingEyeHeight(Pose pose, EntityDimensions dimensions);
//$$
//$$     @Inject(method = "getEyeHeight(Lnet/minecraft/world/entity/Pose;Lnet/minecraft/world/entity/EntityDimensions;)F", at = @At("HEAD"), cancellable = true)
//$$     private void gb$eyeHeight(Pose pose, EntityDimensions dimensions, CallbackInfoReturnable<Float> cir) {
//$$         float f = ScaleFrame.bodyFactor((LivingEntity) (Object) this);
//$$         if (f == 1.0F) return;
//$$         cir.setReturnValue((pose == Pose.SLEEPING ? 0.2F : getStandingEyeHeight(pose, ScaleFrame.scale(dimensions, 1.0F / f))) * f);
//$$     }
//$$ }
//#endif
