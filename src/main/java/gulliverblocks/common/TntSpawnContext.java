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

    /**
     * Spawn a primed TNT already carrying its scale + scaled explosion power —
     * used where we detonate a scaled TNT ourselves (chain detonation from a
     * nearby blast, a flaming projectile) rather than forwarding to vanilla's
     * spawn. No context needed: everything is set before it is added.
     */
    public static void spawnScaledTnt(net.minecraft.server.level.ServerLevel level,
                                      Vec3 center, float scale, int fuse,
                                      net.minecraft.world.entity.LivingEntity owner) {
        net.minecraft.world.entity.item.PrimedTnt tnt =
                new net.minecraft.world.entity.item.PrimedTnt(level, center.x, center.y, center.z, owner);
        tnt.setFuse(fuse);
        ScaledTnt st = (ScaledTnt) tnt;
        st.gulliverblocks$setScale(scale);
        st.gulliverblocks$setExplosionPower(
                net.minecraft.util.Mth.clamp(4.0F * scale, 0.0F, 128.0F));
        level.addFreshEntity(tnt);
    }

    /** Vanilla's chain-detonation fuse jitter so a cluster doesn't go off at once. */
    public static int chainFuse(net.minecraft.util.RandomSource random) {
        return random.nextInt(80 / 4) + 80 / 8;
    }
}
