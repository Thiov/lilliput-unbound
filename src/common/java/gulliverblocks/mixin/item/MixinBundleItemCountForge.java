//#if FORGE && MC >= 26.1 && MC < 26.3
//$$ package gulliverblocks.mixin.item;
//$$
//$$ import gulliverblocks.api.ItemScale;
//$$ import net.minecraft.world.entity.SlotAccess;
//$$ import net.minecraft.world.entity.player.Player;
//$$ import net.minecraft.world.inventory.ClickAction;
//$$ import net.minecraft.world.inventory.Slot;
//$$ import net.minecraft.world.item.BundleItem;
//$$ import net.minecraft.world.item.ItemStack;
//$$ import org.spongepowered.asm.mixin.Mixin;
//$$ import org.spongepowered.asm.mixin.injection.At;
//$$ import org.spongepowered.asm.mixin.injection.Redirect;
//$$
//$$ /**
//$$  * Forge keeps clicks from filling stacked bundles, but its 26.1.2 and 26.2 builds ask the count of the clicking stack
//$$  * instead of the bundle's: more than one item can't be put in, and none taken out (26.3 asks the bundle again). Where
//$$  * a scaled bundle or scaled items are clicked, the bundle's count is asked, so the laws of 10.4 and 12.3 hold there;
//$$  * plain bundles are left as Forge has them (D491). Not required: a Forge build may drop the test.
//$$  */
//$$ @Mixin(BundleItem.class)
//$$ public abstract class MixinBundleItemCountForge {
//$$     @Redirect(method = "overrideOtherStackedOnMe", require = 0, at = @At(value = "INVOKE",
//$$             // loader patch
//$$             target = "Lnet/minecraft/world/item/ItemStack;getCount()I", ordinal = 0))
//$$     private int gb$bundleCount(ItemStack asked, ItemStack self, ItemStack other, Slot slot, ClickAction clickAction, Player player, SlotAccess carriedItem) {
//$$         return ItemScale.of(self) != 0 || ItemScale.of(other) != 0 ? self.getCount() : asked.getCount();
//$$     }
//$$ }
//#endif
