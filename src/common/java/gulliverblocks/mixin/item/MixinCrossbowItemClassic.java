//#if MC < 1.20.5
//$$ package gulliverblocks.mixin.item;
//$$
//$$ import gulliverblocks.item.ItemLaws;
//$$ import gulliverblocks.version.classic.Old;
//$$ import net.minecraft.world.entity.LivingEntity;
//$$ import net.minecraft.world.item.CrossbowItem;
//$$ import net.minecraft.world.item.ItemStack;
//$$ import org.spongepowered.asm.mixin.Mixin;
//$$ import org.spongepowered.asm.mixin.injection.At;
//$$ import org.spongepowered.asm.mixin.injection.Inject;
//$$ import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
//$$
//$$ /** {@code MixinCrossbowItem} before 1.20.5: the charge time of the crossbow's current user. */
//$$ @Mixin(CrossbowItem.class)
//$$ public abstract class MixinCrossbowItemClassic {
//$$     @Inject(method = "getChargeDuration", at = @At("RETURN"), cancellable = true)
//$$     private static void gb$chargeTime(ItemStack crossbow, CallbackInfoReturnable<Integer> cir) {
//$$         LivingEntity user = Old.drawer(crossbow);
//$$         double draw = user == null ? 1.0D : ItemLaws.drawTime(user, crossbow);
//$$         if (draw != 1.0D) cir.setReturnValue(Math.max(1, (int) Math.round(cir.getReturnValueI() * draw)));
//$$     }
//$$ }
//#endif
