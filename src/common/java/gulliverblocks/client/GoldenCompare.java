package gulliverblocks.client;

/**
 * Image comparison for the golden-image harness (DESIGN.md 21.5 "Client",
 * R2): a lattice scene photographed from a camera scaled with it must look
 * like the vanilla scene. Perspective is scale-invariant, so the images match
 * pixel for pixel except for distance effects (fog) and sub-pixel edge
 * rounding; a pixel counts as different when any channel differs by more
 * than {@code channelTolerance}, and the images match when at most
 * {@code maxDifferentFraction} of the pixels differ. Pure, unit-tested.
 */
public final class GoldenCompare {
    private GoldenCompare() {}

    public record Result(int width, int height, int different, double meanChannelError) {
        public double differentFraction() {
            return width * height == 0 ? 0 : (double) different / (width * height);
        }

        public boolean matches(double maxDifferentFraction) {
            return differentFraction() <= maxDifferentFraction;
        }
    }

    /** Compares two ARGB images of the same size. */
    public static Result compare(int[] a, int[] b, int width, int height, int channelTolerance) {
        if (a.length != width * height || b.length != width * height) throw new IllegalArgumentException("size mismatch");
        int different = 0;
        long error = 0;
        for (int i = 0; i < a.length; i++) {
            int worst = 0;
            for (int shift = 0; shift <= 16; shift += 8) {
                int d = Math.abs(((a[i] >>> shift) & 0xFF) - ((b[i] >>> shift) & 0xFF));
                error += d;
                worst = Math.max(worst, d);
            }
            if (worst > channelTolerance) different++;
        }
        return new Result(width, height, different, a.length == 0 ? 0 : error / (3.0D * a.length));
    }

    /** Default thresholds, to be calibrated on the first client run (P1.md). */
    public static final int CHANNEL_TOLERANCE = 12;
    public static final double MAX_DIFFERENT_FRACTION = 0.005;
}
