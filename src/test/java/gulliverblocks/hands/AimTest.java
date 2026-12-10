package gulliverblocks.hands;

import gulliverblocks.client.LatticeTransform;
import gulliverblocks.client.Outlines;
import gulliverblocks.lattice.octree.LatticeOctree.Cell;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The arithmetic of hands (DESIGN.md 9, 12.2): modes, chisel cuts, the push rule, event positions, targeting, outlines. */
class AimTest {
    private static final int NONE = Aim.NO_CUT;

    @Test
    void miningModesOfThePlainBody() {
        // 9.2: matching and slightly finer blocks whole, divisible coarser blocks chipped, much finer content swept
        assertEquals(Hands.Mode.WHOLE, Aim.mode(0, NONE, 0, true));
        assertEquals(Hands.Mode.WHOLE, Aim.mode(0, NONE, -1, true));
        assertEquals(Hands.Mode.WHOLE, Aim.mode(0, NONE, -2, true));
        assertEquals(Hands.Mode.WHOLE, Aim.mode(0, NONE, -3, true)); // D245: 1/8 is inside a normal body's window
        assertEquals(Hands.Mode.WHOLE, Aim.mode(0, NONE, -4, true));
        assertEquals(Hands.Mode.SWEEP, Aim.mode(0, NONE, -5, true)); // 1/32: below 1/16 of the body
        assertEquals(Hands.Mode.SWEEP, Aim.mode(2, NONE, -3, true)); // a 4x body sweeps 1/8
        assertEquals(Hands.Mode.CHIP, Aim.mode(-3, NONE, 0, true));
        assertEquals(Hands.Mode.WHOLE, Aim.mode(-3, NONE, 0, false)); // a normal chest
        assertEquals(Hands.Mode.WHOLE, Aim.mode(-3, NONE, 2, true)); // big blocks never split (D82)
        assertEquals(Hands.Mode.WHOLE, Aim.mode(3, NONE, 0, true)); // an 8x giant mines a normal block whole (q = 1/8)
        assertEquals(Hands.Mode.SWEEP, Aim.mode(3, NONE, -2, true)); // and sweeps 1/4 content (q = 1/32)
        assertEquals(-3, Aim.pieceLattice(-3, NONE));
    }

    @Test
    void aChiselActsAtItsCut() {
        for (int ke = -3; ke <= 3; ke++) {
            assertEquals(Hands.Mode.CHIP, Aim.mode(ke, -3, 0, true), "body " + ke);
            assertEquals(Hands.Mode.CHIP, Aim.mode(ke, -3, -2, true));
            assertEquals(Hands.Mode.WHOLE, Aim.mode(ke, -3, -3, true)); // already that fine
            assertEquals(Hands.Mode.WHOLE, Aim.mode(ke, -1, -3, true)); // never sweeps
            assertEquals(Hands.Mode.WHOLE, Aim.mode(ke, -3, 0, false)); // indivisible
            assertEquals(Hands.Mode.WHOLE, Aim.mode(ke, -3, 1, true)); // big block
            assertEquals(-3, Aim.pieceLattice(ke, -3));
        }
    }

    @Test
    void chiselCutCycles() {
        // diamond (finest 1/8): 1/2 -> 1/4 -> 1/8 -> 1/2, and back with sneak
        assertEquals(-2, Aim.nextCut(-1, -3, false));
        assertEquals(-3, Aim.nextCut(-2, -3, false));
        assertEquals(-1, Aim.nextCut(-3, -3, false));
        assertEquals(-3, Aim.nextCut(-1, -3, true));
        assertEquals(-2, Aim.nextCut(-3, -3, true));
        // flint only cuts 1/2
        assertEquals(-1, Aim.nextCut(-1, -1, false));
        assertEquals(-1, Aim.nextCut(-1, -1, true));
        // a stored cut beyond the tier is clamped first
        assertEquals(-1, Aim.nextCut(-5, -3, false));
        for (int finest = -5; finest <= -1; finest++) {
            int c = -1;
            for (int i = 0; i < 20; i++) {
                c = Aim.nextCut(c, finest, i % 3 == 0);
                assertTrue(c <= -1 && c >= finest);
            }
        }
    }

