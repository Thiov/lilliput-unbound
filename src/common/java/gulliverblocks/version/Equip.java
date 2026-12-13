//#if MC < 1.21.2
//$$ package gulliverblocks.version;
//$$
//$$ import gulliverblocks.item.ItemLaws;
//$$ import net.minecraft.world.entity.EquipmentSlot;
//$$ import net.minecraft.world.entity.LivingEntity;
//$$ import net.minecraft.world.item.ItemStack;
//$$
//$$ /**
//$$  * 1.21.2's LivingEntity.isEquippableInSlot before 1.21.2 (the self-tests ask it; the remap points their calls here):
//$$  * the item's own slot (its Equipable's) and Lilliput's fit rule (D313). Saddles have no equipment slot before 1.21.5:
//$$  * {@link #SADDLE} stands for theirs, and a saddle fits a body by the wearable rule.
//$$  */
//$$ public final class Equip {
//#if MC < 1.20.5
//$$     /** Stand-in for 1.20.5's body armor slot (horse armor has none before it). */
//$$     public static final EquipmentSlot BODY = EquipmentSlot.CHEST;
//#endif
//$$     /** Stand-in for 1.21.5's saddle slot (a saddle is not equipment before it). */
//$$     public static final EquipmentSlot SADDLE = EquipmentSlot.BODY;
//$$
//$$     private Equip() {}
//$$
//$$     public static boolean isEquippableInSlot(LivingEntity body, ItemStack stack, EquipmentSlot slot) {
//$$         if (!ItemLaws.mayEquip(body, stack, slot)) return false;
//$$         if (stack.is(net.minecraft.world.item.Items.SADDLE)) return slot == SADDLE;
//#if MC < 1.20.5
//$$         if (stack.getItem() instanceof net.minecraft.world.item.HorseArmorItem) return slot == BODY;
//$$         if (net.minecraft.world.entity.Mob.getEquipmentSlotForItem(stack) != slot) return false;
//$$         return true;
//#else
//$$         return body.getEquipmentSlotForItem(stack) == slot;
//#endif
//$$     }
//$$ }
//#endif
