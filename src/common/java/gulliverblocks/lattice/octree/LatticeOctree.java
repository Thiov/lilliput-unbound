package gulliverblocks.lattice.octree;

import gulliverblocks.lattice.octree.CellStore.Box;
import gulliverblocks.lattice.octree.CellStore.Write;

import java.util.ArrayList;
import java.util.List;

/**
 * The ownership octree of DESIGN.md section 4, over any {@link CellStore}.
 *
 * Every point of space has exactly one owner: one real cell of one lattice.
 * Walking the cells that contain a point from the coarsest lattice down,
 * the stored values read "not owned" (air) on the coarse lattices, then one
 * real cell, then covered cells below it; at lattice 0 and finer, the chain
 * from the world down to the owner consists of split markers. Splits never
 * stay joinable (coalescing keeps the tree minimal), and the world is the
 * root for fine content: nothing ever coalesces above lattice 0.
 *
 * All operations run on the server thread and finish before they return.
 */
public final class LatticeOctree<S> {
    public enum Kind {
        /** The cell holds a real block of its own lattice (air included). */
        REAL,
        /** The cell's volume belongs to finer lattices (a split cell, or a coarse cell without a big block). */
        SPLIT,
        /** The cell lies inside a real block of a coarser lattice ({@link Info#owner}). */
        COVERED,
        /** The stored data contradicts the ownership invariant here. */
        BROKEN
    }

    public record Cell(int k, int x, int y, int z) {
        public Cell ancestor(int j) {
            int sh = j - k;
            return new Cell(j, x >> sh, y >> sh, z >> sh);
        }

        public Cell child(int i) {
            return new Cell(k - 1, (x << 1) | (i & 1), (y << 1) | ((i >> 1) & 1), (z << 1) | ((i >> 2) & 1));
        }

        public Box box() {
            return Box.ofCell(k, x, y, z);
        }
    }

    /** What a cell is: its kind, the cell that owns its volume (itself when real) and that owner's state. */
    public record Info<S>(Kind kind, Cell owner, S state, String problem) {
    }

    private final CellStore<S> s;

    public LatticeOctree(CellStore<S> store) {
        this.s = store;
    }

    public CellStore<S> store() {
        return s;
    }

    // ------------------------------------------------------------------ queries

    public Info<S> classify(int k, int x, int y, int z) {
        Cell cell = new Cell(k, x, y, z);
        for (int j = s.maxLattice(); j >= Math.max(k + 1, 1); j--) {
            Cell a = cell.ancestor(j);
            S st = get(a);
            if (!s.isAir(st)) {
                if (s.isSplit(st) || s.isCover(st)) return broken(a, st, "marker stored in a coarse lattice");
                return new Info<>(Kind.COVERED, a, st, null);
            }
        }
        if (k > 0) {
            S st = get(cell);
            if (s.isAir(st)) return new Info<>(Kind.SPLIT, cell, st, null);
            if (s.isSplit(st) || s.isCover(st)) return broken(cell, st, "marker stored in a coarse lattice");
            return new Info<>(Kind.REAL, cell, st, null);
        }
        for (int j = 0; j > k; j--) {
            Cell a = cell.ancestor(j);
            S st = get(a);
            if (s.isSplit(st)) continue;
            if (s.isCover(st)) return broken(a, st, "cover without a coarse owner");
            return new Info<>(Kind.COVERED, a, st, null);
        }
        S st = get(cell);
        if (s.isSplit(st)) {
            if (k == s.minLattice()) return broken(cell, st, "split at the finest lattice");
            return new Info<>(Kind.SPLIT, cell, st, null);
        }
        if (s.isCover(st)) return broken(cell, st, k == 0 ? "cover without a coarse owner" : "cover stored in a fine lattice");
        return new Info<>(Kind.REAL, cell, st, null);
    }

    private Info<S> broken(Cell at, S st, String why) {
        return new Info<>(Kind.BROKEN, at, st, why + " at " + at);
    }

    /** The big block (k &gt; 0) whose volume contains this cell, or null. */
    public Cell coarseOwner(Cell cell) {
        for (int j = s.maxLattice(); j >= Math.max(cell.k() + 1, 1); j--) {
            Cell a = cell.ancestor(j);
            if (!s.isAir(get(a))) return a;
        }
        return null;
    }

    /** A split cell (k &lt;= 0) whose 8 children are equal, divisible real blocks. */
    public boolean joinable(Cell cell) {
        if (cell.k() > 0 || cell.k() - 1 < s.minLattice()) return false;
        S first = null;
        for (int i = 0; i < 8; i++) {
            S st = get(cell.child(i));
            if (s.isSplit(st) || s.isCover(st) || !s.divisible(st)) return false;
            S c = s.canonical(st);
            if (first == null) first = c;
            else if (!first.equals(c)) return false;
        }
        return true;
    }

