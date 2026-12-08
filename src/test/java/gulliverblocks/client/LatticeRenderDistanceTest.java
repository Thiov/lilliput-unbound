package gulliverblocks.client;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The config's latticeRenderDistance (DESIGN.md 19). */
class LatticeRenderDistanceTest {
    @Test
    void fineSectionsBeyondTheDistanceAreLeftOut() {
        // A 1/8 section (2 world blocks wide) 40 blocks east of the camera; limit 2 chunks = 32 blocks.
        assertTrue(LatticeRenderDistance.beyond(-3, 2, 40, 0, 42, 2, 0, 0));
        assertFalse(LatticeRenderDistance.beyond(-3, 3, 40, 0, 42, 2, 0, 0));
        // Measured to the nearest point, horizontally: a section the camera stands in or over is never left out.
        assertFalse(LatticeRenderDistance.beyond(-3, 2, -1, -1, 1, 1, 0, 0));
        assertFalse(LatticeRenderDistance.beyond(-1, 2, 30, 0, 38, 8, 0, 0));
        assertTrue(LatticeRenderDistance.beyond(-1, 2, 30, 30, 38, 38, 0, 0), "diagonal: 42 blocks");
    }

    @Test
    void bigBlocksAreAlwaysDrawn() {
        assertFalse(LatticeRenderDistance.beyond(1, 2, 400, 0, 432, 32, 0, 0));
        assertFalse(LatticeRenderDistance.beyond(0, 2, 400, 0, 416, 16, 0, 0));
    }
}
