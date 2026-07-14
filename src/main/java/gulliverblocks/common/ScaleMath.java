package gulliverblocks.common;

/**
 * The one place all scale math lives.
 *
 * Scales are powers of two from 1/8 to 8. Internally a scale is its
 * log2 "step" in [-3..3]; step 0 (scale 1) is the vanilla block itself
 * and never exists as a scaled block.
 *
 * Sub-1 blocks live on a 1/8 micro grid inside a single host cell:
 * a step -3 entry occupies 1 micro unit, -2 -> 2 units, -1 -> 4 units.
 * Super-1 blocks occupy scale^3 whole cells (master + filler cells).
 *
 * Durability rule (matches the Gulliver mod's linear break-speed
 * scaling, destroySpeed' = destroySpeed * playerSize): effective
 * hardness is hardness * scale, i.e. destroy progress is divided by
 * the block scale. A 1/8 player (12.5% dig speed under Gulliver)
 * breaking a 1/8 block (8x faster here) digs at exactly vanilla feel,
 * while a 1x player needs 8x longer for an 8x block — and a 1/8 player
 * needs 64x. The two mods compose without knowing about each other.
 *
 * Sound rule (matches Gulliver's listener-relative pitch curve):
 * pitch factor = 1/sqrt(scale) — tiny blocks squeak, giant blocks
 * rumble. Volume eases down slightly for tiny blocks.
 */
public final class ScaleMath {
    private ScaleMath() {}

    public static final int MIN_STEP = -3;
    public static final int MAX_STEP = 3;
    /** Micro grid resolution per cell edge. */
    public static final int GRID = 8;

    /** All steps that exist as scaled blocks (0 excluded — that's vanilla). */
    public static final int[] STEPS = {-3, -2, -1, 1, 2, 3};

    public static float scaleOf(int step) {
        return step >= 0 ? (1 << step) : 1.0F / (1 << -step);
    }

    /** Edge length in micro units for a sub-1 step (-3 -> 1, -2 -> 2, -1 -> 4). */
    public static int microSize(int step) {
        return GRID >> -step;
    }

    /** Edge length in whole cells for a super-1 step (1 -> 2, 2 -> 4, 3 -> 8). */
    public static int cellSize(int step) {
        return 1 << step;
    }

    public static boolean isValidStep(int step) {
        return step >= MIN_STEP && step <= MAX_STEP && step != 0;
    }

    /** Pitch multiplier for block sounds at the given scale. */
    public static float pitchFor(float scale) {
        return (float) (1.0 / Math.sqrt(scale));
    }

    /** Volume multiplier — tiny blocks are a bit quieter, big ones a bit louder. */
    public static float volumeFor(float scale) {
        return (float) Math.min(1.5, Math.max(0.4, Math.sqrt(Math.sqrt(scale))));
    }

    /** Destroy-progress multiplier: effective hardness scales linearly with size. */
    public static float destroyProgressFactor(float scale) {
        return 1.0F / scale;
    }

    public static String fractionName(int step) {
        return switch (step) {
            case -3 -> "⅛×";  // ⅛×
            case -2 -> "¼×";  // ¼×
            case -1 -> "½×";  // ½×
            case 1 -> "2×";
            case 2 -> "4×";
            case 3 -> "8×";
            default -> "1×";
        };
    }
}
