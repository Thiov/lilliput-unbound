//#if MC < 1.20.5
//$$ package gulliverblocks.version.classic;
//$$
//$$ import net.minecraft.world.item.ItemStack;
//$$
//$$ import java.util.List;
//$$ import java.util.stream.Stream;
//$$
//$$ /** A shulker box item's contents before 1.20.5 (its block entity data, {@link DataComponents#CONTAINER}). */
//$$ public record ItemContainerContents(List<ItemStack> items) {
//$$     public static ItemContainerContents fromItems(List<ItemStack> items) {
//$$         return new ItemContainerContents(items);
//$$     }
//$$
//$$     public Stream<ItemStack> nonEmptyStream() {
//$$         return items.stream().filter(i -> !i.isEmpty()).map(ItemStack::copy);
//$$     }
//$$ }
//#endif
