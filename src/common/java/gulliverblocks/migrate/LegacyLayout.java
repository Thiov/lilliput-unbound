package gulliverblocks.migrate;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Where 1.x content lands in the lattices (DESIGN.md 18, D170-D175). Pure
 * arithmetic, no Minecraft types.
 *
 * 1.x stored blocks smaller than 1 as entries of a "micro host" cell: a
 * position on the cell's 8x8x8 grid and an edge of 1, 2 or 4 grid units
 * (1/8, 1/4, 1/2). Blocks bigger than 1 were a master cell at the minimum
 * corner plus filler cells, 2, 4 or 8 world blocks wide. Neither had to sit
 * on a lattice's grid; lattice cells do.
 */
public final class LegacyLayout {
    /** Grid units per host cell edge. */
    public static final int GRID = 8;

    private LegacyLayout() {}

    /** Edge in grid units of a saved entry size (anything but 2 and 4 is 1, as 1.x read it). */
    public static int microSize(int saved) {
        return saved == 2 || saved == 4 ? saved : 1;
    }

    /** Lattice of a micro entry: edge 1, 2, 4 grid units are lattices -3, -2, -1. */
    public static int microLattice(int size) {
        return size == 4 ? -1 : size == 2 ? -2 : -3;
    }

    public static boolean aligned(int m, int size) {
        return m % size == 0;
    }

    /** Absolute lattice coordinate (lattice {@link #microLattice}) of an aligned entry at grid offset m of host cell coordinate host. */
    public static int microCell(int host, int m, int size) {
        return host * (GRID / size) + m / size;
    }

    /** A micro entry on the host grid. */
    public record Entry(int x, int y, int z, int size) {
        public boolean isAligned() {
            return inside() && aligned(x, size) && aligned(y, size) && aligned(z, size);
        }

        boolean inside() {
            return x >= 0 && y >= 0 && z >= 0 && x + size <= GRID && y + size <= GRID && z + size <= GRID;
        }
    }

    /**
     * Final grid positions of a host's entries, in the order given; null for
     * an entry that fits nowhere. Entries already on their lattice's grid
     * stay; the others move to the nearest free aligned position inside the
     * host (least squared distance; ties: lower y, then z, then x), in
     * order. Entries are assumed not to overlap each other, as 1.x kept them.
     */
    public static Entry[] settle(List<Entry> entries) {
        boolean[] used = new boolean[GRID * GRID * GRID];
        Entry[] out = new Entry[entries.size()];
        for (int i = 0; i < out.length; i++) {
            Entry e = entries.get(i);
            if (e.isAligned() && free(used, e)) {
                out[i] = e;
                mark(used, e);
            }
        }
        for (int i = 0; i < out.length; i++) {
            if (out[i] != null) continue;
            Entry e = entries.get(i), best = null;
            int bestD = Integer.MAX_VALUE;
            for (int y = 0; y < GRID; y += e.size()) {
                for (int z = 0; z < GRID; z += e.size()) {
                    for (int x = 0; x < GRID; x += e.size()) {
                        Entry c = new Entry(x, y, z, e.size());
                        int d = sq(x - e.x()) + sq(y - e.y()) + sq(z - e.z());
                        if (d < bestD && free(used, c)) {
                            best = c;
                            bestD = d;
                        }
                    }
                }
            }
            if (best != null) {
                out[i] = best;
                mark(used, best);
            }
        }
        return out;
    }

    private static int sq(int v) {
        return v * v;
    }

    private static boolean free(boolean[] used, Entry e) {
        for (int y = e.y(); y < e.y() + e.size(); y++)
            for (int z = e.z(); z < e.z() + e.size(); z++)
                for (int x = e.x(); x < e.x() + e.size(); x++) if (used[fluidIndex(x, y, z)]) return false;
        return true;
    }

    private static void mark(boolean[] used, Entry e) {
        for (int y = e.y(); y < e.y() + e.size(); y++)
            for (int z = e.z(); z < e.z() + e.size(); z++)
                for (int x = e.x(); x < e.x() + e.size(); x++) used[fluidIndex(x, y, z)] = true;
    }

