package gulliverblocks.mixin.item;

import gulliverblocks.api.ItemScale;
import net.minecraft.world.inventory.FurnaceFuelSlot;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** A 1/8 coal can't fuel a normal furnace (DESIGN.md 11.2): the fuel slot overrides {@code Slot.mayPlace}. */
@Mixin(FurnaceFuelSlot.class)
public abstract class MixinFurnaceFuelSlot {
    @Inject(method = "mayPlace", at = @At("HEAD"), cancellable = true)
    private void gb$noStamps(ItemStack stack, CallbackInfoReturnable<Boolean> cir) {
        if (ItemScale.of(stack) != 0) cir.setReturnValue(false);
    }
}
