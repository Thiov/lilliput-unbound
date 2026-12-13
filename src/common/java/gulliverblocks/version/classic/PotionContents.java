//#if MC < 1.20.5
//$$ package gulliverblocks.version.classic;
//$$
//$$ import net.minecraft.world.item.Item;
//$$ import net.minecraft.world.item.ItemStack;
//$$ import net.minecraft.world.item.alchemy.Potion;
//$$ import net.minecraft.world.item.alchemy.PotionUtils;
//$$
//$$ /** A potion item's potion before 1.20.5 (its "Potion" tag). */
//$$ public record PotionContents(Potion potion) {
//$$     public static ItemStack createItemStack(Item item, Potion potion) {
//$$         return PotionUtils.setPotion(new ItemStack(item), potion);
//$$     }
//$$ }
//#endif
