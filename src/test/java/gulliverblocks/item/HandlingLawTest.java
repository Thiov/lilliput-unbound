package gulliverblocks.item;

import org.junit.jupiter.api.Test;

import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The rows of DESIGN.md Appendix C that still apply (r up to 1, D310), the holding law (D310) and the windows of 10.2. */
class HandlingLawTest {
    private static final double E = 1e-3;

    /** One Appendix C row: r, hold, use, damage, attack speed, wear, draw, dose. */
    private static void row(double r, boolean hold, boolean use, double damage, double speed, double wear, double draw, double dose) {
        String at = "r=" + r;
        assertEquals(hold, HandlingLaw.canHold(r), at + " hold");
        assertEquals(use, HandlingLaw.canUse(r), at + " use");
        assertEquals(dose, HandlingLaw.dose(r), dose * 1e-9, at + " dose");
        if (!use) {
            assertEquals(0.0D, HandlingLaw.damage(r), at + " no damage");
            return;
        }
        assertEquals(damage, HandlingLaw.damage(r), E, at + " damage");
        assertEquals(damage, HandlingLaw.knockback(r), E, at + " knockback");
        assertEquals(speed, HandlingLaw.attackSpeed(r), 0.01D, at + " attack speed");
        assertEquals(wear, HandlingLaw.wear(r), wear * 1e-9, at + " wear");
        assertEquals(draw, HandlingLaw.drawTime(r), E, at + " draw");
    }

    @Test
    void appendixC() {
        row(1.0 / 32, true, false, 0, 0, 0, 0, 1.0 / 32768);
        row(1.0 / 16, true, true, 0.0625, 4, 256, 0.0625, 1.0 / 4096);
        row(1.0 / 8, true, true, 0.125, 2.83, 64, 0.125, 1.0 / 512);
        row(1.0 / 4, true, true, 0.25, 2, 16, 0.25, 1.0 / 64);
        row(1.0 / 2, true, true, 0.5, 1.41, 4, 0.5, 1.0 / 8);
        row(1, true, true, 1, 1, 1, 1, 1);
        // an item the body can't hold has an infinite effective ratio: inert
        row(Double.POSITIVE_INFINITY, false, false, 0, 0, 0, 0, Double.POSITIVE_INFINITY);
    }

    @Test
    void holdingLawIsRelative() {
        // the owner's rule (D310): a body holds items up to 8 times its own size, at every size
        assertTrue(HandlingLaw.holds(1.0, 0.125) && !HandlingLaw.holds(2.0, 0.125), "1/8 holds normal, not 2x");
        assertTrue(HandlingLaw.holds(2.0, 0.25) && !HandlingLaw.holds(4.0, 0.25), "1/4 holds 2x, not 4x");
        assertTrue(HandlingLaw.holds(4.0, 0.5) && !HandlingLaw.holds(8.0, 0.5), "1/2 holds 4x, not 8x");
        assertTrue(HandlingLaw.holds(8.0, 1.0) && !HandlingLaw.holds(16.0, 1.0), "normal holds 8x, not 16x");
        assertTrue(HandlingLaw.holds(16.0, 2.0) && !HandlingLaw.holds(32.0, 2.0), "2x holds 16x, not 32x");
        assertTrue(HandlingLaw.holds(0.5, 1.0 / 16) && !HandlingLaw.holds(1.0, 1.0 / 16), "1/16 holds 1/2, not normal");
        assertTrue(HandlingLaw.holds(0.25, 1.0 / 32) && !HandlingLaw.holds(0.5, 1.0 / 32), "1/32 holds 1/4, not 1/2");
        assertTrue(HandlingLaw.holds(2.0, 0.3) && !HandlingLaw.holds(4.0, 0.3), "a size-0.3 body holds up to 2.4: 2x, not 4x");
        // the biggest lattice a body holds
        assertEquals(0, HandlingLaw.largestHeld(0.125));
        assertEquals(2, HandlingLaw.largestHeld(0.5));
        assertEquals(3, HandlingLaw.largestHeld(1.0));
        assertEquals(4, HandlingLaw.largestHeld(2.0));
        assertEquals(-1, HandlingLaw.largestHeld(1.0 / 16));
        assertEquals(1, HandlingLaw.largestHeld(0.3));
    }