    /** Grid units taken by settled entries (index {@link #fluidIndex}). */
    public static boolean[] occupied(Entry[] settled) {
        boolean[] used = new boolean[GRID * GRID * GRID];
        for (Entry e : settled) if (e != null) mark(used, e);
        return used;
    }

    // ------------------------------------------------------------------ micro fluids

    /** Index of a grid unit in a host's fluid arrays, as 1.x had it. */
    public static int fluidIndex(int x, int y, int z) {
        return (y << 6) | (z << 3) | x;
    }

    /** 1.x packed its 512 fluid bytes into 128 ints, low byte first. */
    public static byte[] unpackFluid(int[] packed) {
        byte[] out = new byte[GRID * GRID * GRID];
        for (int i = 0; i < packed.length && i < out.length / 4; i++) {
            int v = packed[i];
            out[i * 4] = (byte) v;
            out[i * 4 + 1] = (byte) (v >> 8);
            out[i * 4 + 2] = (byte) (v >> 16);
            out[i * 4 + 3] = (byte) (v >> 24);
        }
        return out;
    }

    /** The reverse of {@link #unpackFluid} (fixtures and tests). */
    public static int[] packFluid(byte[] fluid) {
        int[] out = new int[fluid.length / 4];
        for (int i = 0; i < out.length; i++) {
            out[i] = (fluid[i * 4] & 0xFF) | ((fluid[i * 4 + 1] & 0xFF) << 8) | ((fluid[i * 4 + 2] & 0xFF) << 16)
                    | ((fluid[i * 4 + 3] & 0xFF) << 24);
        }
        return out;
    }

    /** A 1.x fluid byte: bits 0-3 amount 1..8, 0x10 source, 0x20 falling. */
    public static byte fluidByte(int amount, boolean source, boolean falling) {
        return (byte) ((amount & 0x0F) | (source ? 0x10 : 0) | (falling ? 0x20 : 0));
    }

    /**
     * Vanilla's liquid block level for a 1.x fluid byte, or -1 for an empty
     * unit: 0 for a source, 8 - amount for a flow (1..7), 8 and more when
     * falling. A full unit that isn't a source is a falling column's (8).
     */
    public static int fluidLevel(byte b) {
        int amount = Math.min(b & 0x0F, 8);
        if (amount == 0) return -1;
        if ((b & 0x10) != 0) return 0;
        int level = 8 - amount + ((b & 0x20) != 0 ? 8 : 0);
        return level == 0 ? 8 : level;
    }

    // ------------------------------------------------------------------ big blocks

    /** Lattice cell coordinates (lattice = step). */
    public record BigCell(int x, int y, int z) {
    }

    /**
     * The lattice cells a 1.x big block may become, best first: a master at
     * (x, y, z) of edge 2^step is its own cell when it sits on the lattice's
     * grid; otherwise the up to 8 cells its volume touches, the one sharing
     * the most volume first (ties: lower y, then z, then x).
     */
    public static List<BigCell> bigCells(int x, int y, int z, int step) {
        int n = 1 << step;
        int[] xs = axis(x, step), ys = axis(y, step), zs = axis(z, step);
        record Scored(BigCell cell, long shared) {
        }
        List<Scored> scored = new ArrayList<>();
        for (int cy : ys)
            for (int cz : zs)
                for (int cx : xs) {
                    long shared = (long) overlap(x, cx << step, n) * overlap(y, cy << step, n) * overlap(z, cz << step, n);
                    scored.add(new Scored(new BigCell(cx, cy, cz), shared));
                }
        scored.sort(Comparator.comparingLong(Scored::shared).reversed());
        List<BigCell> out = new ArrayList<>();
        for (Scored s : scored) out.add(s.cell());
        return out;
    }

    private static int[] axis(int v, int step) {
        int c = v >> step;
        return (c << step) == v ? new int[]{c} : new int[]{c, c + 1};
    }

    private static int overlap(int a, int b, int n) {
        return Math.max(0, Math.min(a, b) + n - Math.max(a, b));
    }
}