    @Test
    void containingCell() {
        assertEquals(new Cell(-3, 12, -1, 7), Aim.containing(-3, 1.5, -0.01, 0.999));
        assertEquals(new Cell(0, -1, 64, 3), Aim.containing(0, -0.25, 64.0, 3.5));
        assertEquals(new Cell(2, -1, 16, 0), Aim.containing(2, -0.25, 64.0, 3.5));
        Random r = new Random(4);
        for (int i = 0; i < 50_000; i++) {
            int k = r.nextInt(11) - 5;
            double x = (r.nextDouble() - 0.5) * 4000, y = (r.nextDouble() - 0.5) * 600, z = (r.nextDouble() - 0.5) * 4000;
            Cell c = Aim.containing(k, x, y, z);
            double s = Math.scalb(1.0, k);
            assertTrue(c.x() * s <= x && x < (c.x() + 1) * s && c.y() * s <= y && y < (c.y() + 1) * s && c.z() * s <= z && z < (c.z() + 1) * s);
            // a finer piece of a point lies inside every coarser cell of that point
            if (k < 5) assertEquals(Aim.containing(k + 1, x, y, z), c.ancestor(k + 1));
        }
    }

    @Test
    void pushRuleAndUseWindow() {
        // 12.2, q = block scale / body size
        for (double q : new double[]{1.0 / 512, 1.0 / 8, 1, 2}) assertTrue(Aim.mayOperate(q, Aim.Operate.PUSH, false), "push q=" + q);
        for (double q : new double[]{2.01, 4, 8, 64}) assertFalse(Aim.mayOperate(q, Aim.Operate.PUSH, false), "push q=" + q);
        for (double q : new double[]{1.0 / 8, 1, 8}) assertTrue(Aim.mayOperate(q, Aim.Operate.USE, false), "use q=" + q);
        for (double q : new double[]{1.0 / 16, 16}) assertFalse(Aim.mayOperate(q, Aim.Operate.USE, false), "use q=" + q);
        assertTrue(Aim.mayOperate(1, Aim.Operate.SLEEP, true));
        assertFalse(Aim.mayOperate(1, Aim.Operate.SLEEP, false));
    }

    @Test
    void worldCellsOfAnAction() {
        // fine and normal cells: the one world block holding them
        List<int[]> one = Aim.worldCells(new Cell(-3, 17, -9, 8), 0, 0, 0);
        assertEquals(1, one.size());
        assertArrayEquals(new int[]{2, -2, 1}, one.get(0));
        assertArrayEquals(new int[]{5, 6, 7}, Aim.worldCells(new Cell(0, 5, 6, 7), 99, 99, 99).get(0));
        // a 4x block: the world block at the hit point, then its 8 corners
        List<int[]> big = Aim.worldCells(new Cell(2, 1, 0, -1), 5.5, 3.999, -0.2);
        assertEquals(9, big.size());
        assertArrayEquals(new int[]{5, 3, -1}, big.get(0));
        assertArrayEquals(new int[]{4, 0, -4}, big.get(1));
        assertArrayEquals(new int[]{7, 3, -1}, big.get(8));
        // the hit point on a corner block: no duplicate
        assertEquals(8, Aim.worldCells(new Cell(1, 0, 0, 0), 0.5, 0.5, 0.5).size());
        // a hit point outside (rounding on a face) is clamped into the block
        assertArrayEquals(new int[]{7, 0, -4}, Aim.worldCells(new Cell(2, 1, 0, -1), 8.0, -0.001, -4.5).get(0));
    }

