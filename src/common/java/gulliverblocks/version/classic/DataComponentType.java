//#if MC < 1.20.5
//$$ package gulliverblocks.version.classic;
//$$
//$$ import com.mojang.serialization.Codec;
//$$ import net.minecraft.nbt.CompoundTag;
//$$ import net.minecraft.nbt.NbtOps;
//$$ import net.minecraft.nbt.Tag;
//$$ import net.minecraft.resources.Identifier;
//$$ import net.minecraft.world.item.ItemStack;
//$$ import org.jspecify.annotations.Nullable;
//$$
//$$ /**
//$$  * An item component before 1.20.5 (D470): a typed key into the stack's NBT tag. The remap turns
//$$  * {@code stack.get(GBComponents.SCALE)} (and set, has, remove) into {@code GBComponents.SCALE.get(stack)}, so the callers
//$$  * are the newer versions' lines. A key of ours is stored under its id ("lilliput_unbound:scale") through its codec; the
//$$  * vanilla ones the self-tests use ({@link DataComponents}) read and write vanilla's own tags.
//$$  */
//$$ public class DataComponentType<T> {
//$$     private final @Nullable Codec<T> codec;
//$$     private @Nullable String key;
//$$
//$$     protected DataComponentType(@Nullable Codec<T> codec) {
//$$         this.codec = codec;
//$$     }
//$$
//$$     /** The id it is stored under (the loaders register components by id on the newer versions). */
//$$     public void id(Identifier id) {
//$$         key = id.toString();
//$$     }
//$$
//$$     public @Nullable T get(ItemStack stack) {
//$$         CompoundTag tag = stack.isEmpty() ? null : stack.getTag();
//$$         Tag value = tag == null || key == null ? null : tag.get(key);
//$$         return value == null ? null : codec.parse(NbtOps.INSTANCE, value).result().orElse(null);
//$$     }
//$$
//$$     public void set(ItemStack stack, T value) {
//$$         if (stack.isEmpty() || key == null) return;
//$$         codec.encodeStart(NbtOps.INSTANCE, value).result().ifPresent(t -> stack.getOrCreateTag().put(key, t));
//$$     }
//$$
//$$     public boolean has(ItemStack stack) {
//$$         return get(stack) != null;
//$$     }
//$$
//$$     public void remove(ItemStack stack) {
//$$         if (!stack.isEmpty() && key != null) stack.removeTagKey(key);
//$$     }
//$$
//$$     public static <T> Builder<T> builder() {
//$$         return new Builder<>();
//$$     }
//$$
//$$     public static final class Builder<T> {
//$$         private @Nullable Codec<T> codec;
//$$
//$$         public Builder<T> persistent(Codec<T> codec) {
//$$             this.codec = codec;
//$$             return this;
//$$         }
//$$
//$$         /** Stacks travel with their whole tag: nothing to say about the network. */
//$$         public Builder<T> networkSynchronized() {
//$$             return this;
//$$         }
//$$
//$$         public DataComponentType<T> build() {
//$$             return new DataComponentType<>(codec);
//$$         }
//$$     }
//$$ }
//#endif
