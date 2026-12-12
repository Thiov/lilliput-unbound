//#if MC >= 1.21.2
package gulliverblocks.mixin.item;

import gulliverblocks.item.ItemLaws;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Saddles, horse and wolf armor and mob armor fit only at the body's scale
 * (DESIGN.md 10.2): {@code isEquippableInSlot} is what equipping by hand,
 * dispensers and the horse menu ask.
 */
@Mixin(LivingEntity.class)
public abstract class MixinLivingEntityEquip {
    @Inject(method = "isEquippableInSlot", at = @At("HEAD"), cancellable = true)
    private void gb$fits(ItemStack stack, EquipmentSlot slot, CallbackInfoReturnable<Boolean> cir) {
        if (!ItemLaws.mayEquip((LivingEntity) (Object) this, stack, slot)) cir.setReturnValue(false);
    }
}
//#endif
