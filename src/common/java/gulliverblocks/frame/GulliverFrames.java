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
                if (m.getName().equals("frameScale") && m.getReturnType() == float.class)
                    return args != null && args.length == 1 && args[0] instanceof Entity e ? frameScale(e) : 1.0F;
                return fallback(proxy, m, args, "GulliverBlocksScaleFrame");
            });
            set.invoke(null, p);
            installed = true;
            GulliverBlocks.LOGGER.info("Lilliput Unbound: Scale Frame provider installed into Gulliver");
        } catch (ReflectiveOperationException | LinkageError e) {
            GulliverBlocks.LOGGER.info("Lilliput Unbound: Gulliver has no ScaleFrame API (needs 1.7.0); its movement rules see full sizes");
        }
        installItemScale();
        installHolding();
    }

    /**
     * What a provider proxy answers for a method it doesn't implement itself: Object's own methods (identity
     * equality, identity hash, a name), an interface default method's own body, else Java's default value
     * (false, 0, null for objects only), so a newer API never gets a null for a primitive.
     */
    private static Object fallback(Object proxy, Method m, Object[] args, String name) throws Throwable {
        int n = args == null ? 0 : args.length;
        switch (m.getName()) {
            case "hashCode" -> {
                if (n == 0) return System.identityHashCode(proxy);
            }
            case "equals" -> {
                if (n == 1) return proxy == args[0];
            }
            case "toString" -> {
                if (n == 0) return name;
            }
            default -> {
            }
        }
        if (m.isDefault()) return java.lang.reflect.InvocationHandler.invokeDefault(proxy, m, args);
        Class<?> t = m.getReturnType();
        if (!t.isPrimitive() || t == void.class) return null;
        if (t == boolean.class) return Boolean.FALSE;
        if (t == char.class) return (char) 0;
        if (t == byte.class) return (byte) 0;
        if (t == short.class) return (short) 0;
        if (t == int.class) return 0;
        if (t == long.class) return 0L;
        if (t == float.class) return 0.0F;
        return 0.0D;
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
                if (m.getName().equals("size") && m.getReturnType() == float.class)
                    return args != null && args.length == 1 && args[0] instanceof net.minecraft.world.item.ItemStack s
                            ? Math.scalb(1.0F, gulliverblocks.api.ItemScale.of(s)) : 1.0F;
                return fallback(proxy, m, args, "GulliverBlocksItemScale");
            });
            set.invoke(null, p);
            GulliverBlocks.LOGGER.info("Lilliput Unbound: item scales installed into Gulliver");
        } catch (ReflectiveOperationException | LinkageError e) {
            GulliverBlocks.LOGGER.info("Lilliput Unbound: Gulliver has no ItemScale API; paper glides at any scale");
        }
    }

    private static @org.jspecify.annotations.Nullable Object holding;

    /** The provider installed as Gulliver's {@code ItemScale.Holding} (D312), or null (Gulliver without it, or none). */
    public static @org.jspecify.annotations.Nullable Object holding() {
        return holding;
    }

    /**
     * Gulliver's holding question (D312, owner, play-test 6): can this body hold this stack? Gulliver's tiny tools
     * (the paper glider, the lily-pad raft and umbrella, the climbing rope, pointy items) then do nothing with an
     * item more than 8 times their holder's size (D310, D311). Gulliver without {@code ItemScale.Holding}
     * (157e76c and older): skipped, and an item it can't hold still works for Gulliver's own rules there.
     */
    private static void installHolding() {
        try {
            Class<?> api = Class.forName("gulliver.api.ItemScale");
            Class<?> type = Class.forName("gulliver.api.ItemScale$Holding");
            Method set = api.getMethod("setHolding", type);
            Object h = Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, (proxy, m, args) -> {
                if (m.getName().equals("canHold") && m.getReturnType() == boolean.class && args != null && args.length == 2) {
                    if (args[0] instanceof net.minecraft.world.entity.LivingEntity holder && args[1] instanceof net.minecraft.world.item.ItemStack stack)
                        return gulliverblocks.item.ItemLaws.canHold(holder, stack);
                    return Boolean.TRUE; // not a body and a stack: Gulliver's own answer, every item held
                }
                return fallback(proxy, m, args, "GulliverBlocksHolding");
            });
            set.invoke(null, h);
            holding = h;
            GulliverBlocks.LOGGER.info("Lilliput Unbound: the holding law installed into Gulliver (items up to 8x their holder)");
        } catch (ReflectiveOperationException | LinkageError e) {
            GulliverBlocks.LOGGER.info("Lilliput Unbound: Gulliver has no ItemScale.Holding API; its tiny tools work with items of any size");
        }
    }

    /**
     * 2^k while the body's frame is active, else 1. That is for a body whose
     * size is Gulliver's. A body sized by Lilliput Unbound itself (a self-test
     * size, matter of a lattice: {@code Bodies.size} is not Gulliver's size)
     * is framed for a size Gulliver doesn't know: for it the answer is
     * Gulliver's own share, 2^k * external / size, so that Gulliver's residual
     * size stays size / 2^k as Lilliput Unbound sees it (D231).
     */
    public static float frameScale(Entity e) {
        ScaleFrame.State s = ScaleFrame.activeFrame(e);
        if (s == null) return 1.0F;
        double external = gulliverblocks.api.Bodies.external(e), size = gulliverblocks.api.Bodies.size(e);
        double scale = Math.scalb(1.0D, s.lattice());
        return (float) (external == size ? scale : scale * external / size);
    }
}
