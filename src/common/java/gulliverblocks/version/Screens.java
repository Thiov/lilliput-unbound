//#if MC < 1.21.2
//$$ package gulliverblocks.version;
//$$
//$$ import com.mojang.blaze3d.pipeline.RenderTarget;
//$$ import com.mojang.blaze3d.platform.NativeImage;
//$$ import net.minecraft.client.GraphicsStatus;
//$$ import net.minecraft.client.Minecraft;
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
//$$
//$$     /**
//$$      * The client checks' "improved transparency" (1.21.2+'s option; here the fabulous graphics mode). The option's own
//$$      * callback skips the level renderer's reload when the GPU is on vanilla's warning list, and the translucent target
//$$      * is then missing: the reload is made here when the target doesn't match the mode.
//$$      */
//$$     public static void transparency(Minecraft mc, boolean on) {
//$$         GraphicsStatus want = on ? GraphicsStatus.FABULOUS : GraphicsStatus.FANCY;
//$$         if (mc.options.graphicsMode().get() == want) return;
//$$         mc.options.graphicsMode().set(want);
//$$         if (Minecraft.useShaderTransparency() != (mc.levelRenderer.getTranslucentTarget() != null)) mc.levelRenderer.allChanged();
//$$     }
//$$ }
//#endif
