package gulliverblocks.client;

/**
 * How big a scaled item is drawn (DESIGN.md 10.1; round 5, D260-D263).
 * Pure arithmetic, unit-tested; {@link ScaledItems} applies it.
 *
 * <ul>
 *   <li>A dropped item (and anything not held by a body: item frames,
 *       display entities, thrown items) is drawn at its own size 2^k.</li>
 *   <li>A held item is drawn at {@code item size / body size} relative to
 *       vanilla's hand transform, which already carries the body's size in
 *       third person (Gulliver scales the model) and is body-independent in
 *       first person (the hand is drawn in screen space). Either way the
 *       item ends up at its true size in the world: a 1/8 player's 1/8
 *       sword looks exactly like a normal sword in a normal hand.</li>
 *   <li>Gulliver's own "classic" held-item factor (first person
 *       {@code clamp(1/sqrt(size), 0.35, 2.83)}, third person
 *       {@code 1/sqrt(size)} inside the size-scaled model) assumes every
 *       item is a normal item; with item scales it would double-scale, so
 *       it is divided back out (D261).</li>
 * </ul>
 */
public final class ItemDrawLaw {
    private ItemDrawLaw() {}

    /** Size of lattice k (2^k). */
    public static double size(int k) {
        return Math.scalb(1.0D, k);
    }

    /** What a held item is scaled by relative to vanilla's hand transform: item size / body size. */
    public static float held(double itemSize, double bodySize) {
        if (!(bodySize > 0.0D) || !(itemSize > 0.0D)) return 1.0F;
        return (float) (itemSize / bodySize);
    }

    /** Gulliver's classic first-person factor for a body of this drawn size (gulliver.client.VisualSize.heldItemScale). */
    public static float gulliverFirstPerson(float size) {
        if (!(size > 0.0F)) return 1.0F;
        return Math.max(0.35F, Math.min(2.83F, 1.0F / (float) Math.sqrt(size)));
    }

    /** Gulliver's classic third-person factor inside the size-scaled model (MixinItemInHandLayer.gulliver$adjustItem). */
    public static float gulliverThirdPerson(float size) {
        if (!(size > 0.0F)) return 1.0F;
        return 1.0F / (float) Math.sqrt(size);
    }

    /**
     * What undoes a factor Gulliver applied (1 when it applied none): Gulliver
     * scales only when the drawn size isn't 1 and its "classic" look is on.
     */
    public static float undo(boolean classic, float size, float gulliverFactor) {
        if (!classic || size == 1.0F || !(gulliverFactor > 0.0F)) return 1.0F;
        return 1.0F / gulliverFactor;
    }

    // ---- inventory badge (D262) ---------------------------------------------

    /** The badge text of lattice k: ½ ¼ ⅛ 2 4 8, and 1/16 1/32 16 32 in the experimental range; none for 0. */
    public static String badge(int k) {
        return switch (k) {
            case 0 -> "";
            case -1 -> "½";
            case -2 -> "¼";
            case -3 -> "⅛";
            default -> k < 0 ? "1/" + (1 << -k) : Integer.toString(1 << k);
        };
    }

    /** Smaller than normal: aqua; larger: gold (ARGB, opaque). Distinct from the white count text. */
    public static int badgeColor(int k) {
        return k < 0 ? 0xFF55FFFF : 0xFFFFAA00;
    }

    /** The six scales of the default range get a full-size glyph; the experimental ones are drawn at half size. */
    public static float badgeScale(int k) {
        return Math.abs(k) <= 3 ? 1.0F : 0.5F;
    }
}
