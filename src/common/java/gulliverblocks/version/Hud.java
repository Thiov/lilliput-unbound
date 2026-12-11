//#if MC < 26.2
//$$ package gulliverblocks.version;
//$$
//$$ import net.minecraft.client.Minecraft;
//$$
//$$ /** 26.2's {@code Gui.hud} hiding before 26.2, where F1 sets {@code Options.hideGui} (versions/26.1.2/remap.txt, D412). */
//$$ public final class Hud {
//$$     private Hud() {}
//$$
//$$     public static boolean hidden() {
//$$         return Minecraft.getInstance().options.hideGui;
//$$     }
//$$
//$$     public static void toggle() {
//$$         Minecraft.getInstance().options.hideGui = !Minecraft.getInstance().options.hideGui;
//$$     }
//$$ }
//#endif
