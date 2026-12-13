//#if MC >= 1.20.5
package gulliverblocks.mixin.item;

import gulliverblocks.item.Containers;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.BundleContents;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * The boundary of a bundle (DESIGN.md 10.4, 12.3; round 3, D156): only items
 * of the bundle's scale go in, stripped of the scale component; what comes
 * out is stamped with it. Active while a bundle operation runs (MixinBundleItem).
 */
@Mixin(BundleContents.Mutable.class)
public abstract class MixinBundleContentsMutable {
    @Inject(method = "tryInsert", at = @At("HEAD"), cancellable = true)
    private void gb$r3tIn(ItemStack itemsToAdd, CallbackInfoReturnable<Integer> cir) {
        if (!Containers.bundleTakes(itemsToAdd)) cir.setReturnValue(0);
        else Containers.bundleStrip(itemsToAdd);
    }

    @Inject(method = "tryInsert", at = @At("RETURN"))
    private void gb$r3tLeft(ItemStack itemsToAdd, CallbackInfoReturnable<Integer> cir) {
        Containers.bundleLeft(itemsToAdd);
    }

    @Inject(method = "tryTransfer", at = @At("HEAD"), cancellable = true)
    private void gb$r3tTransfer(Slot slot, Player player, CallbackInfoReturnable<Integer> cir) {
        if (!Containers.bundleTakes(slot.getItem())) cir.setReturnValue(0);
    }

    @Inject(method = "removeOne", at = @At("RETURN"), cancellable = true)
    private void gb$r3tOut(CallbackInfoReturnable<ItemStack> cir) {
        ItemStack out = cir.getReturnValue();
        ItemStack stamped = Containers.bundleOut(out);
        if (stamped != out) cir.setReturnValue(stamped);
    }
}
//#endif
