package gulliverblocks.mixin.item;

import gulliverblocks.api.ItemScale;
import gulliverblocks.item.StampedView;
import net.minecraft.world.inventory.FurnaceFuelSlot;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * A 1/8 coal can't fuel a normal furnace, and only 1/8 fuel goes into a 1/8
 * one (DESIGN.md 11.2): the fuel slot overrides {@code Slot.mayPlace}.
 */
@Mixin(FurnaceFuelSlot.class)
public abstract class MixinFurnaceFuelSlot {
    @Inject(method = "mayPlace", at = @At("HEAD"), cancellable = true)
    private void gb$scale(ItemStack stack, CallbackInfoReturnable<Boolean> cir) {
        int k = ((Slot) (Object) this).container instanceof StampedView v ? v.lattice() : 0;
        if (ItemScale.of(stack) != k) cir.setReturnValue(false);
    }
}
