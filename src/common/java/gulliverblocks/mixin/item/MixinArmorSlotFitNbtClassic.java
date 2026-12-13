//#if MC < 1.20.5
//$$ package gulliverblocks.mixin.item;
//$$
//$$ import gulliverblocks.item.ItemLaws;
//$$ import net.minecraft.world.entity.EquipmentSlot;
//$$ import net.minecraft.world.entity.player.Inventory;
//$$ import net.minecraft.world.inventory.Slot;
//$$ import net.minecraft.world.item.ItemStack;
//$$ import org.spongepowered.asm.mixin.Mixin;
//$$ import org.spongepowered.asm.mixin.injection.At;
//$$ import org.spongepowered.asm.mixin.injection.Inject;
//$$ import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
//$$
//$$ /** {@code MixinArmorSlotFitClassic} before 1.20.5, where the inventory's four armor slots are an anonymous class (D313). */
//$$ @Mixin(targets = "net.minecraft.world.inventory.InventoryMenu$1")
//$$ public abstract class MixinArmorSlotFitNbtClassic {
//$$     @Inject(method = "mayPlace", at = @At("HEAD"), cancellable = true)
//$$     private void gb$fits(ItemStack stack, CallbackInfoReturnable<Boolean> cir) {
//$$         Slot self = (Slot) (Object) this;
//$$         if (!(self.container instanceof Inventory inventory)) return;
//$$         // inventory slots 36..39 are feet, legs, chest, head
//$$         EquipmentSlot slot = EquipmentSlot.byTypeAndIndex(EquipmentSlot.Type.ARMOR, self.getContainerSlot() - Inventory.INVENTORY_SIZE);
//$$         if (!ItemLaws.mayEquip(inventory.player, stack, slot)) cir.setReturnValue(false);
//$$     }
//$$ }
//#endif
