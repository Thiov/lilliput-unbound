//#if MC < 1.20.5
//$$ package gulliverblocks.mixin;
//$$
//$$ import gulliverblocks.frame.ScaleFrame;
//$$ import net.minecraft.world.entity.Entity;
//$$ import net.minecraft.world.entity.EntityDimensions;
//$$ import net.minecraft.world.entity.Pose;
//$$ import net.minecraft.world.entity.item.PrimedTnt;
//$$ import net.minecraft.world.entity.projectile.AbstractArrow;
//$$ import org.spongepowered.asm.mixin.Mixin;
//$$ import org.spongepowered.asm.mixin.injection.At;
//$$ import org.spongepowered.asm.mixin.injection.Inject;
//$$ import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
//$$
//$$ /** {@code MixinLivingEyeHeightClassic} for the things whose eye height is a constant in blocks. */
//$$ @Mixin({PrimedTnt.class, AbstractArrow.class})
//$$ public abstract class MixinEyeHeightClassic {
//$$     @Inject(method = "getEyeHeight(Lnet/minecraft/world/entity/Pose;Lnet/minecraft/world/entity/EntityDimensions;)F", at = @At("RETURN"), cancellable = true)
//$$     private void gb$eyeHeight(Pose pose, EntityDimensions dimensions, CallbackInfoReturnable<Float> cir) {
//$$         float f = ScaleFrame.bodyFactor((Entity) (Object) this);
//$$         if (f != 1.0F) cir.setReturnValue(cir.getReturnValueF() * f);
//$$     }
//$$ }
//#endif
