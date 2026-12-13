//#if MC >= 1.20.5
package gulliverblocks.mixin.item;

import gulliverblocks.migrate.Legacy;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Stacks saved by Lilliput Unbound 1.x become today's items where every
 * decoded stack is built (the constructor the codecs use; DESIGN.md 18,
 * D174): the item is swapped before the stack exists, the scale component
 * replaces 1.x's own right after.
 */
@Mixin(ItemStack.class)
public abstract class MixinItemStackLegacy {
    @ModifyVariable(method = "<init>(Lnet/minecraft/core/Holder;ILnet/minecraft/core/component/DataComponentPatch;)V",
            at = @At("HEAD"), argsOnly = true, ordinal = 0)
    private static Holder<Item> gb$p8sLegacyItem(Holder<Item> item, Holder<Item> sameItem, int count, DataComponentPatch patch) {
        return Legacy.item(item, patch);
    }

    @Inject(method = "<init>(Lnet/minecraft/core/Holder;ILnet/minecraft/core/component/DataComponentPatch;)V", at = @At("RETURN"))
    private void gb$p8sLegacyScale(Holder<Item> item, int count, DataComponentPatch patch, CallbackInfo ci) {
        Integer k = Legacy.scale(patch);
        if (k == null) return;
        ItemStack self = (ItemStack) (Object) this;
        self.remove(Legacy.SCALED_BLOCK_DATA);
        if (k != 0 && !self.isEmpty()) self.set(gulliverblocks.init.GBComponents.SCALE, k);
    }
}
//#endif