    // ------------------------------------------------------------------ operations

    /** Why {@link #place} refuses to split one more world cell. */
    public static final String SPLIT_CAP = "this chunk holds as many split blocks as allowed (maxSplitCellsPerChunk)";

    /**
     * Places a block of lattice k into a cell (air removes). The cell is made
     * real first: covering split chains are extended by splitting divisible
     * coarser blocks (air splits trivially); big blocks need their whole
     * volume. Without force, only replaceable content is overwritten.
     *
     * @return null when done, else why it was refused (nothing changed then)
     */
    public String place(int k, int x, int y, int z, S state, boolean force) {
        if (k < s.minLattice() || k > s.maxLattice()) return "lattice " + k + " is not enabled";
        if (s.isSplit(state) || s.isCover(state)) return "markers can't be placed";
        if (!s.inRange(k, x, y, z)) return "outside the range of lattice " + k;
        if (k > 0) return placeBig(new Cell(k, x, y, z), state, force);

        Cell target = new Cell(k, x, y, z);
        Info<S> info = classify(k, x, y, z);
        switch (info.kind()) {
            case BROKEN -> {
                return "ownership is broken here (" + info.problem() + "); run verify";
            }
            case COVERED -> {
                Cell owner = info.owner();
                if (!force) {
                    if (owner.k() > 0) return "inside a " + scaleName(owner.k()) + " block";
                    if (!s.divisible(info.state())) return "inside an indivisible " + scaleName(owner.k()) + " block";
                    if (!s.replaceable(info.state())) return "occupied";
                }
            }
            case SPLIT -> {
                if (!force && !subtreeReplaceable(target)) return "occupied by finer blocks";
            }
            case REAL -> {
                if (!force && !s.replaceable(info.state())) return "occupied";
            }
        }

        if (k < 0) {
            Cell worldCell = target.ancestor(0);
            if (!s.isSplit(get(worldCell)) && !s.maySplitWorldCell(worldCell.x(), worldCell.y(), worldCell.z())) return SPLIT_CAP;
        }
        if (info.kind() == Kind.COVERED && info.owner().k() > 0) removeBig(info.owner());
        for (int j = 0; j > k; j--) {
            Cell a = target.ancestor(j);
            S st = get(a);
            if (s.isSplit(st)) continue;
            if (!s.divisible(st)) {
                // Only reachable with force: the indivisible block goes whole.
                set(a, s.air(), Write.PLACE);
                st = s.air();
            }
            split(a, st);
        }
        S cur = get(target);
        if (s.isSplit(cur)) clearSubtree(target);
        set(target, state, Write.PLACE);
        if (k < 0) coalesce(target);
        return null;
    }

    /** Empties a cell at lattice k, whatever is there (chips divisible coarser blocks, takes indivisible ones whole). */
    public String remove(int k, int x, int y, int z) {
        return place(k, x, y, z, s.air(), true);
    }

    private String placeBig(Cell cell, S state, boolean force) {
        int k = cell.k();
        Box vol = cell.box();
        if (!s.inRange(0, vol.minX(), vol.minY(), vol.minZ())
                || !s.inRange(0, vol.maxX() - 1, vol.maxY() - 1, vol.maxZ() - 1)) {
            return "a " + scaleName(k) + " block there would leave the world";
        }
        List<Cell> coarser = new ArrayList<>();
        for (int j = s.maxLattice(); j > k; j--) {
            Cell a = cell.ancestor(j);
            if (!s.isAir(get(a))) {
                if (!force) return "inside a " + scaleName(j) + " block";
                coarser.add(a);
            }
        }
        S cur = get(cell);
        if (!s.isAir(cur) && coarser.isEmpty()) {
            if (s.isSplit(cur) || s.isCover(cur)) return "ownership is broken here; run verify";
            if (!force && !s.replaceable(cur)) return "occupied";
            if (s.isAir(state)) removeBig(cell);
            else set(cell, state, Write.PLACE);
            return null;
        }

        List<Cell> inner = new ArrayList<>();
        for (int j = k - 1; j >= 1; j--) {
            int jj = j;
            String[] refused = new String[1];
            s.forEachStored(j, vol, (x, y, z, st) -> {
                if (refused[0] != null || s.isAir(st)) return;
                if (!force && !s.replaceable(st)) refused[0] = "occupied by a " + scaleName(jj) + " block";
                inner.add(new Cell(jj, x, y, z));
            });
            if (refused[0] != null) return refused[0];
        }
        if (!force) {
            for (int wx = vol.minX(); wx < vol.maxX(); wx++) {
                for (int wy = vol.minY(); wy < vol.maxY(); wy++) {
                    for (int wz = vol.minZ(); wz < vol.maxZ(); wz++) {
                        S st = s.get(0, wx, wy, wz);
                        if (s.isCover(st)) continue; // part of an inner big block, checked above
                        if (s.isSplit(st)) {
                            if (!subtreeReplaceable(new Cell(0, wx, wy, wz))) return "occupied by finer blocks";
                        } else if (!s.replaceable(st)) {
                            return "occupied";
                        }
                    }
                }
            }
        }

        for (Cell c : coarser) removeBig(c);
        if (!s.isAir(get(cell))) removeBig(cell);
        for (Cell c : inner) removeBig(c);
        boolean clearing = s.isAir(state);
        for (int wx = vol.minX(); wx < vol.maxX(); wx++) {
            for (int wy = vol.minY(); wy < vol.maxY(); wy++) {
                for (int wz = vol.minZ(); wz < vol.maxZ(); wz++) {
                    Cell w = new Cell(0, wx, wy, wz);
                    S st = get(w);
                    if (s.isSplit(st)) clearSubtree(w);
                    if (clearing) {
                        if (!s.isAir(st)) set(w, s.air(), Write.PLACE);
                    } else {
                        set(w, s.cover(), Write.PLACE);
                    }
                }
            }
        }
        if (!clearing) set(cell, state, Write.PLACE);
        return null;
    }

