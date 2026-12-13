package gulliverblocks.life;

import gulliverblocks.api.Bodies;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import org.jspecify.annotations.Nullable;

/**
 * A slime's children at its size (round 13, D518): vanilla puts them half a block above the dying slime, whatever its
 * size (before 1.20.5 also a quarter block per size step aside). While a slime or magma cube splits, what of its kind enters
 * the world gets those offsets in the slime's units.
 */
public final class CubeSplit {
    private static @Nullable Entity parent;

    private CubeSplit() {}

    public static void begin(Entity cube) {
        parent = cube;
    }

    public static void end() {
        parent = null;
    }

    /** ServerLevel.addFreshEntity (MixinServerLevelCarry). */
    public static void onAdd(Level level, Entity child) {
        Entity p = parent;
        if (p == null || child == p || child.getType() != p.getType() || p.level() != level) return;
        double s = Bodies.size(p);
        if (!(s > 0.0D) || s == 1.0D || Double.isInfinite(s)) return;
        //#if MC >= 1.20.5
        double x = child.getX(), z = child.getZ(); // half the parent's own width: in its size already
        //#else
        //$$ double x = p.getX() + (child.getX() - p.getX()) * s, z = p.getZ() + (child.getZ() - p.getZ()) * s;
        //#endif
        child.snapTo(x, p.getY() + (child.getY() - p.getY()) * s, z, child.getYRot(), child.getXRot());
    }
}
