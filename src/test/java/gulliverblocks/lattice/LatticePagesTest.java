package gulliverblocks.lattice;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The vertical pages of DESIGN.md 5.3 (docs/status/P8-pages.md). */
class LatticePagesTest {
    /** Overworld, Nether/End: min y and height. */
    private static final int OW_MIN = -64, OW_H = 384, NE_MIN = 0, NE_H = 256;

    @Test
    void latticesThatFitOneLevelHaveNoPages() {
        for (int k = -3; k <= 5; k++) assertNull(LatticePages.of(OW_MIN, OW_H, k), "overworld " + k);
        assertNull(LatticePages.of(NE_MIN, NE_H, -3));
        assertNull(LatticePages.of(NE_MIN, NE_H, -1));
    }

    @Test
    void overworldSixteenth() {
        LatticePages p = LatticePages.of(OW_MIN, OW_H, -4);
        assertNotNull(p);
        assertEquals(-1024, p.absMin());
        assertEquals(5120, p.absMax());
        assertEquals(2, p.count());
        assertEquals(3072, p.height());
        assertEquals(-1024, p.pageMin(0));
        assertEquals(2048, p.pageMax(0));
        assertEquals(2048, p.pageMin(1));
        assertEquals(5120, p.pageMax(1));
        assertEquals(-1024 + 1536, p.yOffset(0));
        assertEquals(2048 + 1536, p.yOffset(1));
        assertEquals(-1552, p.levelMinY());
        assertEquals(3104, p.levelHeight());
        // Logical top = the lattice's top (Overworld logical height 384): the whole level, less the
        // last page's top band, which lies above the lattice.
        assertEquals(3104, p.logicalHeight(0, 5120));
        assertEquals(3088, p.logicalHeight(1, 5120));
        assertEquals(0, p.logicalHeight(1, 2032 - 16), "a page wholly above the logical top");
        checkPages(p);
    }

    @Test
    void overworldThirtySecond() {
        LatticePages p = LatticePages.of(OW_MIN, OW_H, -5);
        assertNotNull(p);
        assertEquals(-2048, p.absMin());
        assertEquals(10240, p.absMax());
        assertEquals(4, p.count());
        assertEquals(3072, p.height());
        int[] min = {-2048, 1024, 4096, 7168};
        for (int n = 0; n < 4; n++) {
            assertEquals(min[n], p.pageMin(n), "page " + n);
            assertEquals(min[n] + 3072, p.pageMax(n), "page " + n);
            assertEquals(min[n] + 1536, p.yOffset(n), "page " + n);
        }
        checkPages(p);
    }

    @Test
    void netherAndEndPageToo() {
        LatticePages p4 = LatticePages.of(NE_MIN, NE_H, -4);
        assertNotNull(p4, "4096 is taller than a level (4064)");
        assertEquals(2, p4.count());
        assertEquals(2048, p4.height());
        checkPages(p4);
        LatticePages p5 = LatticePages.of(NE_MIN, NE_H, -5);
        assertNotNull(p5);
        assertEquals(3, p5.count());
        assertEquals(2752, p5.height());
        assertEquals(8192, p5.pageMax(2), "the last page ends at the lattice's top");
        checkPages(p5);
    }

    @Test
    void ids() {
        assertEquals("/p0", LatticePages.idSuffix(0));
        assertEquals("/p3", LatticePages.idSuffix(3));
    }