    @Test
    void effectiveRatio() {
        // between the body's size and 8 times it: a normal item in a Gulliver tiny's hand, ratio 1
        assertEquals(1.0, HandlingLaw.effective(1.0, 0.125), 1e-12);
        assertEquals(1.0, HandlingLaw.effective(0.25, 0.125), 1e-12);
        assertEquals(1.0, HandlingLaw.effective(8.0, 1.0), 1e-12);
        assertEquals(1.0, HandlingLaw.effective(4.0, 0.5), 1e-12);
        // smaller items keep their ratio
        assertEquals(0.125, HandlingLaw.effective(0.125, 1.0), 1e-12);
        assertEquals(0.5, HandlingLaw.effective(-1, 1.0), 1e-12);
        // bigger than 8 times the body: can't be held, inert
        assertEquals(Double.POSITIVE_INFINITY, HandlingLaw.effective(2.0, 0.125));
        assertEquals(Double.POSITIVE_INFINITY, HandlingLaw.effective(4, 1.0));
        assertFalse(HandlingLaw.canUse(HandlingLaw.effective(2.0, 0.125)));
        assertTrue(HandlingLaw.canUse(HandlingLaw.effective(1.0, 0.125)));
        // use keeps its lower bound: a 1/32 item in a normal hand is only held
        assertTrue(HandlingLaw.canHold(HandlingLaw.effective(-5, 1.0)));
        assertFalse(HandlingLaw.canUse(HandlingLaw.effective(-5, 1.0)));
        assertTrue(HandlingLaw.canUse(HandlingLaw.effective(-4, 1.0)));
    }

    @Test
    void ratioFromLatticeAndSize() {
        assertEquals(1.0D, HandlingLaw.ratio(0, 1.0D), 1e-12);
        assertEquals(8.0D, HandlingLaw.ratio(0, 0.125D), 1e-12);
        assertEquals(0.125D, HandlingLaw.ratio(-3, 1.0D), 1e-12);
        assertEquals(1.0D, HandlingLaw.ratio(-3, 0.125D), 1e-12);
        // 10.2: a size-0.3 body using a 1/4 item has r = 0.83
        assertEquals(0.833D, HandlingLaw.ratio(-2, 0.3D), 1e-3);
    }

    @Test
    void cooldownIsCappedAtFourTimesFaster() {
        assertEquals(0.25D, HandlingLaw.cooldown(1.0 / 64), 1e-12);
        assertEquals(1.0D, HandlingLaw.cooldown(1), 1e-12);
    }

    @Test
    void stochasticWearHasTheExactExpectation() {
        Random rnd = new Random(7);
        long sum = 0;
        int n = 200_000;
        for (int i = 0; i < n; i++) sum += HandlingLaw.wearPoints(1, 2.0D, rnd::nextDouble);
        assertEquals(0.25D, sum / (double) n, 0.005D);
        assertEquals(64, HandlingLaw.wearPoints(1, 0.125D, rnd::nextDouble));
        assertEquals(1, HandlingLaw.wearPoints(1, 1.0D, rnd::nextDouble));
        assertEquals(0, HandlingLaw.wearPoints(0, 0.125D, rnd::nextDouble));
    }

    @Test
    void miningRatioLaw() {
        assertEquals(1.0D, HandlingLaw.mining(1, 1), 1e-12);
        assertEquals(8.0D, HandlingLaw.mining(1, 0.125), 1e-12);
        assertEquals(0.125D, HandlingLaw.mining(0.125, 1), 1e-12);
    }

    @Test
    void fitWindows() {
        // armor and gliders by the plain ratio, the body's own lattice only (D313): 1/8 armor on a 1/8 body, not 1/4 or normal
        assertTrue(HandlingLaw.armorFits(HandlingLaw.ratio(-3, 0.125)));
        assertFalse(HandlingLaw.armorFits(HandlingLaw.ratio(-2, 0.125)));
        assertFalse(HandlingLaw.armorFits(HandlingLaw.ratio(0, 0.125)));
        assertTrue(HandlingLaw.armorFits(1));
        assertTrue(HandlingLaw.armorFits(Math.sqrt(2)));
        assertFalse(HandlingLaw.armorFits(2));
        assertFalse(HandlingLaw.armorFits(0.5));
        assertFalse(HandlingLaw.armorFits(8));
        assertFalse(HandlingLaw.armorFits(1.0 / 8));
        assertTrue(HandlingLaw.shieldHolds(0.5));
        assertTrue(HandlingLaw.shieldHolds(2));
        assertFalse(HandlingLaw.shieldHolds(4));
        assertTrue(HandlingLaw.shieldBlocks(1, 2));
        assertFalse(HandlingLaw.shieldBlocks(0.125, 1));
        assertTrue(HandlingLaw.wearableFits(2));
        assertFalse(HandlingLaw.wearableFits(4));
        assertTrue(HandlingLaw.ammoFits(-3, -2));
        assertFalse(HandlingLaw.ammoFits(-3, -1));
    }

    @Test
    void portions() {
        // a 1/8 body eats a normal apple as with Gulliver alone (D310): ratio 1, D = 1, one bite takes the whole apple
        double d = HandlingLaw.dose(HandlingLaw.effective(0, 0.125));
        assertEquals(1.0, HandlingLaw.bite(1.0, d), 1e-12);
        // a normal body eats a 1/8 apple whole: effect x 1/512
        double crumbs = HandlingLaw.dose(HandlingLaw.effective(-3, 1.0));
        assertEquals(1.0 / 512, crumbs, 1e-12);
        assertEquals(1.0, HandlingLaw.bite(1.0, crumbs), 1e-12);
        assertEquals(0.3, HandlingLaw.bite(0.3, 1.0), 1e-12);
    }
}
