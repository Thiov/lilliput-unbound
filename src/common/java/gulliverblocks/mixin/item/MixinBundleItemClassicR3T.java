//#if MC < 1.20.5
//$$ package gulliverblocks.mixin.item;
//$$
//$$ import gulliverblocks.item.Boundary;
//$$ import gulliverblocks.item.Containers;
//$$ import net.minecraft.core.NonNullList;
//$$ import net.minecraft.world.entity.SlotAccess;
//$$ import net.minecraft.world.entity.player.Player;
//$$ import net.minecraft.world.inventory.ClickAction;
//$$ import net.minecraft.world.inventory.Slot;
//$$ import net.minecraft.world.inventory.tooltip.BundleTooltip;
//$$ import net.minecraft.world.inventory.tooltip.TooltipComponent;
//$$ import net.minecraft.world.item.BundleItem;
//$$ import net.minecraft.world.item.ItemStack;
//$$ import org.spongepowered.asm.mixin.Mixin;
//$$ import org.spongepowered.asm.mixin.injection.At;
//$$ import org.spongepowered.asm.mixin.injection.Inject;
//$$ import org.spongepowered.asm.mixin.injection.ModifyArg;
//$$ import org.spongepowered.asm.mixin.injection.ModifyVariable;
//$$ import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
//$$
//$$ import java.util.Optional;
//$$
//$$ /**
//$$  * The boundary of a bundle (10.4, 12.3, D156) before 1.20.5, where the bundle item keeps its contents in its NBT itself
//$$  * (D470): what goes in must be of the bundle's scale and is stored without the stamp, what comes out (by click, drop or
//$$  * tooltip) carries it. {@code MixinBundleItem} and {@code MixinBundleContentsMutable} on the newer versions.
//$$  */
//$$ @Mixin(BundleItem.class)
//$$ public abstract class MixinBundleItemClassicR3T {
//$$     /** An item of another scale isn't even taken out of its slot (the click is the bundle's all the same). */
//$$     @Inject(method = "overrideStackedOnOther", at = @At("HEAD"), cancellable = true)
//$$     private void gb$r3tOnOther(ItemStack self, Slot slot, ClickAction clickAction, Player player, CallbackInfoReturnable<Boolean> cir) {
//$$         Containers.bundleStart(self);
//$$         if (self.getCount() != 1 || clickAction != ClickAction.SECONDARY || Containers.bundleTakes(slot.getItem())) return;
//$$         Containers.bundleEnd();
//$$         cir.setReturnValue(true);
//$$     }
//$$
//$$     @Inject(method = "overrideStackedOnOther", at = @At("RETURN"))
//$$     private void gb$r3tOnOtherEnd(ItemStack self, Slot slot, ClickAction clickAction, Player player, CallbackInfoReturnable<Boolean> cir) {
//$$         Containers.bundleEnd();
//$$     }
//$$
//$$     @Inject(method = "overrideOtherStackedOnMe", at = @At("HEAD"))
//$$     private void gb$r3tOnMe(ItemStack self, ItemStack other, Slot slot, ClickAction clickAction, Player player, SlotAccess carriedItem,
//$$                             CallbackInfoReturnable<Boolean> cir) {
//$$         Containers.bundleStart(self);
//$$     }
//$$
//$$     @Inject(method = "overrideOtherStackedOnMe", at = @At("RETURN"))
//$$     private void gb$r3tOnMeEnd(ItemStack self, ItemStack other, Slot slot, ClickAction clickAction, Player player, SlotAccess carriedItem,
//$$                                CallbackInfoReturnable<Boolean> cir) {
//$$         Containers.bundleEnd();
//$$     }
//$$
//$$     @Inject(method = "add", at = @At("HEAD"), cancellable = true)
//$$     private static void gb$r3tIn(ItemStack bundle, ItemStack added, CallbackInfoReturnable<Integer> cir) {
//$$         if (!Containers.bundleTakes(added)) cir.setReturnValue(0);
//$$     }
//$$
//$$     /** The bundle stores a copy of what it is given: the copy is made of an unstamped stack. */
//$$     @ModifyVariable(method = "add", at = @At("HEAD"), argsOnly = true, ordinal = 1)
//$$     private static ItemStack gb$r3tStrip(ItemStack added) {
//$$         Integer k = Containers.bundleScale();
//$$         return k == null || k == 0 || added.isEmpty() ? added : Boundary.in(added);
//$$     }
//$$
//$$     @Inject(method = "removeOne", at = @At("RETURN"), cancellable = true)
//$$     private static void gb$r3tOut(ItemStack bundle, CallbackInfoReturnable<Optional<ItemStack>> cir) {
//$$         if (cir.getReturnValue().isPresent()) cir.setReturnValue(cir.getReturnValue().map(Containers::bundleOut));
//$$     }
//$$
//$$     @Inject(method = "dropContents", at = @At("HEAD"))
//$$     private static void gb$r3tDrop(ItemStack bundle, Player player, CallbackInfoReturnable<Boolean> cir) {
//$$         Containers.bundleStart(bundle);
//$$     }
//$$
//$$     @ModifyArg(method = "dropContents", at = @At(value = "INVOKE",
//$$             target = "Lnet/minecraft/world/entity/player/Player;drop(Lnet/minecraft/world/item/ItemStack;Z)Lnet/minecraft/world/entity/item/ItemEntity;"), index = 0)
//$$     private static ItemStack gb$r3tDropStamped(ItemStack stack) {
//$$         return Containers.bundleOut(stack);
//$$     }
//$$
//$$     @Inject(method = "dropContents", at = @At("RETURN"))
//$$     private static void gb$r3tDropEnd(ItemStack bundle, Player player, CallbackInfoReturnable<Boolean> cir) {
//$$         Containers.bundleEnd();
//$$     }
//$$
//$$     /** The tooltip shows the contents with the scale mark (D263). */
//$$     @Inject(method = "getTooltipImage", at = @At("RETURN"), cancellable = true)
//$$     private void gb$r5iScaledContents(ItemStack bundle, CallbackInfoReturnable<Optional<TooltipComponent>> cir) {
//$$         int k = gulliverblocks.api.ItemScale.of(bundle);
//$$         Optional<TooltipComponent> image = cir.getReturnValue();
//$$         if (k == 0 || image.isEmpty() || !(image.get() instanceof BundleTooltip tooltip)) return;
//$$         NonNullList<ItemStack> stamped = NonNullList.create();
//$$         for (ItemStack t : tooltip.getItems()) stamped.add(gulliverblocks.api.ItemScale.with(t.copy(), k));
//$$         cir.setReturnValue(Optional.of(new BundleTooltip(stamped, tooltip.getWeight())));
//$$     }
//$$ }
//#endif
