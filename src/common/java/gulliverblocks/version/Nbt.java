//#if MC < 1.21.2
//$$ package gulliverblocks.version;
//$$
//$$ import net.minecraft.nbt.CompoundTag;
//$$ import net.minecraft.nbt.ListTag;
//$$ import net.minecraft.nbt.Tag;
//$$ import org.jspecify.annotations.Nullable;
//$$
//$$ /**
//$$  * 1.21.5's compound tag readers with defaults before 1.21.2 (the remap points {@code tag.getIntOr(..)} and the
//$$  * like here): the old getters answer 0, "" or an empty tag for a missing key, these answer the caller's default.
//$$  */
//$$ public final class Nbt {
//$$     private Nbt() {}
//$$
//$$     public static int intOr(CompoundTag tag, String key, int fallback) {
//$$         return tag.contains(key, Tag.TAG_ANY_NUMERIC) ? tag.getInt(key) : fallback;
//$$     }
//$$
//$$     public static byte byteOr(CompoundTag tag, String key, byte fallback) {
//$$         return tag.contains(key, Tag.TAG_ANY_NUMERIC) ? tag.getByte(key) : fallback;
//$$     }
//$$
//$$     public static String stringOr(CompoundTag tag, String key, String fallback) {
//$$         return tag.contains(key, Tag.TAG_STRING) ? tag.getString(key) : fallback;
//$$     }
//$$
//$$     public static CompoundTag compoundOrEmpty(CompoundTag tag, String key) {
//$$         return tag.getCompound(key);
//$$     }
//$$
//$$     public static CompoundTag compoundOrEmpty(ListTag list, int i) {
//$$         return list.getCompound(i);
//$$     }
//$$
//$$     public static @Nullable CompoundTag compoundOrNull(CompoundTag tag, String key) {
//$$         return tag.contains(key, Tag.TAG_COMPOUND) ? tag.getCompound(key) : null;
//$$     }
//$$
//$$     public static int @Nullable [] intArrayOrNull(CompoundTag tag, String key) {
//$$         return tag.contains(key, Tag.TAG_INT_ARRAY) ? tag.getIntArray(key) : null;
//$$     }
//$$
//$$     /** A list of compounds (every list these callers read holds compounds). */
//$$     public static ListTag listOrEmpty(CompoundTag tag, String key) {
//$$         return tag.getList(key, Tag.TAG_COMPOUND);
//$$     }
//$$ }
//#endif
