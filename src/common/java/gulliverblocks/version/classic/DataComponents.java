//#if MC < 1.20.5
//$$ package gulliverblocks.version.classic;
//$$
//$$ import net.minecraft.core.GlobalPos;
//$$ import net.minecraft.core.NonNullList;
//$$ import net.minecraft.nbt.CompoundTag;
//$$ import net.minecraft.nbt.ListTag;
//$$ import net.minecraft.nbt.Tag;
//$$ import net.minecraft.network.chat.Component;
//$$ import net.minecraft.world.ContainerHelper;
//$$ import net.minecraft.world.item.BlockItem;
//$$ import net.minecraft.world.item.CompassItem;
//$$ import net.minecraft.world.item.ItemStack;
//$$ import net.minecraft.world.item.alchemy.PotionUtils;
//$$ import net.minecraft.world.level.block.entity.BlockEntityType;
//$$ import org.jspecify.annotations.Nullable;
//$$
//$$ import java.util.ArrayList;
//$$ import java.util.List;
//$$ import java.util.function.BiConsumer;
//$$ import java.util.function.Function;
//$$
//$$ /** Vanilla's item components Lilliput's checks use, before 1.20.5 (D470): views of vanilla's own item tags. */
//$$ public final class DataComponents {
//$$     private DataComponents() {}
//$$
//$$     private static <T> DataComponentType<T> of(Function<ItemStack, @Nullable T> get, BiConsumer<ItemStack, T> set) {
//$$         return new DataComponentType<T>(null) {
//$$             @Override
//$$             public @Nullable T get(ItemStack stack) {
//$$                 return stack.isEmpty() ? null : get.apply(stack);
//$$             }
//$$
//$$             @Override
//$$             public void set(ItemStack stack, T value) {
//$$                 set.accept(stack, value);
//$$             }
//$$
//$$             @Override
//$$             public void remove(ItemStack stack) {
//$$                 throw new UnsupportedOperationException();
//$$             }
//$$         };
//$$     }
//$$
//$$     public static final DataComponentType<Component> CUSTOM_NAME = of(s -> s.hasCustomHoverName() ? s.getHoverName() : null, ItemStack::setHoverName);
//$$
//$$     public static final DataComponentType<BundleContents> BUNDLE_CONTENTS = of(s -> {
//$$         List<ItemStack> items = new ArrayList<>();
//$$         CompoundTag tag = s.getTag();
//$$         if (tag != null) tag.getList("Items", Tag.TAG_COMPOUND).forEach(t -> items.add(ItemStack.of((CompoundTag) t)));
//$$         return new BundleContents(items);
//$$     }, (s, c) -> {
//$$         ListTag list = new ListTag();
//$$         for (ItemStack i : c.items()) list.add(i.save(new CompoundTag()));
//$$         s.getOrCreateTag().put("Items", list);
//$$     });
//$$
//$$     public static final DataComponentType<PotionContents> POTION_CONTENTS = of(s -> new PotionContents(PotionUtils.getPotion(s)),
//$$             (s, c) -> PotionUtils.setPotion(s, c.potion()));
//$$
//$$     /** A shulker box item's contents (its block entity data). */
//$$     public static final DataComponentType<ItemContainerContents> CONTAINER = of(s -> {
//$$         CompoundTag data = BlockItem.getBlockEntityData(s);
//$$         if (data == null || !data.contains("Items", Tag.TAG_LIST)) return null;
//$$         NonNullList<ItemStack> items = NonNullList.withSize(27, ItemStack.EMPTY);
//$$         ContainerHelper.loadAllItems(data, items);
//$$         return new ItemContainerContents(items);
//$$     }, (s, c) -> {
//$$         NonNullList<ItemStack> items = NonNullList.withSize(27, ItemStack.EMPTY);
//$$         for (int i = 0; i < c.items().size(); i++) items.set(i, c.items().get(i));
//$$         CompoundTag data = new CompoundTag();
//$$         ContainerHelper.saveAllItems(data, items);
//$$         BlockItem.setBlockEntityData(s, BlockEntityType.SHULKER_BOX, data);
//$$     });
//$$
//$$     public static final DataComponentType<ListTag> BANNER_PATTERNS = of(s -> {
//$$         CompoundTag data = BlockItem.getBlockEntityData(s);
//$$         return data == null || !data.contains("Patterns", Tag.TAG_LIST) ? null : data.getList("Patterns", Tag.TAG_COMPOUND);
//$$     }, (s, t) -> s.getOrCreateTagElement("BlockEntityTag").put("Patterns", t));
//$$
//$$     public static final DataComponentType<LodestoneTracker> LODESTONE_TRACKER = of(s -> {
//$$         if (!CompassItem.isLodestoneCompass(s)) return null;
//$$         GlobalPos target = CompassItem.getLodestonePosition(s.getTag());
//$$         return new LodestoneTracker(s, java.util.Optional.ofNullable(target));
//$$     }, (s, t) -> {
//$$         throw new UnsupportedOperationException();
//$$     });
//$$ }
//#endif
