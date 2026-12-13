package gulliverblocks.api;

import gulliverblocks.GBConfig;
import gulliverblocks.platform.Services;
import net.minecraft.world.entity.Entity;

import java.lang.reflect.Method;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * Body sizes as Lilliput Unbound sees them (DESIGN.md 7.2, 16): Gulliver's
 * continuous size when Gulliver is installed, else 1. Self-tests can give a
 * body a size without Gulliver ({@link #setTestSize}); P3's frame and P6's
 * item laws read sizes only through here.
 */
public final class Bodies {
    /** Sizes of self-test bodies. World generation asks for sizes on its own threads (entities born with a chunk): locked, and not asked before a test gave one. */
    private static final Map<Entity, Double> TEST = java.util.Collections.synchronizedMap(new WeakHashMap<>());
    private static volatile boolean tested;
    private static Method gulliverSize;
    private static boolean looked;

    private Bodies() {}

    public static double size(Entity e) {
        Double t = tested ? TEST.get(e) : null;
        if (t != null) return t;
        // matter: a non-living body exported from lattice k, an item entity of scale k (P3 gaps, D110)
        int matter = gulliverblocks.frame.Matter.lattice(e);
        if (matter != 0) return Math.scalb(1.0D, matter);
        return external(e);
    }

    /** The size Gulliver gives a body (1 without Gulliver): what its dimensions are already scaled by. */
    public static double external(Entity e) {
        Method m = gulliver();
        if (m != null && m.getDeclaringClass().isInstance(e)) {
            try {
                return ((Number) m.invoke(e)).doubleValue();
            } catch (ReflectiveOperationException ignored) {
            }
        }
        return 1.0D;
    }

    /** The lattice whose frame a body of this size moves in: round(log2 size), clamped to the enabled lattices. */
    public static int latticeFor(double size) {
        int k = (int) Math.round(Math.log(size) / Math.log(2.0D));
        return Math.max(GBConfig.INSTANCE.minLattice, Math.min(GBConfig.INSTANCE.maxLattice, k));
    }

    /** The self-test size of a body, or null (only bodies given one by {@link #setTestSize}). */
    public static Double testSize(Entity e) {
        return tested ? TEST.get(e) : null;
    }

    /** Self-test hook: a size for this body, independent of Gulliver (null clears it). */
    public static void setTestSize(Entity e, Double size) {
        if (size == null) TEST.remove(e);
        else {
            tested = true;
            TEST.put(e, size);
        }
    }

    private static Method gulliver() {
        if (looked) return gulliverSize;
        looked = true;
        if (!Services.platform().isModLoaded("gulliver")) return null;
        try {
            gulliverSize = Class.forName("gulliver.api.IResizeableEntity").getMethod("getSizeMultiplier");
        } catch (ReflectiveOperationException e) {
            gulliverSize = null;
        }
        return gulliverSize;
    }

    private static Method halve, grow;
    private static boolean lookedStep;

    /** Whether Gulliver can resize bodies here (the wand's Shrink/Grow Me and mob resizing, D303). */
    public static boolean canResize() {
        step(true);
        return halve != null;
    }

    private static @org.jspecify.annotations.Nullable Method destSize;
    private static boolean lookedDest;

    /** The size Gulliver is taking the body to (its animated resize's destination); its size without Gulliver. */
    public static double destSize(Entity e) {
        if (!lookedDest) {
            lookedDest = true;
            try {
                destSize = Class.forName("gulliver.access.IGulliverEntityInternal").getMethod("gulliver$getEffectiveDestSize");
            } catch (ReflectiveOperationException | LinkageError ex) {
                destSize = null;
            }
        }
        Method m = destSize;
        if (m != null && m.getDeclaringClass().isInstance(e)) {
            try {
                float f = (Float) m.invoke(e);
                if (f > 0.0F && Float.isFinite(f)) return f;
            } catch (ReflectiveOperationException | RuntimeException ignored) {
                // fall back to the live size
            }
        }
        return size(e);
    }

    private static @org.jspecify.annotations.Nullable Method holding, anyCarry;
    private static boolean lookedCarry;

    /** Whether Gulliver carries this body (in a hand or on a shoulder) or it carries something; false without Gulliver. */
    public static boolean inCarry(Entity e) {
        if (!lookedCarry) {
            lookedCarry = true;
            try {
                Class<?> c = Class.forName("gulliver.access.IGulliverShoulderInternal");
                holding = c.getMethod("gulliver$getHoldingEntity");
                anyCarry = c.getMethod("gulliver$hasAnyCarry");
            } catch (ReflectiveOperationException | LinkageError ex) {
                holding = null;
                anyCarry = null;
            }
        }
        Method h = holding, a = anyCarry;
        if (h == null || a == null || !h.getDeclaringClass().isInstance(e)) return false;
        try {
            return h.invoke(e) != null || Boolean.TRUE.equals(a.invoke(e));
        } catch (ReflectiveOperationException | RuntimeException ex) {
            return false;
        }
    }

    /** One Gulliver size step (halve or double), animated by Gulliver; false without Gulliver. */
    public static boolean resizeStep(Entity e, boolean bigger) {
        Method m = step(bigger);
        if (m == null || !m.getDeclaringClass().isInstance(e)) return false;
        try {
            m.invoke(e);
            return true;
        } catch (ReflectiveOperationException ex) {
            return false;
        }
    }

    private static Method step(boolean bigger) {
        if (!lookedStep) {
            lookedStep = true;
            try {
                Class<?> api = Class.forName("gulliver.api.IResizeableEntity");
                halve = api.getMethod("halveSize");
                grow = api.getMethod("doubleSize");
            } catch (ReflectiveOperationException | LinkageError ex) {
                halve = grow = null;
            }
        }
        return bigger ? grow : halve;
    }
}
