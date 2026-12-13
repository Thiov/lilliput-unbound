//#if MC < 1.20.5
//$$ package gulliverblocks.version.classic;
//$$
//$$ import net.minecraft.core.NonNullList;
//$$ import net.minecraft.world.inventory.TransientCraftingContainer;
//$$ import net.minecraft.world.item.ItemStack;
//$$
//$$ import java.util.List;
//$$
//$$ /** Crafting ingredients without a menu, for recipe lookups before 1.21 (recipes read containers). */
//$$ public final class CraftingInput extends TransientCraftingContainer {
//$$     private CraftingInput(int width, int height, NonNullList<ItemStack> items) {
//$$         super(null, width, height, items);
//$$     }
//$$
//$$     public static CraftingInput of(int width, int height, List<ItemStack> items) {
//$$         NonNullList<ItemStack> list = NonNullList.withSize(width * height, ItemStack.EMPTY);
//$$         for (int i = 0; i < items.size(); i++) list.set(i, items.get(i));
//$$         return new CraftingInput(width, height, list);
//$$     }
//$$
//$$     @Override
//$$     public void setItem(int slot, ItemStack stack) {
//$$         getItems().set(slot, stack);
//$$     }
//$$
//$$     @Override
//$$     public ItemStack removeItem(int slot, int count) {
//$$         return net.minecraft.world.ContainerHelper.removeItem(getItems(), slot, count);
//$$     }
//$$ }
//#endif
