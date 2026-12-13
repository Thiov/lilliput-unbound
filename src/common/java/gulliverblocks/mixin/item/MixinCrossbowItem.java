//#if MC >= 1.20.5
package gulliverblocks.mixin.item;

import gulliverblocks.item.ItemLaws;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Crossbow charge time times the handling ratio (DESIGN.md 10.2). */
@Mixin(CrossbowItem.class)
public abstract class MixinCrossbowItem {
    @Inject(method = "getChargeDuration", at = @At("RETURN"), cancellable = true)
    private static void gb$chargeTime(ItemStack crossbow, LivingEntity user, CallbackInfoReturnable<Integer> cir) {
        double draw = ItemLaws.drawTime(user, crossbow);
        if (draw != 1.0D) cir.setReturnValue(Math.max(1, (int) Math.round(cir.getReturnValueI() * draw)));
    }
}
//#endif
