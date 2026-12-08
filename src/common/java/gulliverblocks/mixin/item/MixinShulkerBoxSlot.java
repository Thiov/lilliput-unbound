package gulliverblocks.mixin.item;

import gulliverblocks.item.Boundary;
import net.minecraft.world.inventory.ShulkerBoxSlot;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * A shulker box holds items of exactly its own scale (DESIGN.md 10.4, 12.3;
 * round 4, D212): its menu slot overrides {@code Slot.mayPlace} without
 * calling it, so the boundary rule of every other slot is repeated here. A
 * normal box takes no 1/8 item, a 1/8 box no normal one.
 */
@Mixin(ShulkerBoxSlot.class)
public abstract class MixinShulkerBoxSlot {
    @Inject(method = "mayPlace", at = @At("HEAD"), cancellable = true)
    private void gb$r4tScale(ItemStack stack, CallbackInfoReturnable<Boolean> cir) {
        if (!Boundary.slotTakes(((Slot) (Object) this).container, stack)) cir.setReturnValue(false);
    }
}