    @Test
    void nearestHitWinsTiesGoFiner() {
        double inf = Double.POSITIVE_INFINITY;
        assertTrue(Aim.beats(4.0, -3, inf, 0));
        // nothing hit so far: a hit in a coarse lattice wins too (it used to tie with "infinitely far" and lose as the coarser)
        assertTrue(Aim.beats(4.0, 1, inf, 0));
        assertTrue(Aim.beats(4.0, 3, inf, 0));
        assertTrue(Aim.beats(4.0, 0, inf, 0));
        assertFalse(Aim.beats(inf, -3, inf, 0));
        assertTrue(Aim.beats(3.9, 2, 4.0, -3));
        assertFalse(Aim.beats(4.1, -3, 4.0, 2));
        // the same face through two lattices: the finer one
        assertTrue(Aim.beats(4.0, -3, 4.0, 0));
        assertFalse(Aim.beats(4.0, 0, 4.0, -3));
        assertTrue(Aim.beats(4.0 + 1e-12, -1, 4.0, 0));
        assertFalse(Aim.beats(4.0 - 1e-12, 1, 4.0, 0));
        // a real difference is not a tie
        assertTrue(Aim.beats(4.0 - 1e-6, 1, 4.0, 0));
    }

    @Test
    void outlineArithmetic() {
        // a 1/8 cell at world x = 10.375: base block 10, the shape spans 0.375 .. 0.5 of it
        assertEquals(10, Outlines.base(10.375, 0.0, 0.125));
        assertEquals(0.375, Outlines.relative(10.375, 0.0, 0.125, 10), 0.0);
        assertEquals(0.5, Outlines.relative(10.375, 1.0, 0.125, 10), 0.0);
        // negative coordinates floor downwards
        assertEquals(-3, Outlines.base(-2.5, 0.0, 0.5));
        assertEquals(0.5, Outlines.relative(-2.5, 0.0, 0.5, -3), 0.0);
        // a 4x block: the shape reaches 4 blocks from its base
        assertEquals(4.0, Outlines.relative(8.0, 1.0, 4.0, 8), 0.0);
        // a shape that starts above its cell's corner (a top slab) is based on the block of its own corner
        assertEquals(65, Outlines.base(64.0, 0.5, 2.0));
        assertEquals(0.0, Outlines.relative(64.0, 0.5, 2.0, 65), 0.0);

        assertTrue(Outlines.inTile(-(1L << 23), (1L << 23) - 1));
        assertFalse(Outlines.inTile(1L << 23, 0));
        assertFalse(Outlines.inTile(0, -(1L << 23) - 1));
    }

    /** The cell the client reports for a level position is the cell the server stores it under (tiles, yOffset). */
    @Test
    void clientCellsMatchTheServers() {
        Random r = new Random(9);
        for (int i = 0; i < 50_000; i++) {
            int k = r.nextInt(11) - 5;
            if (k == 0) continue;
            int tile = k < 0 ? r.nextInt(64) - 32 : 0;
            int yOffset = r.nextInt(2049) - 1024;
            int x = r.nextInt(1 << 24) - (1 << 23), y = r.nextInt(4064) - 2032, z = r.nextInt(1 << 24) - (1 << 23);
            LatticeTransform t = LatticeTransform.of(k, tile, -tile, yOffset);
            Cell c = Outlines.cell(t, x, y, z);
            long ax = k < 0 ? ((long) tile << 24) + (1 << 23) + x : x;
            long az = k < 0 ? ((long) -tile << 24) + (1 << 23) + z : z;
            assertEquals(new Cell(k, (int) ax, y + yOffset, (int) az), c);
            // and its world corner is where the transform draws the block
            assertEquals(t.toWorldX(x), Math.scalb((double) c.x(), k), 0.0);
            assertEquals(t.toWorldY(y), Math.scalb((double) c.y(), k), 0.0);
            assertEquals(t.toWorldZ(z), Math.scalb((double) c.z(), k), 0.0);
        }
    }
}
