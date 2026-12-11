package gulliverblocks.client;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The Lattice Wand's floating block (R6 wand, D361-D364). */
class WandLookTest {
    private static final double EPS = 1.0e-9D;

    @Test
    void stepsAreTheDialRelativeToTheHolder() {
        assertEquals(0.0D, WandLook.steps(false, 3, 1.0D), EPS); // unset: the holder's own size
        assertEquals(0.0D, WandLook.steps(false, -3, 0.125D), EPS);
        assertEquals(-3.0D, WandLook.steps(true, -3, 1.0D), EPS); // a normal player placing 1/8 blocks
        assertEquals(0.0D, WandLook.steps(true, -3, 0.125D), EPS); // a 1/8 player placing 1/8 blocks: like a normal one placing normal
        assertEquals(3.0D, WandLook.steps(true, 0, 0.125D), EPS); // a 1/8 player placing normal blocks: giant ones
        assertEquals(1.0D, WandLook.steps(true, 1, Double.NaN), EPS); // no usable holder size: the dial's own
        assertEquals(-Math.log(0.3D) / Math.log(2.0D), WandLook.steps(true, 0, 0.3D), EPS); // Gulliver's in-between sizes
    }

    @Test
    void edgeFollowsTheDialWithinBounds() {
        assertEquals(4.5D, WandLook.edge(0.0D), EPS);
        assertEquals(5.4D, WandLook.edge(1.0D), EPS);
        assertEquals(4.5D / 1.2D / 1.2D / 1.2D, WandLook.edge(-3.0D), EPS); // 1/8: about 2.6 pixels
        assertEquals(4.5D * 1.2D * 1.2D * 1.2D, WandLook.edge(3.0D), EPS); // 8x: 7.8, every step of the default range distinct
        assertEquals(WandLook.MAX, WandLook.edge(4.0D), EPS); // 16x: the bound
        assertEquals(WandLook.MIN, WandLook.edge(-6.0D), EPS);
        for (double s = -5.0D; s < 5.0D; s += 0.25D) assertTrue(WandLook.edge(s) <= WandLook.edge(s + 0.25D)); // never shrinks as the dial grows
        assertEquals(4.0D, WandLook.guiEdge(0.0D), EPS);
        assertEquals(WandLook.GUI_MIN, WandLook.guiEdge(-5.0D), EPS);
        assertEquals(WandLook.GUI_MAX, WandLook.guiEdge(5.0D), EPS);
    }

    @Test
    void turnsBobsAndRepeats() {
        assertEquals(0.0D, WandLook.spin(0.0D), EPS);
        assertEquals(90.0D, WandLook.spin(WandLook.TURN / 4.0D), EPS);
        assertEquals(WandLook.spin(7.0D), WandLook.spin(7.0D + WandLook.TURN), 1.0e-6D);
        assertEquals(WandLook.BOB, WandLook.bob(WandLook.BOB_TICKS / 4.0D), EPS);
        assertEquals(-WandLook.BOB, WandLook.bob(3.0D * WandLook.BOB_TICKS / 4.0D), EPS);
        // the phase keeps both exact across PERIOD
        assertEquals(0.0D, WandLook.PERIOD % WandLook.TURN, EPS);
        assertEquals(0.0D, WandLook.PERIOD % WandLook.BOB_TICKS, EPS);
        assertEquals(0.0D, WandLook.PERIOD % WandLook.TWINKLE, EPS);
        double t = 1.0e8D + 13.25D;
        assertEquals(WandLook.spin(t), WandLook.spin(WandLook.phase(t)), 1.0e-6D);
        assertEquals(WandLook.bob(t), WandLook.bob(WandLook.phase(t)), 1.0e-6D);
        assertEquals(WandLook.GAP + 2.5D, WandLook.lift(5.0D, 0.0D), EPS); // the block's bottom sits GAP above the tip
        // bobbing down never touches the tip
        assertTrue(WandLook.lift(WandLook.MIN, 3.0D * WandLook.BOB_TICKS / 4.0D) - WandLook.MIN / 2.0D > 0.5D);
    }

    @Test
    void pulseAndTwinkle() {
        assertEquals(1.0D, WandLook.pulse(0.0D), EPS);
        assertEquals(0.0D, WandLook.pulse(WandLook.PULSE), EPS);
        assertEquals(0.0D, WandLook.pulse(-1.0D), EPS);
        assertEquals(0.0D, WandLook.pulse(Double.POSITIVE_INFINITY), EPS); // never placed
        assertTrue(WandLook.pulse(2.0D) > WandLook.pulse(4.0D));
        for (double t = 0.0D; t < 64.0D; t += 0.5D) {
            assertTrue(WandLook.twinkle(t) >= 0.55D - EPS && WandLook.twinkle(t) <= 1.0D + EPS);
        }
    }
}