    /** Removes a big block; its world cells become air. */
    public void removeBig(Cell big) {
        set(big, s.air(), Write.PLACE);
        Box vol = big.box();
        for (int wx = vol.minX(); wx < vol.maxX(); wx++) {
            for (int wy = vol.minY(); wy < vol.maxY(); wy++) {
                for (int wz = vol.minZ(); wz < vol.maxZ(); wz++) {
                    if (s.isCover(s.get(0, wx, wy, wz))) s.set(0, wx, wy, wz, s.air(), Write.PLACE);
                }
            }
        }
    }

    /** Splits a real cell (k &lt;= 0) whose state is divisible: 8 children of that state, the cell becomes split. */
    public void split(Cell cell, S state) {
        for (int i = 0; i < 8; i++) set(cell.child(i), state, Write.STRUCTURE);
        set(cell, s.split(), Write.STRUCTURE);
    }

    /** Joins a joinable split cell back into one block. */
    public void join(Cell cell) {
        S state = s.canonical(get(cell.child(0)));
        for (int i = 0; i < 8; i++) set(cell.child(i), s.air(), Write.STRUCTURE);
        set(cell, state, Write.STRUCTURE);
    }

    /** After a change at a fine cell: joins its ancestors while they are joinable (never above lattice 0). */
    public void coalesce(Cell changed) {
        Cell p = changed;
        while (p.k() < 0) {
            p = p.ancestor(p.k() + 1);
            if (!s.isSplit(get(p)) || !joinable(p)) return;
            join(p);
        }
    }

    /** Clears everything below a split cell (the cell itself stays split). */
    public void clearSubtree(Cell cell) {
        if (cell.k() - 1 < s.minLattice()) return;
        for (int i = 0; i < 8; i++) {
            Cell c = cell.child(i);
            S st = get(c);
            if (s.isSplit(st)) clearSubtree(c);
            if (!s.isAir(st)) set(c, s.air(), Write.STRUCTURE);
        }
    }

    public boolean subtreeReplaceable(Cell cell) {
        if (cell.k() - 1 < s.minLattice()) return true;
        for (int i = 0; i < 8; i++) {
            Cell c = cell.child(i);
            S st = get(c);
            if (s.isSplit(st)) {
                if (!subtreeReplaceable(c)) return false;
            } else if (!s.replaceable(st)) {
                return false;
            }
        }
        return true;
    }

    /** Empties a world box at every lattice: big blocks touching it go whole, finer content inside it goes. */
    public void clearBox(Box box) {
        for (int k = s.maxLattice(); k >= 1; k--) {
            int kk = k;
            List<Cell> big = new ArrayList<>();
            s.forEachStored(k, box, (x, y, z, st) -> {
                if (!s.isAir(st)) big.add(new Cell(kk, x, y, z));
            });
            for (Cell c : big) removeBig(c);
        }
        for (int wx = box.minX(); wx < box.maxX(); wx++) {
            for (int wy = box.minY(); wy < box.maxY(); wy++) {
                for (int wz = box.minZ(); wz < box.maxZ(); wz++) {
                    if (!s.inRange(0, wx, wy, wz)) continue;
                    S st = s.get(0, wx, wy, wz);
                    if (s.isSplit(st)) clearSubtree(new Cell(0, wx, wy, wz));
                    if (!s.isAir(st)) s.set(0, wx, wy, wz, s.air(), Write.PLACE);
                }
            }
        }
    }

    // ------------------------------------------------------------------ repair

