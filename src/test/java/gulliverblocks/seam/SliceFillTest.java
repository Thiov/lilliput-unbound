package gulliverblocks.seam;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** D422: the slices of a coarse fluid follow its surface (amount / 9 of its cell, the whole cell with the same fluid above). */
class SliceFillTest {
    private static final int FULL = Seams.FULL;

    @Test
    void aNormalSourceSeenAtOneEighthIsSevenFullSlicesAndAFilmOfOne() {
        for (int y = 0; y < 7; y++) assertEquals(FULL, Seams.sliceFill(8, false, 3, y));
        // 8/9 of a block is 7 + 1/9 eighths: the top eighth holds 1/9 of its height
        assertEquals(1, Seams.sliceFill(8, false, 3, 7));
    }

    @Test
    void theSameFluidAboveFillsEverySlice() {
        for (int y = 0; y < 8; y++) assertEquals(FULL, Seams.sliceFill(8, true, 3, y));
        for (int y = 0; y < 8; y++) assertEquals(FULL, Seams.sliceFill(3, true, 3, y));
    }

    @Test
    void aTopSliceMoreThanHalfFullIsFull() {
        // at 1/2 the top half of a normal source is 7/9 full, at 1/4 the top quarter 5/9: both feed as sources
        assertEquals(FULL, Seams.sliceFill(8, false, 1, 1));
        assertEquals(FULL, Seams.sliceFill(8, false, 2, 3));
    }

    @Test
    void atOneSixteenthTheSurfaceCutsTheFifteenthSlice() {
        assertEquals(FULL, Seams.sliceFill(8, false, 4, 13));
        assertEquals(2, Seams.sliceFill(8, false, 4, 14));
        assertEquals(0, Seams.sliceFill(8, false, 4, 15));
    }

    @Test
    void flowingFluidEndsAtItsOwnHeight() {
        // amount 4: 4/9 of a block, 3.56 eighths
        assertEquals(FULL, Seams.sliceFill(4, false, 3, 2));
        assertEquals(FULL, Seams.sliceFill(4, false, 3, 3));
        assertEquals(0, Seams.sliceFill(4, false, 3, 4));
        // amount 1: 0.89 eighths, a film of 8 ninths in the bottom slice is more than half
        assertEquals(FULL, Seams.sliceFill(1, false, 3, 0));
        assertEquals(0, Seams.sliceFill(1, false, 3, 1));
        // amount 2 at 1/2: 4/9 of the bottom half, a film
        assertEquals(4, Seams.sliceFill(2, false, 1, 0));
    }
}
