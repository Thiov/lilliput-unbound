//#if MC < 1.21.2
//$$ package gulliverblocks.version;
//$$
//$$ import com.mojang.blaze3d.pipeline.RenderTarget;
//$$ import com.mojang.blaze3d.platform.NativeImage;
//$$ import net.minecraft.client.Screenshot;
//$$
//$$ import java.util.function.Consumer;
//$$
//$$ /** Screenshots before 1.21.2 (the client checks' pictures): taken at once, and read as ARGB like the newer getPixel. */
//$$ public final class Screens {
//$$     private Screens() {}
//$$
//$$     /** 1.21.2's asynchronous Screenshot.takeScreenshot(target, consumer): here the picture is read straight away. */
//$$     public static void take(RenderTarget target, Consumer<NativeImage> out) {
//$$         java.util.function.Function<RenderTarget, NativeImage> shot = Screenshot::takeScreenshot;
//$$         out.accept(shot.apply(target));
//$$     }
//$$
//$$     /** A pixel as ARGB (1.21.1's image answers ABGR). */
//$$     public static int argb(NativeImage image, int x, int y) {
//$$         int abgr = image.getPixelRGBA(x, y);
//$$         return (abgr & 0xFF00FF00) | (abgr & 0xFF) << 16 | (abgr >> 16 & 0xFF);
//$$     }
//$$ }
//#endif
