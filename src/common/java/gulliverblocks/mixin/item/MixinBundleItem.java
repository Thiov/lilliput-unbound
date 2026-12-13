//#if MC >= 1.20.5
package gulliverblocks.mixin.item;

import gulliverblocks.item.Containers;
import net.minecraft.world.entity.SlotAccess;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ClickAction;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.BundleItem;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** A bundle's scale is known while vanilla changes its contents (DESIGN.md 10.4, 12.3; round 3, D156). */
@Mixin(BundleItem.class)
public abstract class MixinBundleItem {
    @Inject(method = "overrideStackedOnOther", at = @At("HEAD"))
    private void gb$r3tOnOther(ItemStack self, Slot slot, ClickAction clickAction, Player player, CallbackInfoReturnable<Boolean> cir) {
        Containers.bundleStart(self);
    }

    @Inject(method = "overrideStackedOnOther", at = @At("RETURN"))
    private void gb$r3tOnOtherEnd(ItemStack self, Slot slot, ClickAction clickAction, Player player, CallbackInfoReturnable<Boolean> cir) {
        Containers.bundleEnd();
    }

    @Inject(method = "overrideOtherStackedOnMe", at = @At("HEAD"))
    private void gb$r3tOnMe(ItemStack self, ItemStack other, Slot slot, ClickAction clickAction, Player player, SlotAccess carriedItem,
                            CallbackInfoReturnable<Boolean> cir) {
        Containers.bundleStart(self);
    }

    @Inject(method = "overrideOtherStackedOnMe", at = @At("RETURN"))
    private void gb$r3tOnMeEnd(ItemStack self, ItemStack other, Slot slot, ClickAction clickAction, Player player, SlotAccess carriedItem,
                               CallbackInfoReturnable<Boolean> cir) {
        Containers.bundleEnd();
    }

    //#if MC >= 1.21.2
    @Inject(method = "dropContent(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/entity/player/Player;)Z", at = @At("HEAD"))
    private void gb$r3tDrop(ItemStack bundle, Player player, CallbackInfoReturnable<Boolean> cir) {
        Containers.bundleStart(bundle);
    }

    @Inject(method = "dropContent(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/entity/player/Player;)Z", at = @At("RETURN"))
    private void gb$r3tDropEnd(ItemStack bundle, Player player, CallbackInfoReturnable<Boolean> cir) {
        Containers.bundleEnd();
    }
    //#else
    //$$ @Inject(method = "dropContents(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/entity/player/Player;)Z", at = @At("HEAD"))
    //$$ private static void gb$r3tDrop(ItemStack bundle, Player player, CallbackInfoReturnable<Boolean> cir) {
    //$$     Containers.bundleStart(bundle);
    //$$ }
    //$$
    //$$ @Inject(method = "dropContents(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/entity/player/Player;)Z", at = @At("RETURN"))
    //$$ private static void gb$r3tDropEnd(ItemStack bundle, Player player, CallbackInfoReturnable<Boolean> cir) {
    //$$     Containers.bundleEnd();
    //$$ }
    //$$
    //$$ /** Before 1.21.2 the bundle drops copies of all its contents at once, not one removed stack: each copy is stamped. */
    //$$ @org.spongepowered.asm.mixin.injection.Redirect(method = "dropContents(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/entity/player/Player;)Z",
    //$$         at = @At(value = "INVOKE", target = "Lnet/minecraft/world/item/component/BundleContents;itemsCopy()Ljava/lang/Iterable;"))
    //$$ private static Iterable<ItemStack> gb$r3tDropStamped(net.minecraft.world.item.component.BundleContents contents) {
    //$$     java.util.List<ItemStack> out = new java.util.ArrayList<>();
    //$$     for (ItemStack s : contents.itemsCopy()) out.add(Containers.bundleOut(s));
    //$$     return out;
    //$$ }
    //#endif
}
//#endif
