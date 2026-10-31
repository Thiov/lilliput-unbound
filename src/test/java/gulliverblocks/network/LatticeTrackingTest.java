package gulliverblocks.network;

import org.junit.jupiter.api.Test;

import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Which lattice chunks a player sees (DESIGN.md 15): the same world area as vanilla's chunk range, at every scale. */
class LatticeTrackingTest {
    /** Brute force: the lattice chunk's world footprint overlaps the player's square of world chunks. */
    private static boolean reference(int k, long cx, long cz, double px, double pz, int view) {
        double span = Math.scalb(16.0D, k);
        long pcx = (long) Math.floor(px / 16), pcz = (long) Math.floor(pz / 16);
        double x0 = (pcx - view) * 16.0D, x1 = (pcx + view + 1) * 16.0D;
        double z0 = (pcz - view) * 16.0D, z1 = (pcz + view + 1) * 16.0D;
        double cx0 = cx * span, cx1 = cx0 + span, cz0 = cz * span, cz1 = cz0 + span;
        return cx0 < x1 && cx1 > x0 && cz0 < z1 && cz1 > z0;
    }

    @Test
    void matchesTheWorldAreaAtEveryScale() {
        Random r = new Random(7);
        for (int i = 0; i < 200_000; i++) {
            int k = r.nextInt(11) - 5;
            if (k == 0) continue;
            int view = 2 + r.nextInt(31);
            double px = (r.nextDouble() - 0.5D) * 6.0E7, pz = (r.nextDouble() - 0.5D) * 6.0E7;
            long pc = LatticeTracking.chunkOf(k, px), pzc = LatticeTracking.chunkOf(k, pz);
            int reach = LatticeTracking.radius(k, view) + 3;
            long cx = pc + r.nextInt(2 * reach + 1) - reach, cz = pzc + r.nextInt(2 * reach + 1) - reach;
            assertEquals(reference(k, cx, cz, px, pz, view), LatticeTracking.inRange(k, cx, cz, px, pz, view),
                    "k=" + k + " view=" + view + " p=" + px + "," + pz + " c=" + cx + "," + cz);
        }
    }

    @Test
    void radiusContainsEveryTrackedChunk() {
        Random r = new Random(8);
        for (int k = -5; k <= 5; k++) {
            if (k == 0) continue;
            for (int view = 2; view <= 32; view++) {
                int radius = LatticeTracking.radius(k, view);
                for (int i = 0; i < 400; i++) {
                    double px = (r.nextDouble() - 0.5D) * 1.0E6, pz = (r.nextDouble() - 0.5D) * 1.0E6;
                    long pc = LatticeTracking.chunkOf(k, px), pzc = LatticeTracking.chunkOf(k, pz);
                    // The farthest tracked chunks along x: just inside the range edge.
                    for (long d = radius; d <= radius + 2; d++) {
                        assertFalse(LatticeTracking.inRange(k, pc + d + 1, pzc, px, pz, view) && d + 1 > radius,
                                "k=" + k + " view=" + view + ": chunk " + (d + 1) + " away is tracked beyond radius " + radius);
                        assertFalse(LatticeTracking.inRange(k, pc - d - 1, pzc, px, pz, view) && d + 1 > radius,
                                "k=" + k + " view=" + view + ": chunk -" + (d + 1) + " away is tracked beyond radius " + radius);
                    }
                }
            }
        }
    }

    @Test
    void examples() {
        // Player at the origin, view 10: world chunks -10..10.
        assertTrue(LatticeTracking.inRange(-3, 0, 0, 0.5, 0.5, 10));
        // 1/8 chunks are 2 world blocks wide: world x 160..175 is world chunk 10 (in), 176 is chunk 11 (out).
        assertTrue(LatticeTracking.inRange(-3, 87, 0, 0.5, 0.5, 10));
        assertFalse(LatticeTracking.inRange(-3, 88, 0, 0.5, 0.5, 10));
        assertTrue(LatticeTracking.inRange(-3, -80, 0, 0.5, 0.5, 10));
        assertFalse(LatticeTracking.inRange(-3, -81, 0, 0.5, 0.5, 10));
        // 8x chunks are 128 blocks wide: chunk 1 starts at world chunk 8 (in), chunk 2 at 16 (out), chunk -2 covers -16..-9 (in).
        assertTrue(LatticeTracking.inRange(3, 1, 0, 0.5, 0.5, 10));
        assertFalse(LatticeTracking.inRange(3, 2, 0, 0.5, 0.5, 10));
        assertTrue(LatticeTracking.inRange(3, -2, 0, 0.5, 0.5, 10));
        assertFalse(LatticeTracking.inRange(3, -3, 0, 0.5, 0.5, 10));
        assertEquals(89, LatticeTracking.radius(-3, 10));
        assertEquals(3, LatticeTracking.radius(3, 10));
        assertEquals(2, LatticeTracking.radius(5, 2));
    }
}
