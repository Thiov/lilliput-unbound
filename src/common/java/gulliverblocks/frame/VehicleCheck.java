package gulliverblocks.frame;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.vehicle.boat.AbstractBoat;
import net.minecraft.world.phys.Vec3;

import java.util.Map;
import java.util.WeakHashMap;

/**
 * The server's speed check of a steered scaled boat (round 8, D390). Vanilla's {@code handleMoveVehicle} only refuses
 * moves of more than 10 blocks a tick and moves that collide; it never compares the client's path with the boat's own
 * physics. A client without D380's prediction moves a 1/8 boat with world physics, ~2.6 to 8 times faster than its
 * frame allows, and every move passed. Here, in the boat's frame and in frame units, a move may not be faster than the
 * boat's top speed where it is: paddling (0.04) plus a water current's push (0.014) against the friction of water or
 * air (0.9) or of the ground under it in its frame (ice), {@code 0.054 / (1 - friction)} (0.54 on water), or its
 * server-side speed when that is higher (a push or a knockback the server gave it). A bucket of one frame block, refilled
 * by 0.05 a move, takes short bursts (other boats, entities); a move beyond cap and bucket is cut to what is allowed
 * along the client's direction and the client is told the server's position (the vanilla correction packet). A
 * predicting client (D380) moves the boat with the same frame physics and never comes near the cap.
 */
public final class VehicleCheck {
    private VehicleCheck() {}

    /** Paddling forward plus a water current's push, frame blocks per tick per tick. */
    public static final double ACCEL = 0.04D + 0.014D;
    /** Allowance for rounding, frame blocks per tick. */
    public static final double EPS = 0.02D;
    /** The burst bucket, frame blocks, and its refill per move. */
    public static final double BUCKET = 1.0D, REFILL = 0.05D;

    private static final Map<Entity, double[]> BUCKETS = new WeakHashMap<>();

    /** Self-test: how many moves were cut so far. */
    public static int cut;

    /** The top horizontal speed of a framed boat where it is, frame blocks per tick. */
    public static double cap(AbstractBoat boat) {
        // vanilla's ground friction is 0/0 (NaN) with nothing under the boat (on water): that is no ground
        float g = boat.getGroundFriction();
        double f = Math.min(0.995D, Math.max(0.9D, g > 0.0F ? g : 0.0D));
        Vec3 d = boat.getDeltaMovement();
        return Math.max(ACCEL / (1.0D - f), d.horizontalDistance()) + EPS;
    }

    /**
     * The frame target a steered framed boat may move to from its last good frame position: the client's, or the
     * client's cut to the allowed distance (same direction, same height). Null when the client's is allowed.
     */
    public static Vec3 limit(AbstractBoat boat, Vec3 fLast, Vec3 fTarget) {
        double[] b = BUCKETS.computeIfAbsent(boat, e -> new double[]{BUCKET});
        b[0] = Math.min(BUCKET, b[0] + REFILL);
        double dx = fTarget.x - fLast.x, dz = fTarget.z - fLast.z;
        double v = Math.sqrt(dx * dx + dz * dz);
        double cap = cap(boat);
        if (!(v > cap) || !Double.isFinite(cap)) return null;
        double excess = v - cap;
        if (excess <= b[0]) {
            b[0] -= excess;
            return null;
        }
        double allowed = cap + b[0];
        b[0] = 0.0D;
        cut++;
        double s = allowed / v;
        return new Vec3(fLast.x + dx * s, fTarget.y, fLast.z + dz * s);
    }
}
