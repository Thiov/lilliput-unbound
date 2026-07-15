package gulliverblocks.common;

import net.minecraft.world.phys.Vec3;

/**
 * When a scaled TNT is ignited, its ignite callback is forwarded to the vanilla
 * TntBlock, which spawns a full-size PrimedTnt at the host position. This
 * one-shot context carries the scaled block's centre + scale across that
 * forward so the addFreshEntity mixin can reposition, resize and re-power the
 * primed entity. Consumed by the first PrimedTnt spawned while it is active.
 */
public final class TntSpawnContext {
    private TntSpawnContext() {}

    public record Ctx(Vec3 center, float scale) {}

    private static final ThreadLocal<Ctx> CTX = new ThreadLocal<>();

    public static void push(Vec3 center, float scale) {
        CTX.set(new Ctx(center, scale));
    }

    public static Ctx peek() {
        return CTX.get();
    }

    public static Ctx consume() {
        Ctx c = CTX.get();
        CTX.set(null);
        return c;
    }

    public static void clear() {
        CTX.set(null);
    }
}
