package gulliverblocks.client;

import org.junit.jupiter.api.Test;

import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The golden-image comparison (DESIGN.md 21.5 "Client"), checked without a client. */
class GoldenCompareTest {
    private static int[] image(int w, int h, long seed) {
        Random r = new Random(seed);
        int[] px = new int[w * h];
        for (int i = 0; i < px.length; i++) px[i] = 0xFF000000 | r.nextInt(1 << 24);
        return px;
    }

    @Test
    void uniformShiftIsMeasuredAndTakenOut() {
        int[] a = new int[64], b = new int[64];
        for (int i = 0; i < 64; i++) {
            a[i] = 0xFF000000 | (i * 3) << 16 | (i * 2) << 8 | i;
            b[i] = 0xFF000000 | (i * 3 + 5) << 16 | (i * 2 + 6) << 8 | (i + 4);
        }
        double[] shift = GoldenCompare.meanShift(a, b);
        assertEquals(4.0, shift[0], 1e-9);
        assertEquals(6.0, shift[1], 1e-9);
        assertEquals(5.0, shift[2], 1e-9);
        assertEquals(0, GoldenCompare.compareShifted(a, b, 8, 8, 0, shift).different());
        b[10] ^= 0x00400000; // one pixel that really differs stays different
        assertEquals(1, GoldenCompare.compareShifted(a, b, 8, 8, 6, GoldenCompare.meanShift(a, b)).different());
    }

    @Test
    void identicalImagesMatch() {
        int[] a = image(64, 48, 1);
        GoldenCompare.Result r = GoldenCompare.compare(a, a.clone(), 64, 48, 0);
        assertEquals(0, r.different());
        assertEquals(0.0, r.meanChannelError());
        assertTrue(r.matches(0));
    }

    @Test
    void smallNoiseIsTolerated() {
        int[] a = image(64, 48, 2), b = a.clone();
        for (int i = 0; i < b.length; i++) b[i] = (b[i] & 0xFFFFFF00) | Math.min(255, (b[i] & 0xFF) + 5);
        assertTrue(GoldenCompare.compare(a, b, 64, 48, GoldenCompare.CHANNEL_TOLERANCE).matches(0));
        assertFalse(GoldenCompare.compare(a, b, 64, 48, 4).matches(0.5));
    }

    @Test
    void aMissingBlockIsCaught() {
        int[] a = image(100, 100, 3), b = a.clone();
        // A 10 x 10 patch (1% of the image) drawn in another colour: a block that didn't render.
        for (int y = 40; y < 50; y++) for (int x = 40; x < 50; x++) b[y * 100 + x] = a[y * 100 + x] ^ 0x808080;
        GoldenCompare.Result r = GoldenCompare.compare(a, b, 100, 100, GoldenCompare.CHANNEL_TOLERANCE);
        assertEquals(100, r.different());
        assertFalse(r.matches(GoldenCompare.MAX_DIFFERENT_FRACTION));
        // Alpha is ignored (screenshots are opaque).
        int[] c = a.clone();
        for (int i = 0; i < c.length; i++) c[i] &= 0x00FFFFFF;
        assertTrue(GoldenCompare.compare(a, c, 100, 100, 0).matches(0));
    }

    @Test
    void sizeMismatchIsRefused() {
        assertThrows(IllegalArgumentException.class, () -> GoldenCompare.compare(new int[4], new int[6], 2, 2, 0));
    }
}
