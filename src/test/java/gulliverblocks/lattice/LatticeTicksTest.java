package gulliverblocks.lattice;

import gulliverblocks.lattice.LatticeTicks.Budget;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The random-tick budget of a lattice (DESIGN.md 19). */
class LatticeTicksTest {
    private static final long MS = 1_000_000L;

    @Test
    void chunksRunUntilTheBudgetIsSpent() {
        Budget b = new Budget();
        long now = 0;
        // 4 ms per chunk against 10 ms: three chunks start (0, 4 and 8 ms spent), the fourth doesn't.
        for (int i = 0; i < 3; i++) {
            assertTrue(b.begin(1, now, 10 * MS), "chunk " + i);
            now += 4 * MS;
            b.end(now);
        }
        assertEquals(12 * MS, b.spent());
        assertFalse(b.begin(1, now, 10 * MS));
        assertFalse(b.begin(1, now, 10 * MS));
    }

    @Test
    void theNextTickStartsFresh() {
        Budget b = new Budget();
        assertTrue(b.begin(1, 0, 10 * MS));
        b.end(50 * MS);
        assertFalse(b.begin(1, 50 * MS, 10 * MS));
        assertTrue(b.begin(2, 60 * MS, 10 * MS));
        assertEquals(0, b.spent());
    }

    @Test
    void zeroMeansNoLimit() {
        Budget b = new Budget();
        long now = 0;
        for (int i = 0; i < 100; i++) {
            assertTrue(b.begin(1, now, 0));
            now += 100 * MS;
            b.end(now);
        }
    }

    @Test
    void anEndWithoutABeginCountsNothing() {
        Budget b = new Budget();
        b.end(5 * MS);
        assertEquals(0, b.spent());
        assertTrue(b.begin(1, 0, 10 * MS));
        b.end(3 * MS);
        b.end(9 * MS); // a second end of the same chunk
        assertEquals(3 * MS, b.spent());
        // A refused chunk's end (the tick was cancelled, but be safe) adds nothing either.
        assertTrue(b.begin(1, 3 * MS, 10 * MS));
        b.end(20 * MS);
        assertFalse(b.begin(1, 20 * MS, 10 * MS));
        b.end(90 * MS);
        assertEquals(20 * MS, b.spent());
    }

    @Test
    void skippedChunksAreReportedAtMostEveryInterval() {
        Budget b = new Budget();
        assertEquals(0, b.report(1, 600), "nothing skipped, nothing to report");
        assertTrue(b.begin(1, 0, MS));
        b.end(2 * MS);
        assertFalse(b.begin(1, 2 * MS, MS));
        assertFalse(b.begin(1, 2 * MS, MS));
        assertEquals(2, b.report(1, 600));
        assertFalse(b.begin(1, 2 * MS, MS));
        assertEquals(0, b.report(100, 600), "too soon");
        assertEquals(1, b.report(601, 600));
        assertEquals(0, b.report(2000, 600));
    }
}
