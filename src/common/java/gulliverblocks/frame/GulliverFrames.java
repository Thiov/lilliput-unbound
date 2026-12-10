package gulliverblocks.frame;

import gulliverblocks.GulliverBlocks;
import gulliverblocks.platform.Services;
import net.minecraft.world.entity.Entity;

import java.lang.reflect.Method;
import java.lang.reflect.Proxy;

/**
 * Installs the frame provider into Gulliver (DESIGN.md 16.1, Gulliver >= 1.4):
 * {@code gulliver.api.ScaleFrame.setProvider(Provider)} with
 * {@code float Provider.frameScale(Entity)}. Gulliver's movement rules then
 * read the residual size inside a frame. Absent (Gulliver missing or older):
 * nothing happens, and Gulliver bodies don't get frames (D48): Gulliver's
 * own movement scaling would apply on top of the frame.
 */
public final class GulliverFrames {
    private static boolean installed;

    private GulliverFrames() {}

    /** Whether Gulliver reads residual sizes inside frames (D48): only then do Gulliver bodies get frames. */
    public static boolean installed() {
        return installed;
    }

    public static void install() {
        if (!Services.platform().isModLoaded("gulliver")) return;
        try {
            Class<?> api = Class.forName("gulliver.api.ScaleFrame");
            Class<?> provider = Class.forName("gulliver.api.ScaleFrame$Provider");
            Method set = api.getMethod("setProvider", provider);
            Object p = Proxy.newProxyInstance(provider.getClassLoader(), new Class<?>[]{provider}, (proxy, m, args) -> {
                if (m.getName().equals("frameScale") && args != null && args.length == 1 && args[0] instanceof Entity e) return frameScale(e);
                if (m.getName().equals("hashCode")) return System.identityHashCode(proxy);
                if (m.getName().equals("equals")) return proxy == args[0];
                if (m.getName().equals("toString")) return "GulliverBlocksScaleFrame";
                return null;
            });
            set.invoke(null, p);
            installed = true;
            GulliverBlocks.LOGGER.info("Gulliver Blocks: Scale Frame provider installed into Gulliver");
        } catch (ReflectiveOperationException | LinkageError e) {
            GulliverBlocks.LOGGER.info("Gulliver Blocks: Gulliver has no ScaleFrame API (needs 1.4); its movement rules see full sizes");
        }
        installItemScale();
    }

    /**
     * Gulliver's item sizes (D301): each stack's scale, so that paper glides only while it is bigger than its
     * holder (a 1/8 sheet in a 1/8 hand is no glider). Older Gulliver has no such API: every item is normal there.
     */
    private static void installItemScale() {
        try {
            Class<?> api = Class.forName("gulliver.api.ItemScale");
            Class<?> provider = Class.forName("gulliver.api.ItemScale$Provider");
            Method set = api.getMethod("setProvider", provider);
            Object p = Proxy.newProxyInstance(provider.getClassLoader(), new Class<?>[]{provider}, (proxy, m, args) -> {
                if (m.getName().equals("size") && args != null && args.length == 1 && args[0] instanceof net.minecraft.world.item.ItemStack s)
                    return Math.scalb(1.0F, gulliverblocks.api.ItemScale.of(s));
                if (m.getName().equals("hashCode")) return System.identityHashCode(proxy);
                if (m.getName().equals("equals")) return proxy == args[0];
                if (m.getName().equals("toString")) return "GulliverBlocksItemScale";
                return null;
            });
            set.invoke(null, p);
            GulliverBlocks.LOGGER.info("Gulliver Blocks: item scales installed into Gulliver");
        } catch (ReflectiveOperationException | LinkageError e) {
            GulliverBlocks.LOGGER.info("Gulliver Blocks: Gulliver has no ItemScale API; paper glides at any scale");
        }
    }

    /**
     * 2^k while the body's frame is active, else 1. That is for a body whose
     * size is Gulliver's. A body sized by Gulliver Blocks itself (a self-test
     * size, matter of a lattice: {@code Bodies.size} is not Gulliver's size)
     * is framed for a size Gulliver doesn't know: for it the answer is
     * Gulliver's own share, 2^k * external / size, so that Gulliver's residual
     * size stays size / 2^k as Gulliver Blocks sees it (D231).
     */
    public static float frameScale(Entity e) {
        ScaleFrame.State s = ScaleFrame.activeFrame(e);
        if (s == null) return 1.0F;
        double external = gulliverblocks.api.Bodies.external(e), size = gulliverblocks.api.Bodies.size(e);
        double scale = Math.scalb(1.0D, s.lattice());
        return (float) (external == size ? scale : scale * external / size);
    }
}
