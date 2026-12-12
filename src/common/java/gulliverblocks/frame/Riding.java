package gulliverblocks.frame;

import gulliverblocks.api.Bodies;
import net.minecraft.world.entity.Entity;

/**
 * Riding by size (round 12, play-test 8; D438, D439): a body only uses a vehicle of its own size or bigger. "Own size"
 * is the body's own lattice, the window armor fits in (D313): a vehicle fits a rider when the rider is at most
 * 2^(1/2) times the vehicle's size. Sizes are {@link Bodies#size}: a boat's or cart's is its home lattice's (matter,
 * D110), a living mount's its body size (Gulliver's size times a self-test size). A normal player can't board a 1/8
 * boat, a 2x one can't board a normal boat, a 1/8 player boards a normal boat; a boat or cart doesn't pick up a mob
 * too big for it.
 */
public final class Riding {
    private Riding() {}

    /** A rider fits a vehicle up to this many times the vehicle's size: the vehicle is of the rider's own lattice or bigger. */
    public static final double OWN = Math.sqrt(2.0D);
    /** Rounding of continuous sizes (powers of two are exact). */
    private static final double EPS = 1.0E-9D;

    /** Self-test probe: non-forced rides the size rule turned down so far. */
    public static int refused;

    /** Whether {@code rider} may ride {@code vehicle} by size: the vehicle is the rider's own size or bigger. */
    public static boolean fits(Entity rider, Entity vehicle) {
        return fits(Bodies.size(rider), Bodies.size(vehicle));
    }

    /** The rule on sizes alone: rider at most 2^(1/2) x vehicle (unknown or broken sizes never refuse). */
    public static boolean fits(double rider, double vehicle) {
        if (!(rider > 0.0D) || !(vehicle > 0.0D) || !Double.isFinite(rider) || !Double.isFinite(vehicle)) return true;
        return rider <= OWN * vehicle * (1.0D + EPS);
    }

    /**
     * The unit a thing of a lattice touches other bodies in when it is not framed (D440): 2^k for a boat of home
     * lattice k, 1 for everything else. A framed thing already measures in its frame's units; the client frames a
     * boat only while its own player steers it (D380), so an unsteered scaled boat on the client measured its
     * vanilla contact zone (0.2 blocks around its box) in world blocks.
     */
    public static double contactUnit(Entity thing) {
        if (ScaleFrame.activeFrame(thing) != null) return 1.0D;
        int k = Matter.lattice(thing);
        return k == 0 ? 1.0D : Math.scalb(1.0D, k);
    }
}
