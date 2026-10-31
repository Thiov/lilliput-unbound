package gulliverblocks.item;

import org.junit.jupiter.api.Test;

import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Every row of DESIGN.md Appendix C, plus the windows of 10.2. */
class HandlingLawTest {
    private static final double E = 1e-3;

    /** One Appendix C row: r, hold, use, both hands, slow, damage, attack speed, wear, draw, dose. */
    private static void row(double r, boolean hold, boolean use, boolean both, boolean slow,
                            double damage, double speed, double wear, double draw, double dose) {
        String at = "r=" + r;
        assertEquals(hold, HandlingLaw.canHold(r), at + " hold");
        assertEquals(use, HandlingLaw.canUse(r), at + " use");
        assertEquals(both, HandlingLaw.bothHands(r), at + " both hands");
        assertEquals(slow ? 0.7D : 1.0D, HandlingLaw.movement(r), E, at + " movement");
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
        row(1.0 / 32, true, false, false, false, 0, 0, 0, 0, 1.0 / 32768);
        row(1.0 / 16, true, true, false, false, 0.0625, 4, 256, 0.0625, 1.0 / 4096);
        row(1.0 / 8, true, true, false, false, 0.125, 2.83, 64, 0.125, 1.0 / 512);
        row(1.0 / 4, true, true, false, false, 0.25, 2, 16, 0.25, 1.0 / 64);
        row(1.0 / 2, true, true, false, false, 0.5, 1.41, 4, 0.5, 1.0 / 8);
        row(1, true, true, false, false, 1, 1, 1, 1, 1);
        row(2, true, true, true, false, 2, 0.5, 0.25, 2, 8);
        row(4, true, true, true, true, 4, 0.25, 0.0625, 4, 64);
        row(8, false, false, false, false, 0, 0, 0, 0, 512);
        row(16, false, false, false, false, 0, 0, 0, 0, 4096);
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
        assertEquals(4.0D, HandlingLaw.cooldown(4), 1e-12);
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
        // a 1/8 body bites a normal apple: D = 512, one bite takes 1/512, effect x1
        double d = HandlingLaw.dose(HandlingLaw.ratio(0, 0.125));
        assertEquals(1.0 / 512, HandlingLaw.bite(1.0, d), 1e-12);
        // a normal body eats a 1/8 apple whole: effect x 1/512
        double crumbs = HandlingLaw.dose(HandlingLaw.ratio(-3, 1.0));
        assertEquals(1.0, HandlingLaw.bite(1.0, crumbs), 1e-12);
        assertEquals(0.3, HandlingLaw.bite(0.3, 1.0), 1e-12);
        assertEquals(4.0, HandlingLaw.eatTime(8), 1e-12);
        assertEquals(1.0, HandlingLaw.eatTime(0.125), 1e-12);
        assertEquals(2.0, HandlingLaw.eatTime(2), 1e-12);
    }
}
