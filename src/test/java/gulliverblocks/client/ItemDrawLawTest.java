package gulliverblocks.client;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** How big scaled items are drawn (round 5, D260-D263). */
class ItemDrawLawTest {
    private static final float EPS = 1.0e-6F;

    @Test
    void heldIsItemSizeOverBodySize() {
        // A 1/8 player's 1/8 sword: exactly vanilla.
        assertEquals(1.0F, ItemDrawLaw.held(ItemDrawLaw.size(-3), 0.125D), EPS);
        // A normal player's 1/8 block: a tiny block in a normal hand.
        assertEquals(0.125F, ItemDrawLaw.held(ItemDrawLaw.size(-3), 1.0D), EPS);
        // A 1/8 player's normal item: 8x in its hand (r = 8, which the laws don't let it hold).
        assertEquals(8.0F, ItemDrawLaw.held(ItemDrawLaw.size(0), 0.125D), EPS);
        // Continuous Gulliver sizes: a size-0.3 body with a 1/4 item.
        assertEquals(0.25F / 0.3F, ItemDrawLaw.held(0.25D, 0.3D), EPS);
        // Normal items in normal hands are untouched; nonsense sizes never scale.
        assertEquals(1.0F, ItemDrawLaw.held(1.0D, 1.0D), 0.0F);
        assertEquals(1.0F, ItemDrawLaw.held(0.125D, 0.0D), 0.0F);
        assertEquals(1.0F, ItemDrawLaw.held(0.125D, Double.NaN), 0.0F);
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
    void undoingGulliverLeavesTheTrueSize() {
        for (float size : new float[] {1.0F / 32.0F, 0.125F, 0.3F, 0.5F, 2.0F, 8.0F, 32.0F}) {
            // First person: our factor x Gulliver's = item size / body size, whatever the clamp.
            float g1 = ItemDrawLaw.gulliverFirstPerson(size);
            float ours = ItemDrawLaw.held(size, size) * ItemDrawLaw.undo(true, size, g1);
            assertEquals(1.0F, ours * g1, 1.0e-5F, "first person at size " + size);
            // Third person: inside the model scaled by size, the item's world size is the item's own.
            float g3 = ItemDrawLaw.gulliverThirdPerson(size);
            float tiny = ItemDrawLaw.held(0.125D, size) * ItemDrawLaw.undo(true, size, g3);
            assertEquals(0.125F, size * g3 * tiny, 1.0e-5F, "third person at size " + size);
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
    }
}