    /** Invariants every paging must satisfy, checked at every absolute y. */
    private static void checkPages(LatticePages p) {
        String at = "k=" + p.lattice();
        assertEquals(0, p.height() % 32, at + " height multiple of 32 (bands are whole sections)");
        assertTrue(p.height() <= LatticePages.MAX_PAGE, at + " page fits a level with bands");
        assertEquals(0, p.levelMinY() % 16, at);
        assertTrue(p.levelMinY() >= LatticePages.LEVEL_MIN_Y, at + " level bottom within limits");
        assertTrue(p.levelMinY() + p.levelHeight() <= LatticePages.LEVEL_MIN_Y + LatticePages.LEVEL_HEIGHT, at + " level top within limits");
        assertEquals(p.absMin(), p.pageMin(0), at);
        assertEquals(p.absMax(), p.pageMax(p.count() - 1), at + " pages cover the lattice exactly");
        assertTrue(p.pageMin(p.count() - 1) < p.absMax(), at + " no empty page");
        for (int n = 0; n + 1 < p.count(); n++) assertEquals(p.pageMax(n), p.pageMin(n + 1), at + " pages are contiguous");
        assertFalse(p.holds(p.absMin() - 1), at);
        assertFalse(p.holds(p.absMax()), at);
        for (int y = p.absMin(); y < p.absMax(); y++) {
            int n = p.pageOf(y);
            assertTrue(n >= 0 && n < p.count(), at + " y " + y);
            assertTrue(p.owns(n, y), at + " y " + y);
            for (int m = 0; m < p.count(); m++) if (m != n) assertFalse(p.owns(m, y), at + " one owner, y " + y);
            int ly = p.toLevelY(n, y);
            assertEquals(y, p.toAbsY(n, ly), at + " round trip y " + y);
            assertTrue(ly >= -p.height() / 2 && ly < p.height() / 2, at + " own cells in the own range, y " + y);
            assertFalse(p.isBandY(ly), at + " own cell is not a band, y " + y);
            // Band copies: a cell is in a neighbour's band exactly when nearEdge says so.
            int edge = p.nearEdge(n, y);
            for (int m = 0; m < p.count(); m++) {
                if (m == n) continue;
                boolean copied = p.reaches(m, y);
                assertEquals(m == n + edge && edge != 0, copied, at + " band copy of y " + y + " on page " + m);
                if (copied) {
                    int bl = p.toLevelY(m, y);
                    assertTrue(p.isBandY(bl), at + " copy lies in page " + m + "'s band, y " + y);
                    assertTrue(bl >= p.levelMinY() && bl < p.levelMinY() + p.levelHeight(), at + " copy inside the level");
                    assertEquals(y, p.toAbsY(m, bl), at + " band round trip y " + y);
                }
            }
        }
        // Every band row of every page is a copy of exactly the neighbour's border row (or outside the lattice).
        for (int n = 0; n < p.count(); n++) {
            for (int ly = p.levelMinY(); ly < p.levelMinY() + p.levelHeight(); ly++) {
                if (!p.isBandY(ly)) continue;
                assertTrue(p.isBandSection(ly >> 4), at + " band rows are band sections");
                int y = p.toAbsY(n, ly);
                if (!p.holds(y)) continue;
                int owner = p.pageOf(y);
                assertEquals(ly < 0 ? n - 1 : n + 1, owner, at + " band of page " + n + " at level y " + ly);
                assertEquals(ly < 0 ? 1 : -1, p.nearEdge(owner, y), at + " the owner mirrors it, y " + y);
            }
        }
    }

    @Test
    void pageLevelIdsKeepUnpagedTilesAndSeparatePages() {
        // Unpaged tiles keep the ids they had before pages (D102).
        assertEquals("lattice/minecraft/overworld/-3/0_-1", LatticePages.levelPath("minecraft", "overworld", -3, 0, -1, -1));
        // Pages of one tile: one id each, the tile's id plus /p<n>.
        LatticePages p = LatticePages.of(OW_MIN, OW_H, -5);
        assertNotNull(p);
        java.util.Set<String> ids = new java.util.HashSet<>();
        for (int n = 0; n < p.count(); n++) {
            String id = LatticePages.levelPath("minecraft", "overworld", -5, 2, 3, n);
            assertEquals("lattice/minecraft/overworld/-5/2_3/p" + n, id);
            assertTrue(ids.add(id), "page ids differ");
            // The page directory is one below the tile's; its lattice.dat is 6 deep under the lattice root,
            // inside the saved-lattice scan's depth (LatticeLevels.onLevelsCreated walks 7).
            assertEquals(6, id.split("/").length, id);
        }
    }
}
