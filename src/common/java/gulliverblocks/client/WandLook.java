package gulliverblocks.client;

/**
 * The Lattice Wand's look as numbers (R6 wand, D360-D364): how big the loaded block floating above the
 * tip is drawn for the size dial, how it turns and bobs, the placing pulse and the empty wand's twinkle.
 * Lengths are model pixels (16 = the wand item's own block). Pure arithmetic, unit-tested (WandLookTest);
 * drawn by {@link WandItemModel}.
 */
public final class WandLook {
    private WandLook() {}

    /**
     * The floating block's edge at the holder's own size (the dial unset, or set to the holder's size), how
     * much bigger or smaller it is drawn per power of two the dial is above or below the holder, and the bounds
     * that keep a 1/8 block visible and an 8x block from covering the view (D361).
     */
    public static final double EDGE = 4.5D, STEP = 1.2D, MIN = 2.0D, MAX = 8.0D;
    /** The same in the GUI, where the block sits in the icon's free corner (D363). */
    public static final double GUI_EDGE = 4.0D, GUI_STEP = 1.1D, GUI_MIN = 3.2D, GUI_MAX = 4.6D;
    /** Space between the tip and the floating block's lowest point, and how high it bobs (model pixels). */
    public static final double GAP = 1.5D, BOB = 0.6D;
    /** The empty wand's sparkle in the world, against its 7-pixel sprite (the GUI draws it whole). */
    public static final double SPARKLE = 0.6D;
    /** Ticks for one turn, one bob, one twinkle and the placing pulse; the turn and bob repeat every PERIOD ticks. */
    public static final double TURN = 160.0D, BOB_TICKS = 60.0D, TWINKLE = 32.0D, PULSE = 8.0D, PERIOD = 480.0D;

    /**
     * Powers of two the dial is above (+) or below (-) the holder's size: 0 while the dial is unset, because then
     * the wand places at the holder's own size (D303). Without a holder (dropped, in a frame) the dial's own size.
     */
    public static double steps(boolean dialSet, int dial, double holderSize) {
        if (!dialSet) return 0.0D;
        double size = holderSize > 0.0D && Double.isFinite(holderSize) ? holderSize : 1.0D;
        return dial - Math.log(size) / Math.log(2.0D);
    }

    /** The floating block's edge (model pixels) in hand, dropped and in frames. */
    public static double edge(double steps) {
        return clamp(EDGE * Math.pow(STEP, steps), MIN, MAX);
    }

    /** The floating block's edge (icon pixels) in the GUI. */
    public static double guiEdge(double steps) {
        return clamp(GUI_EDGE * Math.pow(GUI_STEP, steps), GUI_MIN, GUI_MAX);
    }

    /** How far the floating block's centre is from the tip (model pixels): the gap, half the block, the bob. */
    public static double lift(double edge, double ticks) {
        return GAP + edge / 2.0D + bob(ticks);
    }

    /** Degrees turned after this many ticks: once around in TURN ticks. */
    public static double spin(double ticks) {
        return mod(ticks, TURN) * 360.0D / TURN;
    }

    /** The bob's height (model pixels), up and down within BOB over BOB_TICKS. */
    public static double bob(double ticks) {
        return BOB * Math.sin(mod(ticks, BOB_TICKS) * 2.0D * Math.PI / BOB_TICKS);
    }

    /** Ticks in [0, PERIOD): the turn and the bob repeat exactly, so a float keeps them smooth in long-running worlds. */
    public static double phase(double ticks) {
        return mod(ticks, PERIOD);
    }

    /** The placing pulse: 1 when a block was just placed, falling to 0 after PULSE ticks; 0 before and long after. */
    public static double pulse(double sincePlaced) {
        if (!(sincePlaced >= 0.0D) || sincePlaced >= PULSE) return 0.0D;
        double f = 1.0D - sincePlaced / PULSE;
        return f * f;
    }

    /** The empty wand's sparkle: its size between 0.55 and 1, twinkling once per TWINKLE ticks. */
    public static double twinkle(double ticks) {
        double s = Math.sin(mod(ticks, TWINKLE) * 2.0D * Math.PI / TWINKLE);
        return 0.775D + 0.225D * s;
    }

    private static double mod(double a, double m) {
        double r = a % m;
        return r < 0.0D ? r + m : r;
    }

    private static double clamp(double v, double lo, double hi) {
        return Math.max(lo, Math.min(hi, v));
    }
}
