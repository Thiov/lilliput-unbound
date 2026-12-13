package gulliverblocks.client;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** How big scaled items are drawn (round 5, D260-D263). */
class ItemDrawLawTest {
    private static final float EPS = 1.0e-6F;

    @Test
    void heldIsGulliversSquareRootLawOnTheRatio() {
        // D285: sqrt(item size / body size); first person within Gulliver's 0.35..2.83
        assertEquals(1.0F, ItemDrawLaw.held(ItemDrawLaw.size(-3), 0.125D, true), EPS); // a 1/8 sword in a 1/8 hand: vanilla
        assertEquals(0.353553F, ItemDrawLaw.held(ItemDrawLaw.size(-3), 1.0D, true), 1.0e-5F); // a 1/8 block in a normal hand
        assertEquals(2.828427F, ItemDrawLaw.held(1.0D, 0.125D, true), 1.0e-5F); // a normal item at 1/8: Gulliver's own look
        assertEquals(2.83F, ItemDrawLaw.held(1.0D, 1.0D / 32.0D, true), EPS); // first-person limit
        assertEquals(5.656854F, ItemDrawLaw.held(1.0D, 1.0D / 32.0D, false), 1.0e-5F); // no limit in third person
        assertEquals((float) Math.sqrt(0.25D / 0.3D), ItemDrawLaw.held(0.25D, 0.3D, false), EPS);
        assertEquals(1.0F, ItemDrawLaw.held(1.0D, 1.0D, true), 0.0F);
        assertEquals(1.0F, ItemDrawLaw.held(0.125D, 0.0D, true), 0.0F);
        assertEquals(1.0F, ItemDrawLaw.held(0.125D, Double.NaN, false), 0.0F);
    }

    @Test
    void proportionalIsTheTrueRatio() {
        // D467: with Gulliver's "proportional" look an item is drawn at its true size next to the body, without limits
        assertEquals(8.0F, ItemDrawLaw.heldTrueSize(1.0D, 0.125D), 0.0F);
        assertEquals(1.0F, ItemDrawLaw.heldTrueSize(0.125D, 0.125D), 0.0F);
        assertEquals(0.125F, ItemDrawLaw.heldTrueSize(0.125D, 1.0D), 0.0F);
        assertEquals(0.5F, ItemDrawLaw.heldTrueSize(1.0D, 2.0D), 0.0F);
        assertEquals(1.0F, ItemDrawLaw.heldTrueSize(1.0D, 0.0D), 0.0F);
        assertEquals(1.0F, ItemDrawLaw.heldTrueSize(Double.NaN, 1.0D), 0.0F);
    }

    @Test
    void sizesArePowersOfTwo() {
        for (int k = -5; k <= 5; k++) assertEquals(Math.pow(2.0D, k), ItemDrawLaw.size(k), 0.0D);
    }

    @Test
    void gulliverClassicFactorsMatchGulliver() {
        // gulliver.client.VisualSize.heldItemScale: 1/sqrt(size) held to 0.35..2.83.
        assertEquals(2.828427F, ItemDrawLaw.gulliverFirstPerson(0.125F), 1.0e-5F);
        assertEquals(2.83F, ItemDrawLaw.gulliverFirstPerson(1.0F / 32.0F), EPS);
        assertEquals(0.35F, ItemDrawLaw.gulliverFirstPerson(32.0F), EPS);
        assertEquals(1.0F, ItemDrawLaw.gulliverFirstPerson(1.0F), EPS);
        assertEquals(1.0F, ItemDrawLaw.gulliverFirstPerson(0.0F), EPS);
        assertEquals(2.0F, ItemDrawLaw.gulliverThirdPerson(0.25F), EPS);
    }

    @Test
    void normalItemsLookAsWithGulliverAlone() {
        for (float size : new float[] {1.0F / 32.0F, 0.125F, 0.3F, 0.5F, 2.0F, 8.0F, 32.0F}) {
            // First person: our factor x Gulliver's undo x Gulliver's own = Gulliver's classic factor.
            float g1 = ItemDrawLaw.gulliverFirstPerson(size);
            float ours = ItemDrawLaw.held(1.0D, size, true) * ItemDrawLaw.undo(true, size, g1);
            assertEquals(g1, ours * g1, 1.0e-5F, "first person at size " + size);
            // Third person likewise.
            float g3 = ItemDrawLaw.gulliverThirdPerson(size);
            float third = ItemDrawLaw.held(1.0D, size, false) * ItemDrawLaw.undo(true, size, g3);
            assertEquals(g3, third * g3, 1.0e-5F, "third person at size " + size);
        }
        // Gulliver draws nothing extra at size 1 or in its "proportional" mode: nothing to undo.
        assertEquals(1.0F, ItemDrawLaw.undo(true, 1.0F, 1.0F), 0.0F);
        assertEquals(1.0F, ItemDrawLaw.undo(false, 0.125F, 2.83F), 0.0F);
    }

    @Test
    void badges() {
        String[] expected = {"1/32", "1/16", "⅛", "¼", "½", "", "2", "4", "8", "16", "32"};
        for (int k = -5; k <= 5; k++) assertEquals(expected[k + 5], ItemDrawLaw.badge(k), "k " + k);
        // The default range gets full-size glyphs; the experimental one half-size marks.
        for (int k = -3; k <= 3; k++) assertEquals(1.0F, ItemDrawLaw.badgeScale(k), 0.0F);
        for (int k : new int[] {-5, -4, 4, 5}) assertEquals(0.5F, ItemDrawLaw.badgeScale(k), 0.0F);
        // Smaller and larger read apart at a glance, and neither is the white of the count.
        assertNotEquals(ItemDrawLaw.badgeColor(-1), ItemDrawLaw.badgeColor(1));
        for (int k : new int[] {-1, 1}) {
            int c = ItemDrawLaw.badgeColor(k);
            assertTrue((c >>> 24) == 0xFF && (c & 0xFFFFFF) != 0xFFFFFF, "badge colour " + Integer.toHexString(c));
        }
        // An item too big to hold (D315): a red badge, "1" for a normal item, and a translucent red shade.
        assertEquals("1", ItemDrawLaw.badge(0, true));
        assertEquals("2", ItemDrawLaw.badge(1, true));
        assertEquals("", ItemDrawLaw.badge(0, false));
        for (int k : new int[] {-1, 0, 1}) assertEquals(ItemDrawLaw.TOO_BIG_COLOR, ItemDrawLaw.badgeColor(k, true));
        assertNotEquals(ItemDrawLaw.TOO_BIG_COLOR, ItemDrawLaw.badgeColor(-1, false));
        assertNotEquals(ItemDrawLaw.TOO_BIG_COLOR, ItemDrawLaw.badgeColor(1, false));
        int a = ItemDrawLaw.TOO_BIG_TINT >>> 24;
        assertTrue(a > 0 && a < 0xFF, "the shade lets the item show through");
    }
}
