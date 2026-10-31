package gulliverblocks.network;

/**
 * Which lattice chunks a player sees (DESIGN.md 15), as pure arithmetic so
 * it is unit-tested: a lattice chunk is in range when its world footprint
 * comes within the player's view distance, measured in world blocks the way
 * vanilla measures chunk distance (square, by whole world chunks). A 1/8
 * lattice therefore tracks 8x as many lattice chunks per radius as a world
 * chunk is wide, an 8x lattice one lattice chunk per 8 world chunks.
 *
 * All chunk coordinates here are absolute lattice chunk coordinates (tile
 * offsets already applied).
 */
public final class LatticeTracking {
    private LatticeTracking() {}

    /** Edge of a lattice-k chunk in world blocks. */
    public static double chunkSpan(int k) {
        return Math.scalb(16.0D, k);
    }

    /** Absolute lattice chunk containing a world coordinate. */
    public static long chunkOf(int k, double world) {
        return (long) Math.floor(world / chunkSpan(k));
    }

    /**
     * Whether lattice chunk (cx, cz) of lattice k is in range of a player at
     * world (px, pz) with a view distance of {@code viewChunks} world chunks:
     * the world chunks under its footprint overlap the player's square of
     * world chunks.
     */
    public static boolean inRange(int k, long cx, long cz, double px, double pz, int viewChunks) {
        long pcx = (long) Math.floor(px / 16.0D), pcz = (long) Math.floor(pz / 16.0D);
        return axisInRange(k, cx, pcx, viewChunks) && axisInRange(k, cz, pcz, viewChunks);
    }

    private static boolean axisInRange(int k, long c, long playerChunk, int viewChunks) {
        // World chunks under lattice chunk c: [lo, hi].
        long lo, hi;
        if (k >= 0) {
            lo = c << k;
            hi = ((c + 1) << k) - 1;
        } else {
            lo = c >> -k;
            hi = lo;
        }
        return hi >= playerChunk - viewChunks && lo <= playerChunk + viewChunks;
    }

    /**
     * View radius in lattice chunks that contains every tracked lattice chunk
     * around the player's own lattice chunk (the client sizes its chunk
     * storage with it): ceil(view / 2^k) + 1, and at least 2.
     */
    public static int radius(int k, int viewChunks) {
        long r = k >= 0 ? -Math.floorDiv(-(long) viewChunks, 1L << k) : (long) viewChunks << -k;
        return (int) Math.max(2, Math.min(4096, r + 1 + (k < 0 ? (1L << -k) : 0)));
    }
}
