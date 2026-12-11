//#if MC < 26.2
//$$ package gulliverblocks.version;
//$$
//$$ import net.minecraft.core.registries.BuiltInRegistries;
//$$ import net.minecraft.resources.Identifier;
//$$ import net.minecraft.world.item.DyeColor;
//$$ import net.minecraft.world.item.Item;
//$$ import net.minecraft.world.level.block.Block;
//$$
//$$ /**
//$$  * 26.2's colour families ({@code Blocks.WOOL.pick(colour)}) before 26.2, where every colour is a block or item of
//$$  * its own ({@code minecraft:red_wool}): versions/26.1.2/remap.txt turns the family calls into these (D412).
//$$  */
//$$ public final class Dyed {
//$$     private Dyed() {}
//$$
//$$     private static Block block(DyeColor color, String suffix) {
//$$         return BuiltInRegistries.BLOCK.getValue(Identifier.withDefaultNamespace(color.getName() + "_" + suffix));
//$$     }
//$$
//$$     private static Item item(DyeColor color, String suffix) {
//$$         return BuiltInRegistries.ITEM.getValue(Identifier.withDefaultNamespace(color.getName() + "_" + suffix));
//$$     }
//$$
//$$     public static Block wool(DyeColor color) {
//$$         return block(color, "wool");
//$$     }
//$$
//$$     public static Block stainedGlass(DyeColor color) {
//$$         return block(color, "stained_glass");
//$$     }
//$$
//$$     public static Block bed(DyeColor color) {
//$$         return block(color, "bed");
//$$     }
//$$
//$$     public static Item banner(DyeColor color) {
//$$         return item(color, "banner");
//$$     }
//$$
//$$     public static Item dye(DyeColor color) {
//$$         return item(color, "dye");
//$$     }
//$$ }
//#endif
