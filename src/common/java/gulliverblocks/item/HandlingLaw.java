package gulliverblocks.item;

import java.util.function.DoubleSupplier;

/**
 * The item laws of DESIGN.md 10.2 and Appendix C as pure numbers, with no
 * Minecraft types: everything depends on the handling ratio
 * {@code r = item scale / user size}, and r = 1 is exactly vanilla.
 * {@link ItemLaws} applies these to the game.
 *
 * <p>One relative holding law for every size (D310, owner, play-test 6: "a 1/8 player can hold size 1
 * items/blocks, nothing more than that; take that as a general rule for everything"): a body holds,
 * carries and uses items up to {@link #HOLD} = 8 times its own size. An item between the body's size and
 * that limit works as a normal item does in a Gulliver tiny's hand (ratio 1: no damage, cooldown, wear,
 * eating time or dose bonus or penalty, no two-handed rule or slowness); a smaller item keeps its ratio
 * (use down to {@link #USE_MIN}); a bigger one is inert (D311). Armor and gliders are not held: they fit by
 * the plain ratio ({@link #armorFits}, D313).
 */
public final class HandlingLaw {
    /** Tolerance for the window edges (sizes are continuous, scales powers of two). */
    private static final double EPS = 1e-9;
    private static final double SQRT2 = Math.sqrt(2.0D);
    /** A body holds, carries and uses items up to this many times its own size (D310). */
    public static final double HOLD = 8.0D;
    /** The smallest ratio an item can still be used at; a smaller crumb can only be held (10.2). */
    public static final double USE_MIN = 1.0D / 16.0D;

    private HandlingLaw() {}

    /** The plain ratio r = item scale / user size, with item scale 2^k. */
    public static double ratio(int itemLattice, double userSize) {
        return Math.scalb(1.0D, itemLattice) / Math.max(userSize, 1e-6);
    }

    private static boolean le(double a, double b) {
        return a <= b * (1.0D + EPS);
    }

    /** Whether a body of size {@code bodySize} can hold (and carry) an item of size {@code itemSize}: item &lt;= 8 x body (D310). */
    public static boolean holds(double itemSize, double bodySize) {
        return le(itemSize, HOLD * Math.max(bodySize, 1e-6));
    }

    /** The biggest lattice a body of this size can hold: floor(log2(8 x size)), e.g. 0 for a 1/8 body, 3 for a normal one. */
    public static int largestHeld(double bodySize) {
        double limit = HOLD * Math.max(bodySize, 1e-6);
        return (int) Math.floor(Math.log(limit) / Math.log(2.0D) + 1e-9);
    }

    /**
     * The handling ratio the stat laws use for an item of size {@code itemSize} in a body of size
     * {@code bodySize} (D310): infinite for an item the body can't hold (more than 8 times its size), 1 for
     * one between the body's size and that limit, else the plain ratio (a smaller item).
     */
    public static double effective(double itemSize, double bodySize) {
        double body = Math.max(bodySize, 1e-6);
        if (!holds(itemSize, body)) return Double.POSITIVE_INFINITY;
        return Math.min(1.0D, itemSize / body);
    }

    public static double effective(int itemLattice, double bodySize) {
        return effective(Math.scalb(1.0D, itemLattice), bodySize);
    }

    /** Can hold, for a handling ratio (plain or effective): r &lt;= 8 (a crumb of r = 1/32 can still be held). */
    public static boolean canHold(double r) {
        return le(r, HOLD);
    }

    /** Can use as a tool, weapon, placeable, food or shield: 1/16 &lt;= r, and held. */
    public static boolean canUse(double r) {
        return le(USE_MIN, r) && canHold(r);
    }

    /** Melee damage multiplier (weapon part, before Gulliver's size-gap rule); 0 when it can't be used. */
    public static double damage(double r) {
        return canUse(r) ? r : 0.0D;
    }

    /** Knockback multiplier (weapon part). */
    public static double knockback(double r) {
        return canUse(r) ? r : 0.0D;
    }

    /** Attack cooldown length multiplier: r for r &gt;= 1, sqrt(r) for r &lt; 1, at least 1/4 (effective ratios are at most 1). */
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

    /** Armor and gliders fit when 2^-1/2 &lt;= r &lt;= 2^1/2 for the plain ratio (the body's own lattice, D313). */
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

    /** Saddles, horse and wolf armor, leads: the body within one lattice of the item (1/2 &lt;= r &lt;= 2, plain ratio). */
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
