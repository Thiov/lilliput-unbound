package gulliverblocks.item;

import java.util.function.DoubleSupplier;

/**
 * The item laws of DESIGN.md 10.2 and Appendix C as pure numbers, with no
 * Minecraft types: everything depends on the handling ratio
 * {@code r = item scale / user size}, and r = 1 is exactly vanilla.
 * {@link ItemLaws} applies these to the game.
 */
public final class HandlingLaw {
    /** Tolerance for the window edges (sizes are continuous, scales powers of two). */
    private static final double EPS = 1e-9;
    private static final double SQRT2 = Math.sqrt(2.0D);

    private HandlingLaw() {}

    /** r = item scale / user size, with item scale 2^k. */
    public static double ratio(int itemLattice, double userSize) {
        return Math.scalb(1.0D, itemLattice) / Math.max(userSize, 1e-6);
    }

    private static boolean le(double a, double b) {
        return a <= b * (1.0D + EPS);
    }

    /** Can hold: r <= 4 (a crumb of r = 1/32 can still be held). */
    /**
     * The handling ratio the laws use for an item of size {@code itemSize} in a body of size {@code bodySize}
     * (D301, owner, play-test 4: "when tiny, you shouldn't be able to hold anything above size 1"): a body
     * smaller than normal can't hold items bigger than normal (infinite), and an item bigger than it but no
     * bigger than normal works as a normal item does with Gulliver alone (ratio 1); smaller items keep their
     * ratio. Normal and bigger bodies keep the plain ratio and the window of 10.2.
     */
    public static double effective(double itemSize, double bodySize) {
        double body = Math.max(bodySize, 1e-6);
        if (!le(1.0D, body) || body >= 1.0D) {
            // the owner's rule is for small bodies; normal and bigger ones keep the window of 10.2
            if (body >= 1.0D) return itemSize / body;
        }
        if (!le(itemSize, 1.0D)) return Double.POSITIVE_INFINITY;
        return Math.min(1.0D, itemSize / body);
    }

    public static double effective(int itemLattice, double bodySize) {
        return effective(Math.scalb(1.0D, itemLattice), bodySize);
    }

    public static boolean canHold(double r) {
        return le(r, 4.0D);
    }

    /** Can use as a tool, weapon or placeable: 1/16 <= r <= 4. */
    public static boolean canUse(double r) {
        return le(1.0D / 16.0D, r) && le(r, 4.0D);
    }

    /** Needs both hands (offhand empty) from r = 2 on (Appendix C, D52). */
    public static boolean bothHands(double r) {
        return canHold(r) && le(2.0D, r);
    }

    /** Movement multiplier while holding: 0.7 for 2 < r <= 4, else 1 (D52). */
    public static double movement(double r) {
        return canHold(r) && r > 2.0D * (1.0D + EPS) ? 0.7D : 1.0D;
    }

    /** Melee damage multiplier (weapon part, before Gulliver's size-gap rule); 0 when it can't be used. */
    public static double damage(double r) {
        return canUse(r) ? r : 0.0D;
    }

    /** Knockback multiplier (weapon part). */
    public static double knockback(double r) {
        return canUse(r) ? r : 0.0D;
    }

    /** Attack cooldown length multiplier: r for r >= 1, sqrt(r) for r < 1, at least 1/4. */
    public static double cooldown(double r) {
        if (r >= 1.0D) return r;
        return Math.max(0.25D, Math.sqrt(r));
    }

    /** Attack speed multiplier, the inverse of {@link #cooldown}. */
    public static double attackSpeed(double r) {
        return 1.0D / cooldown(r);
    }

    /** Durability wear multiplier per use: r^-2. */
    public static double wear(double r) {
        return 1.0D / (r * r);
    }

    /**
     * Wear of one use of {@code amount} vanilla damage points, rounded
     * stochastically so the expectation is exact: floor(x) plus one with
     * probability frac(x). {@code random} returns values in [0, 1).
     */
    public static int wearPoints(int amount, double r, DoubleSupplier random) {
        if (amount <= 0) return amount;
        return stochastic(amount * wear(r), random);
    }

    /** floor(x), plus one with probability frac(x). */
    public static int stochastic(double x, DoubleSupplier random) {
        if (x <= 0.0D) return 0;
        double f = Math.floor(x);
        double frac = x - f;
        int base = (int) Math.min(f, Integer.MAX_VALUE - 1);
        if (frac < EPS) return base;
        if (frac > 1.0D - EPS) return base + 1;
        return random.getAsDouble() < frac ? base + 1 : base;
    }

    /** Mining speed ratio law (9.2): progress x (s_tool / s_block). */
    public static double mining(double toolSize, double blockSize) {
        return toolSize / blockSize;
    }

    /** Bow and crossbow draw time multiplier: r. */
    public static double drawTime(double r) {
        return r;
    }

    /** Dose ratio D = r^3 (food, potions; 10.3). */
    public static double dose(double r) {
        return r * r * r;
    }

    /** Eating and drinking time multiplier: clamp(r, 1, 4). */
    public static double eatTime(double r) {
        return Math.max(1.0D, Math.min(4.0D, r));
    }

    /** Armor fits when 2^-1/2 <= r <= 2^1/2 (the body's own lattice). */
    public static boolean armorFits(double r) {
        return le(1.0D / SQRT2, r) && le(r, SQRT2);
    }

    /** A shield can be held up when 1/2 <= r <= 2. */
    public static boolean shieldHolds(double r) {
        return le(0.5D, r) && le(r, 2.0D);
    }

    /** A shield blocks only attackers whose size is at most twice its scale. */
    public static boolean shieldBlocks(double shieldSize, double attackerSize) {
        return le(attackerSize, 2.0D * shieldSize);
    }

    /** Elytra, saddles, horse armor, leads: the body within one lattice of the item (1/2 <= r <= 2). */
    public static boolean wearableFits(double r) {
        return le(0.5D, r) && le(r, 2.0D);
    }

    /** Ammo must be within one lattice of its launcher. */
    public static boolean ammoFits(int ammoLattice, int launcherLattice) {
        return Math.abs(ammoLattice - launcherLattice) <= 1;
    }

    /** Portions (10.3): the share of the item one bite takes, min(portion, 1/D). */
    public static double bite(double portion, double dose) {
        return Math.min(portion, 1.0D / dose);
    }
}