    /**
     * Repairs the tree after something other than this class overwrote a
     * marker. The new block stands: a lost split takes its subtree with it,
     * a lost world cover takes its big block (the other covers become air).
     */
    public void repairOverwritten(Cell cell, boolean wasSplit) {
        S now = get(cell);
        if (s.isSplit(now) || s.isCover(now)) return; // remarked since
        if (wasSplit) {
            clearSubtree(cell);
            return;
        }
        if (cell.k() != 0) return;
        Cell owner = coarseOwner(cell);
        if (owner != null) removeBig(owner);
    }

    public void repairOverwrittenWorldCell(int x, int y, int z, boolean wasSplit) {
        repairOverwritten(new Cell(0, x, y, z), wasSplit);
    }

    // ------------------------------------------------------------------ verification

    /** Every violation of the ownership invariant among cells touching the box. */
    public List<String> verify(Box box) {
        List<String> out = new ArrayList<>();
        for (int k = 1; k <= s.maxLattice(); k++) {
            int kk = k;
            s.forEachStored(k, box, (x, y, z, st) -> checkBig(new Cell(kk, x, y, z), st, out));
        }
        s.forEachStored(0, box, (x, y, z, st) -> {
            Cell w = new Cell(0, x, y, z);
            if (s.isCover(st)) {
                if (coarseOwner(w) == null) out.add("cover without a coarse owner at " + w);
            } else if (s.isSplit(st)) {
                if (coarseOwner(w) != null) out.add("split inside a big block at " + w);
                checkSplit(w, out);
            }
        });
        for (int k = -1; k >= s.minLattice(); k--) {
            int kk = k;
            s.forEachStored(k, box, (x, y, z, st) -> {
                if (s.isAir(st)) return;
                Cell c = new Cell(kk, x, y, z);
                boolean parentSplit = s.isSplit(get(c.ancestor(kk + 1)));
                if (s.isCover(st)) {
                    // A materialized cover (the shell, D36) belongs only on a covered cell.
                    if (parentSplit) out.add("cover on an owned cell at " + c);
                    return;
                }
                if (!parentSplit) out.add("stale " + st + " under a parent that isn't split at " + c);
                if (s.isSplit(st)) checkSplit(c, out);
            });
        }
        return out;
    }

    private void checkSplit(Cell c, List<String> out) {
        if (c.k() == s.minLattice()) {
            out.add("split at the finest lattice at " + c);
            return;
        }
        if (joinable(c)) out.add("joinable split (coalescing missed) at " + c);
        for (int i = 0; i < 8; i++) {
            if (s.isCover(get(c.child(i)))) out.add("cover under a split at " + c.child(i));
        }
    }

    private void checkBig(Cell big, S st, List<String> out) {
        if (s.isAir(st)) return;
        if (s.isSplit(st) || s.isCover(st)) {
            out.add("marker stored in a coarse lattice at " + big);
            return;
        }
        for (int j = s.maxLattice(); j > big.k(); j--) {
            if (!s.isAir(get(big.ancestor(j)))) out.add("big blocks overlap at " + big + " and " + big.ancestor(j));
        }
        Box vol = big.box();
        for (int j = big.k() - 1; j >= 1; j--) {
            int jj = j;
            s.forEachStored(j, vol, (x, y, z, inner) -> {
                if (!s.isAir(inner)) out.add("big blocks overlap at " + big + " and " + new Cell(jj, x, y, z));
            });
        }
        for (int wx = vol.minX(); wx < vol.maxX(); wx++) {
            for (int wy = vol.minY(); wy < vol.maxY(); wy++) {
                for (int wz = vol.minZ(); wz < vol.maxZ(); wz++) {
                    if (!s.isCover(s.get(0, wx, wy, wz))) out.add("world cell (" + wx + " " + wy + " " + wz + ") of " + big + " isn't covered");
                }
            }
        }
    }

    /** Stored real cells and splits per lattice in a box: {k, real, split} rows from min to max. */
    public int[][] stats(Box box) {
        int n = s.maxLattice() - s.minLattice() + 1;
        int[][] rows = new int[n][3];
        for (int k = s.minLattice(); k <= s.maxLattice(); k++) {
            int[] row = rows[k - s.minLattice()];
            row[0] = k;
            s.forEachStored(k, box, (x, y, z, st) -> {
                if (s.isSplit(st)) row[2]++;
                else if (!s.isAir(st) && !s.isCover(st)) row[1]++;
            });
        }
        return rows;
    }

    public static String scaleName(int k) {
        return k >= 0 ? (1 << k) + "x" : "1/" + (1 << -k);
    }

    private S get(Cell c) {
        return s.get(c.k(), c.x(), c.y(), c.z());
    }

    private void set(Cell c, S state, Write kind) {
        s.set(c.k(), c.x(), c.y(), c.z(), state, kind);
    }
}
