//#if MC >= 1.20.5
package gulliverblocks.mixin.client;

import gulliverblocks.api.ItemScale;
import net.minecraft.world.inventory.tooltip.BundleTooltip;
import net.minecraft.world.inventory.tooltip.TooltipComponent;
import net.minecraft.world.item.BundleItem;
import net.minecraft.world.item.ItemStack;
//#if MC >= 26.1
import net.minecraft.world.item.ItemStackTemplate;
//#endif
import net.minecraft.world.item.component.BundleContents;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * A scaled bundle's tooltip shows its contents with the scale mark (round 5,
 * D263): the contents are stored without the scale component, the bundle
 * defines it (DESIGN.md 10.4, D29), so the tooltip gets a copy of them stamped
 * with the bundle's scale, which the slot badges then show. Display only:
 * the copy is never stored.
 */
@Mixin(BundleItem.class)
public abstract class MixinBundleItemTooltipR5 {
    @Inject(method = "getTooltipImage", at = @At("RETURN"), cancellable = true)
    private void gb$r5iScaledContents(ItemStack bundle, CallbackInfoReturnable<Optional<TooltipComponent>> cir) {
        int k = ItemScale.of(bundle);
        Optional<TooltipComponent> image = cir.getReturnValue();
        if (k == 0 || image == null || image.isEmpty() || !(image.get() instanceof BundleTooltip tooltip)) return;
        BundleContents contents = tooltip.contents();
        //#if MC >= 26.1
        List<ItemStackTemplate> stamped = new ArrayList<>(contents.items().size());
        for (ItemStackTemplate t : contents.items()) stamped.add(ItemStackTemplate.fromNonEmptyStack(ItemScale.with(t.create(), k)));
        cir.setReturnValue(Optional.of(new BundleTooltip(BundleContentsInvokerR5.gb$r5iNewContents(stamped, contents.getSelectedItemIndex()))));
        //#elif MC >= 1.21.2
        //$$ List<ItemStack> stamped = new ArrayList<>(contents.size());
        //$$ for (ItemStack t : contents.items()) stamped.add(ItemScale.with(t.copy(), k));
        //$$ cir.setReturnValue(Optional.of(new BundleTooltip(BundleContentsInvokerR5.gb$r5iNewContents(stamped, contents.weight(), contents.getSelectedItem()))));
        //#else
        //$$ // before 1.21.2 the contents have no selected item: the public constructor weighs them again
        //$$ List<ItemStack> stamped = new ArrayList<>(contents.size());
        //$$ for (ItemStack t : contents.items()) stamped.add(ItemScale.with(t.copy(), k));
        //$$ cir.setReturnValue(Optional.of(new BundleTooltip(new BundleContents(stamped))));
        //#endif
    }
}
//#endif
