package gulliverblocks.client;

import org.junit.jupiter.api.Test;

import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** translate(origin) · scale(2^k) per lattice level (DESIGN.md 14.2), with tiles (D34) and the vertical offset (D16). */
class LatticeTransformTest {
    /** The server's mapping (LatticeLevel.toAbsX + LatticeGeometry.toAbsY), then absolute lattice cells times 2^k. */
    private static double serverWorldX(int k, int tileX, int levelX) {
        long abs = k < 0 ? ((long) tileX << 24) + levelX + (1 << 23) : levelX;
        return Math.scalb((double) abs, k);
    }

    @Test
    void matchesTheServersCoordinateMap() {
        Random r = new Random(11);
        for (int i = 0; i < 100_000; i++) {
            int k = r.nextInt(11) - 5;
            if (k == 0) continue;
            int tile = k < 0 ? r.nextInt(64) - 32 : 0;
            int x = r.nextInt(1 << 24) - (1 << 23) - 16 + r.nextInt(33);
            int yOffset = r.nextInt(2049) - 1024;
            int y = r.nextInt(4064) - 2032;
            LatticeTransform t = LatticeTransform.of(k, tile, tile, yOffset);
            assertEquals(serverWorldX(k, tile, x), t.toWorldX(x), 0.0);
            assertEquals(serverWorldX(k, tile, x), t.toWorldZ(x), 0.0);
            assertEquals(Math.scalb((double) (y + yOffset), k), t.toWorldY(y), 0.0);
            assertEquals(x, t.toLevelX(t.toWorldX(x)), 1e-6);
            assertEquals(y, t.toLevelY(t.toWorldY(y)), 1e-6);
        }
    }

    @Test
    void cameraOffsetIsSmallAndExact() {
        Random r = new Random(12);
        for (int i = 0; i < 100_000; i++) {
            int k = r.nextInt(11) - 5;
            if (k == 0) continue;
            double s = Math.scalb(1.0D, k);
            double camX = (r.nextDouble() - 0.5D) * 6.0E7, camY = r.nextDouble() * 384 - 64, camZ = (r.nextDouble() - 0.5D) * 6.0E7;
            int tx = k < 0 ? (int) Math.floor(camX * Math.scalb(1.0D, -k) / (1 << 24)) : 0;
            int tz = k < 0 ? (int) Math.floor(camZ * Math.scalb(1.0D, -k) / (1 << 24)) : 0;
            LatticeTransform t = LatticeTransform.of(k, tx, tz, k == -3 ? 1024 : 0);
            LatticeTransform.Camera c = t.camera(camX, camY, camZ);
            // r in (-s, 0], with float rounding.
            for (float v : new float[]{c.rx(), c.ry(), c.rz()}) {
                assertTrue(v <= 1e-3 && v > -s - 1e-3, "k=" + k + " r=" + v);
            }
            // A vertex at level cell L: world - camera = s * (L - Q) + r, computed in small numbers.
            int lx = c.qx() + r.nextInt(512) - 256;
            double exact = t.toWorldX(lx) - camX;
            double drawn = s * (lx - c.qx()) + c.rx();
            assertEquals(exact, drawn, 1e-3 * Math.max(1, s), "k=" + k);
        }
    }

    @Test
    void cellCentre() {
        LatticeTransform t = LatticeTransform.of(-3, 0, 0, 1024);
        double[] c = t.cellCentre(-(1 << 23), -1024, -(1 << 23));
        assertEquals(0.0625, c[0], 0.0);
        assertEquals(0.0625, c[1], 0.0);
        assertEquals(0.0625, c[2], 0.0);
        LatticeTransform big = LatticeTransform.of(3, 0, 0, 0);
        assertEquals(-4.0, big.cellCentre(-1, 0, 0)[0], 0.0);
    }
}
