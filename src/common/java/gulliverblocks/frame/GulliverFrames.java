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
 * nothing happens; frames still work, Gulliver's own movement scaling would
 * then apply on top of the frame (docs/status/P3.md, contract).
 */
public final class GulliverFrames {
    private GulliverFrames() {}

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
            GulliverBlocks.LOGGER.info("Gulliver Blocks: Scale Frame provider installed into Gulliver");
        } catch (ReflectiveOperationException | LinkageError e) {
            GulliverBlocks.LOGGER.info("Gulliver Blocks: Gulliver has no ScaleFrame API (needs 1.4); its movement rules see full sizes");
        }
    }

    /** 2^k while the body's frame is active, else 1. */
    public static float frameScale(Entity e) {
        ScaleFrame.State s = ScaleFrame.activeFrame(e);
        return s == null ? 1.0F : (float) Math.scalb(1.0D, s.lattice());
    }
}
