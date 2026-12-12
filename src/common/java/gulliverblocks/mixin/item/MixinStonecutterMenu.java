package gulliverblocks.mixin.item;

import gulliverblocks.api.ItemScale;
import gulliverblocks.item.ScaledRecipes;
import net.minecraft.world.Container;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.inventory.StonecutterMenu;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * The stonecutter's result has its input's scale (DESIGN.md 11.1): its
 * recipes are chosen by item from a precomputed list, so the result is
 * stamped after it is set up.
 */
@Mixin(StonecutterMenu.class)
public abstract class MixinStonecutterMenu {
    @Shadow
    @Final
    private Slot resultSlot;

    @Shadow
    @Final
    public Container container;

    @Inject(method = "setupResultSlot", at = @At("TAIL"))
    //#if MC >= 1.21.2
    private void gb$stampResult(int index, CallbackInfo ci) {
    //#else
    //$$ private void gb$stampResult(CallbackInfo ci) {
    //#endif
        ItemStack result = this.resultSlot.getItem();
        int k = ItemScale.of(this.container.getItem(0));
        if (!result.isEmpty() && k != 0 && ItemScale.of(result) != k) this.resultSlot.set(ScaledRecipes.stamp(k, result));
    }
}
