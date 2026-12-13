//#if MC < 1.20.5
//$$ package gulliverblocks.mixin.item;
//$$
//$$ import gulliverblocks.version.classic.Old;
//$$ import net.minecraft.world.InteractionHand;
//$$ import net.minecraft.world.entity.LivingEntity;
//$$ import org.spongepowered.asm.mixin.Mixin;
//$$ import org.spongepowered.asm.mixin.injection.At;
//$$ import org.spongepowered.asm.mixin.injection.Inject;
//$$ import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
//$$
//$$ /** Remembers whose crossbow is being drawn: before 1.20.5 its charge time is asked without the user (D474). */
//$$ @Mixin(LivingEntity.class)
//$$ public abstract class MixinCrossbowUserClassic {
//$$     @Inject(method = "startUsingItem", at = @At("HEAD"))
//$$     private void gb$user(InteractionHand hand, CallbackInfo ci) {
//$$         LivingEntity self = (LivingEntity) (Object) this;
//$$         Old.draws(self.getItemInHand(hand), self);
//$$     }
//$$ }
//#endif
