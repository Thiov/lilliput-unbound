package gulliverblocks.hands;

import gulliverblocks.lattice.octree.LatticeOctree.Cell;

import java.util.ArrayList;
import java.util.List;

/**
 * The decisions of hands that are pure arithmetic (DESIGN.md 9, 12.2),
 * shared by the server ({@link Hands}) and the client's targeting, and
 * unit-tested: what a mining action takes, which piece a chisel cuts, who
 * may operate what, which world blocks an action touches, which of several
 * ray hits wins.
 */
public final class Aim {
    /** "No chisel in hand" for {@link #mode} and {@link #pieceLattice}. */
    public static final int NO_CUT = Integer.MAX_VALUE;
    /** A body sweeps blocks this many lattices finer than itself and finer (D245: below 1/16 of its size). */
    public static final int SWEEP_GAP = 5;

    private Aim() {}

    // ------------------------------------------------------------------ mining (9.2, 9.4)

    /**
     * What mining a real block of lattice {@code k} takes for a body of
     * lattice {@code ke}. With a chisel cutting at lattice {@code cut} the
     * body acts at the chisel's lattice instead: a divisible coarser block
     * loses the one piece of that lattice, everything else is taken whole;
     * a chisel never sweeps (D124).
     */
    public static Hands.Mode mode(int ke, int cut, int k, boolean divisible) {
        if (cut != NO_CUT) return k <= 0 && k > cut && divisible ? Hands.Mode.CHIP : Hands.Mode.WHOLE;
        // sweeping starts below the handling window (q < 1/16, D245): a normal body mines 1/8 blocks one by one
        if (k <= ke - SWEEP_GAP) return Hands.Mode.SWEEP;
        if (k > ke && k <= 0 && divisible) return Hands.Mode.CHIP;
        return Hands.Mode.WHOLE;
    }

    /** The lattice of the piece a chip takes. */
    public static int pieceLattice(int ke, int cut) {
        return cut != NO_CUT ? cut : ke;
    }

    /** The lattice-k cell containing a world point. */
    public static Cell containing(int k, double x, double y, double z) {
        double inv = Math.scalb(1.0D, -k);
        return new Cell(k, (int) Math.floor(x * inv), (int) Math.floor(y * inv), (int) Math.floor(z * inv));
    }

    /** How far behind a hit face of a lattice-k block "just inside" is. */
    public static double nudge(int k) {
        return Math.scalb(1.0D / 1024.0D, k);
    }

    // ------------------------------------------------------------------ the chisel's cut (9.4)

    /**
     * The next cut lattice of a chisel: one step finer, or coarser when
     * {@code coarser}; past the finest it starts again at 1/2 and past 1/2
     * at the finest. {@code finest} is the tier's limit clamped to the
     * enabled lattices (at most -1).
     */
    public static int nextCut(int current, int finest, boolean coarser) {
        if (finest > -1) return -1;
        int c = Math.max(finest, Math.min(-1, current));
        if (coarser) return c == -1 ? finest : c + 1;
        return c == finest ? -1 : c - 1;
    }

    // ------------------------------------------------------------------ who may operate what (12.2)

    public enum Operate {
        /** levers, buttons, containers, everything else */
        USE,
        /** doors, trapdoors, fence gates: pushed open */
        PUSH,
        /** beds */
        SLEEP
    }

    /**
     * 12.2 with q = block scale / body size: use and menus need
     * 1/8 &lt;= q &lt;= 8; doors, trapdoors and fence gates are pushed and
     * need q &lt;= 2 (no lower limit: a giant's finger still pushes a tiny
     * door, a tiny body can't swing a normal one, D122); beds need the
     * body's own lattice.
     */
    public static boolean mayOperate(double q, Operate what, boolean sameLattice) {
        return switch (what) {
            case PUSH -> q <= 2.0D;
            case SLEEP -> sameLattice;
            case USE -> q >= 0.125D && q <= 8.0D;
        };
    }

    // ------------------------------------------------------------------ what an action touches in the world (D120)

    /**
     * The world blocks an action on {@code taken} is reported for to the
     * loader's events: the world block holding a fine or normal cell; for a
     * big block the world block at the hit point first, then the eight
     * corners of its volume (so a region any larger than the block that
     * overlaps it sees the action).
     */
    public static List<int[]> worldCells(Cell taken, double hx, double hy, double hz) {
        List<int[]> out = new ArrayList<>(9);
        if (taken.k() <= 0) {
            Cell w = taken.ancestor(0);
            out.add(new int[]{w.x(), w.y(), w.z()});
            return out;
        }
        int n = 1 << taken.k();
        int x0 = taken.x() << taken.k(), y0 = taken.y() << taken.k(), z0 = taken.z() << taken.k();
        int x1 = x0 + n - 1, y1 = y0 + n - 1, z1 = z0 + n - 1;
        out.add(new int[]{clamp((int) Math.floor(hx), x0, x1), clamp((int) Math.floor(hy), y0, y1), clamp((int) Math.floor(hz), z0, z1)});
        for (int i = 0; i < 8; i++) {
            int[] c = {(i & 1) == 0 ? x0 : x1, (i & 2) == 0 ? y0 : y1, (i & 4) == 0 ? z0 : z1};
            boolean seen = false;
            for (int[] o : out) seen |= o[0] == c[0] && o[1] == c[1] && o[2] == c[2];
            if (!seen) out.add(c);
        }
        return out;
    }

    private static int clamp(int v, int lo, int hi) {
        return Math.max(lo, Math.min(hi, v));
    }

    // ------------------------------------------------------------------ targeting (9.1)

    /**
     * Whether a ray hit at squared distance {@code d} in lattice {@code k}
     * beats the best so far: the nearest hit wins, ties go to the finer
     * lattice. Distances within one part in 10^9 (and 10^-12 absolute) are a
     * tie: the same face found through two lattices' arithmetic. No hit so
     * far is {@code bestD} infinite: any hit beats it, whatever its lattice
     * (the tolerance of an infinite distance would call everything a tie,
     * and no coarse block could be targeted against the sky).
     */
    public static boolean beats(double d, int k, double bestD, int bestK) {
        if (Double.isInfinite(bestD)) return !Double.isInfinite(d) && !Double.isNaN(d);
        double eps = Math.max(1.0E-12D, Math.max(d, bestD) * 1.0E-9D);
        if (Math.abs(d - bestD) <= eps) return k < bestK;
        return d < bestD;
    }
}
