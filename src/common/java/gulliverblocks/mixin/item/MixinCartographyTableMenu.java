package gulliverblocks.mixin.item;

import gulliverblocks.item.Containers;
import net.minecraft.world.inventory.CartographyTableMenu;
import net.minecraft.world.inventory.ResultContainer;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** A cartography table makes nothing from a map and an addition of different scales (DESIGN.md 11.1; round 3, D158). */
@Mixin(CartographyTableMenu.class)
public abstract class MixinCartographyTableMenu {
    @Shadow
    @Final
    private ResultContainer resultContainer;

    @Inject(method = "setupResultSlot", at = @At("TAIL"))
    private void gb$r3tOneScale(ItemStack mapStack, ItemStack additionalStack, ItemStack resultStack, CallbackInfo ci) {
        if (!Containers.oneScale(mapStack, additionalStack) && !resultContainer.getItem(2).isEmpty()) {
            resultContainer.removeItemNoUpdate(2);
            ((CartographyTableMenu) (Object) this).broadcastChanges();
        }
    }
}
