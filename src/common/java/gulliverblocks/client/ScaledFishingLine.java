package gulliverblocks.client;

/**
 * Where the fishing line of a scaled rod starts (round 12, D442): at the tip of the rod as it is drawn. Pure
 * arithmetic, unit-tested; {@code MixinFishingHookRendererR12F} applies it with the factor
 * {@link ScaledItems#onLook} gives.
 *
 * <p>Vanilla starts the line at fixed spots made for its own rod: in third person 0.35 to the side, 0.8 forward and
 * 0.45 below the eye (times the vanilla scale attribute), in first person at a fixed point of the screen. A held item
 * is drawn {@code q} times the size it would have in that hand about the point the hand holds it at (D285), so the
 * line's start is moved the same way about the same point:
 * <ul>
 *   <li>Third person: the hand holding an item is 0.35 to the side, 0.29 forward and 0.85 below the eye (the player
 *       model: arm pivot, the item arm pose, the held-item offset; Gulliver's FishingLine has the same numbers), so
 *       the rod's part of vanilla's offset is 0.51 forward and 0.40 up; it becomes {@code q} times that. This happens
 *       inside vanilla's own computation, before Gulliver maps the point to the body's drawn size (a map that keeps
 *       the same hand and scales the rod part by its own held-item factor), so the two compose.</li>
 *   <li>First person: the rod is drawn about its grip (0.56, -0.52, -0.72 in the hands' view: vanilla's arm
 *       transform) with its tip 0.4671 up and 0.0836 deeper (vanilla's rod model), seen through the hands' 70 degree
 *       lens; the screen point moves as far as the tip does when a rod drawn at {@code k} (Gulliver's own factor, 1
 *       without Gulliver) is drawn at {@code k q}. Gulliver moves it from 1 to {@code k}; the shifts add up.</li>
 * </ul>
 */
public final class ScaledFishingLine {
    private ScaledFishingLine() {}

    /** The rod's part of vanilla's third-person offset: from the hand holding it to vanilla's line start. */
    public static final double ROD_FORWARD = 0.51D, ROD_UP = 0.40D;
    /** The hand holding the rod, from the eye (the player model; Gulliver's FishingLine has the same numbers). */
    static final double HAND_SIDE = 0.35D, HAND_FORWARD = 0.29D, HAND_DOWN = 0.85D;
    /** First person: the grip (the item's anchor) in the hands' view, and the rod tip from it. */
    static final double GRIP_X = 0.56D, GRIP_Y = -0.52D, GRIP_Z = -0.72D;
    static final double TIP_UP = 0.4671D, TIP_DEPTH = -0.0836D;
    private static final double HAND_FOV_TAN = Math.tan(Math.toRadians(35.0D));
    /** Vanilla ties the line on this far above the hook: the top of a normal bobber (D444: of a scaled one, times its size). */
    public static final float BOBBER_TOP = 0.25F;
    private static final double[] NONE = {0.0D, 0.0D, 0.0D};

    /**
     * Third person: what to add to vanilla's line start (x, y, z) when the rod is drawn {@code q} times the size
     * vanilla draws it in this hand; {@code scale} is the vanilla scale attribute, {@code yaw} the body's yaw in
     * radians.
     */
    public static double[] thirdPerson(double q, double scale, double yaw) {
        if (q == 1.0D || !(q > 0.0D) || Double.isInfinite(q)) return NONE.clone();
        double d = (q - 1.0D) * scale;
        return new double[] {-Math.sin(yaw) * ROD_FORWARD * d, ROD_UP * d, Math.cos(yaw) * ROD_FORWARD * d};
    }

    /**
     * Third person where Gulliver leaves vanilla's line alone (1.20.1): what to add to vanilla's line start (x, y, z) for a
     * body drawn at {@code size} with the rod at {@code kq} of the size vanilla draws it in this hand (Gulliver's look
     * times this mod's): the whole of Gulliver's map and {@link #thirdPerson}'s, about the eye. {@code side} is 1 for the
     * right hand, -1 for the left, {@code crouch} what vanilla lowers a crouching player's line by.
     */
    public static double[] thirdPersonWhole(double size, double kq, double side, double crouch, double yaw) {
        if (!(size > 0.0D) || !(kq > 0.0D) || Double.isInfinite(size) || Double.isInfinite(kq)) return NONE.clone();
        double s = size - 1.0D, r = size * kq - 1.0D, sin = Math.sin(yaw), cos = Math.cos(yaw);
        double across = side * HAND_SIDE * s, ahead = HAND_FORWARD * s + ROD_FORWARD * r;
        return new double[] {-cos * across - sin * ahead, -HAND_DOWN * s + ROD_UP * r + crouch * s, -sin * across + cos * ahead};
    }

    /**
     * First person: what to add to vanilla's screen point (fractions of the half screen, across and up) when the rod
     * drawn at {@code k} is drawn at {@code k q}; {@code side} is 1 for the right hand, -1 for the left.
     */
    public static double[] firstPerson(double k, double q, double side, double aspect) {
        if (q == 1.0D || !(q > 0.0D) || !(k > 0.0D) || Double.isInfinite(q) || !(aspect > 0.0D)) return new double[] {0.0D, 0.0D};
        double[] from = screen(side * GRIP_X, GRIP_Y + TIP_UP * k, GRIP_Z + TIP_DEPTH * k, aspect);
        double[] to = screen(side * GRIP_X, GRIP_Y + TIP_UP * k * q, GRIP_Z + TIP_DEPTH * k * q, aspect);
        return new double[] {to[0] - from[0], to[1] - from[1]};
    }

    private static double[] screen(double x, double y, double z, double aspect) {
        double depth = Math.max(1.0E-3D, -z) * HAND_FOV_TAN;
        return new double[] {x / (depth * aspect), y / depth};
    }
}
