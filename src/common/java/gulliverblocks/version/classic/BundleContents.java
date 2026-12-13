//#if MC < 1.20.5
//$$ package gulliverblocks.version.classic;
//$$
//$$ import net.minecraft.world.item.ItemStack;
//$$
//$$ import java.util.List;
//$$ import java.util.stream.Stream;
//$$
//$$ /** A bundle's contents before 1.20.5 (its "Items" tag, read and written by {@link DataComponents#BUNDLE_CONTENTS}). */
//$$ public record BundleContents(List<ItemStack> items) {
//$$     public Stream<ItemStack> itemCopyStream() {
//$$         return items.stream().map(ItemStack::copy);
//$$     }
//$$ }
//#endif
