package gulliverblocks.client;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

/** Where a scaled rod's fishing line starts (round 12, D442). */
class ScaledFishingLineTest {
    private static final double EPS = 1.0e-9D;

    @Test
    void aRodAtItsLookKeepsVanillasStart() {
        assertArrayEquals(new double[] {0.0D, 0.0D, 0.0D}, ScaledFishingLine.thirdPerson(1.0D, 1.0D, 0.7D), 0.0D);
        assertArrayEquals(new double[] {0.0D, 0.0D}, ScaledFishingLine.firstPerson(2.0D, 1.0D, 1.0D, 16.0D / 9.0D), 0.0D);
        // not drawn (too big to hold): vanilla's start
        assertArrayEquals(new double[] {0.0D, 0.0D, 0.0D}, ScaledFishingLine.thirdPerson(0.0D, 1.0D, 0.0D), 0.0D);
        assertArrayEquals(new double[] {0.0D, 0.0D, 0.0D}, ScaledFishingLine.thirdPerson(Double.NaN, 1.0D, 0.0D), 0.0D);
    }

    @Test
    void thirdPersonScalesTheRodPartAboutTheHand() {
        // facing +z (yaw 0): a 2x look moves the start one rod part further, forward and up
        assertArrayEquals(new double[] {0.0D, 0.40D, 0.51D}, ScaledFishingLine.thirdPerson(2.0D, 1.0D, 0.0D), EPS);
        // a 1/8 rod at the square-root law (D285) in a normal hand: the rod part at 0.354
        double q = Math.sqrt(0.125D);
        double[] d = ScaledFishingLine.thirdPerson(q, 1.0D, 0.0D);
        assertEquals(0.40D * q, 0.40D + d[1], EPS);
        assertEquals(0.51D * q, 0.51D + d[2], EPS);
        // facing +x (yaw -90 degrees): forward is +x; the vanilla scale attribute scales the whole offset
        double[] e = ScaledFishingLine.thirdPerson(2.0D, 0.5D, Math.toRadians(-90.0D));
        assertArrayEquals(new double[] {0.255D, 0.20D, 0.0D}, e, EPS);
    }

    @Test
    void thirdPersonComposesWithGulliversMap() {
        // Gulliver (#37) maps vanilla's start: hand + (offset - hand) * k, all times the drawn size s, about the same
        // hand. With this mod's shift inside vanilla's offset the rod part comes out at s * k * q.
        double yaw = Math.toRadians(33.0D), sin = Math.sin(yaw), cos = Math.cos(yaw);
        double[] hand = {-cos * 0.35D - sin * 0.29D, -0.85D, -sin * 0.35D + cos * 0.29D};
        double[] offset = {-cos * 0.35D - sin * 0.8D, -0.45D, -sin * 0.35D + cos * 0.8D};
        double s = 0.125D, k = 1.0D / Math.sqrt(s), q = Math.sqrt(1.0D / 8.0D);
        double[] shift = ScaledFishingLine.thirdPerson(q, 1.0D, yaw);
        for (int i = 0; i < 3; i++) {
            double gulliver = (hand[i] + (offset[i] + shift[i] - hand[i]) * k) * s;
            double want = (hand[i] + (offset[i] - hand[i]) * k * q) * s;
            assertEquals(want, gulliver, EPS);
        }
    }

    @Test
    void firstPersonShiftsAddUp() {
        double aspect = 854.0D / 480.0D;
        // Gulliver moves vanilla's point from a rod at 1 to one at k; this mod from k to k q: together 1 to k q.
        double k = 2.828427D, q = 0.35D;
        double[] gulliver = ScaledFishingLine.firstPerson(1.0D, k, 1.0D, aspect);
        double[] ours = ScaledFishingLine.firstPerson(k, q, 1.0D, aspect);
        double[] whole = ScaledFishingLine.firstPerson(1.0D, k * q, 1.0D, aspect);
        assertEquals(whole[0], gulliver[0] + ours[0], EPS);
        assertEquals(whole[1], gulliver[1] + ours[1], EPS);
        // a 1/8 player's 1/8 rod: Gulliver's 2.83 undone, the point is vanilla's again
        double[] back = ScaledFishingLine.firstPerson(k, 1.0D / k, 1.0D, aspect);
        assertEquals(-gulliver[0], back[0], EPS);
        assertEquals(-gulliver[1], back[1], EPS);
    }

    @Test
    void firstPersonSmallerRodMovesTheStartDownAndOutward() {
        double[] d = ScaledFishingLine.firstPerson(1.0D, Math.sqrt(0.125D), 1.0D, 854.0D / 480.0D);
        // the tip comes down towards the grip, which is lower on the screen and further out (it is nearer)
        assertEquals(true, d[1] < -0.2D, "down " + d[1]);
        assertEquals(true, d[0] > 0.0D, "outward " + d[0]);
        double[] left = ScaledFishingLine.firstPerson(1.0D, Math.sqrt(0.125D), -1.0D, 854.0D / 480.0D);
        assertEquals(-d[0], left[0], EPS);
        assertEquals(d[1], left[1], EPS);
    }

    @Test
    void thirdPersonWholeIsVanillasPointAtTheBodysSizeWithTheRodAtItsLook() {
        double yaw = 0.7D, sin = Math.sin(yaw), cos = Math.cos(yaw);
        for (double side : new double[] {1.0D, -1.0D}) {
            for (double size : new double[] {0.125D, 1.0D, 2.0D}) {
                for (double kq : new double[] {0.354D, 1.0D, 2.83D, 8.0D}) {
                    // vanilla: the hand and the rod out of it; drawn: both at the body's size, the rod at kq of that
                    double[] v = point(side, 1.0D, 1.0D, sin, cos), w = point(side, size, size * kq, sin, cos);
                    double[] d = ScaledFishingLine.thirdPersonWhole(size, kq, side, 0.0D, yaw);
                    assertArrayEquals(w, new double[] {v[0] + d[0], v[1] + d[1], v[2] + d[2]}, 1.0E-12D);
                }
            }
            // a body of size 1: the rod's part alone, as on the newer versions
            assertArrayEquals(ScaledFishingLine.thirdPerson(0.354D, 1.0D, yaw), ScaledFishingLine.thirdPersonWhole(1.0D, 0.354D, side, -0.1875D, yaw), 1.0E-12D);
        }
    }

    private static double[] point(double side, double hand, double rod, double sin, double cos) {
        double r = side * 0.35D * hand, f = 0.29D * hand + 0.51D * rod;
        return new double[] {-cos * r - sin * f, -0.85D * hand + 0.40D * rod, -sin * r + cos * f};
    }
}
