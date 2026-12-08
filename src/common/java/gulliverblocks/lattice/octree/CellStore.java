package gulliverblocks.lattice.octree;

/**
 * Storage behind the lattice octree: one grid per lattice k, cell edge
 * 2^k world blocks, aligned to the world origin. Coordinates are absolute
 * lattice coordinates, so cell (x, y, z) of lattice k covers world
 * [x * 2^k, (x + 1) * 2^k) on every axis, and the parent of a cell is
 * (x >> 1, y >> 1, z >> 1) one lattice up.
 *
 * What a stored value means depends on the lattice (DESIGN.md 4 and 20, D15):
 * <ul>
 * <li>k &gt; 0: air means "not owned here"; anything else is a real big block.</li>
 * <li>k = 0 (the world): the split marker, the cover marker, or a real block (air included).</li>
 * <li>k &lt; 0: the split marker, or a real block when the parent cell is split;
 *     a cell whose parent is not split is covered and holds air.</li>
 * </ul>
 * The octree logic ({@link LatticeOctree}) is written once against this
 * interface; the game implements it over real levels and the tests over maps.
 */
public interface CellStore<S> {
    /** Finest enabled lattice (negative). */
    int minLattice();

    /** Coarsest enabled lattice (positive). */
    int maxLattice();

    /** Stored value, {@link #air()} where nothing is stored. Never loads or creates anything for a read of air. */
    S get(int k, int x, int y, int z);

    /** Trusted write that bypasses the ownership guard. */
    void set(int k, int x, int y, int z, S state, Write kind);

    /** Whether the cell can be stored (inside its lattice level's height and the level bound). */
    boolean inRange(int k, int x, int y, int z);

    /**
     * Visits stored cells of lattice k that intersect a world box. For
     * k != 0 every stored non-air cell is visited; for k = 0 at least every
     * marker (split or cover) is visited.
     */
    void forEachStored(int k, Box world, Visitor<S> visitor);

    /**
     * Whether a world cell that is not split yet may become split (the game's budget of split cells per
     * chunk, DESIGN.md 19). Asked before anything is changed.
     */
    default boolean maySplitWorldCell(int x, int y, int z) {
        return true;
    }

    S air();

    S split();

    S cover();

    boolean isAir(S state);

    boolean isSplit(S state);

    boolean isCover(S state);

    /** Can be cut into 8 octants of the same state (air, fluid sources, plain full cubes). */
    boolean divisible(S state);

    /** May be overwritten by a placement that isn't forced (air, fluids, grass...). */
    boolean replaceable(S state);

    /** The value two siblings are compared by when joining (all kinds of air are one). */
    default S canonical(S state) {
        return isAir(state) ? air() : state;
    }

    /** Why a cell is written; the game maps this to block update flags. */
    enum Write {
        /** A physical change: neighbours are told, the block reacts as when placed or removed. */
        PLACE,
        /** Only the representation changes (split, join, clearing a replaced subtree): no updates, no drops. */
        STRUCTURE
    }

    @FunctionalInterface
    interface Visitor<S> {
        void visit(int x, int y, int z, S state);
    }

    /** World-block box, min inclusive, max exclusive. */
    record Box(int minX, int minY, int minZ, int maxX, int maxY, int maxZ) {
        public static Box ofCell(int k, int x, int y, int z) {
            if (k >= 0) {
                int s = 1 << k;
                return new Box(x << k, y << k, z << k, (x << k) + s, (y << k) + s, (z << k) + s);
            }
            int sh = -k;
            return new Box(x >> sh, y >> sh, z >> sh, (x >> sh) + 1, (y >> sh) + 1, (z >> sh) + 1);
        }

        public Box union(Box o) {
            return new Box(Math.min(minX, o.minX), Math.min(minY, o.minY), Math.min(minZ, o.minZ),
                    Math.max(maxX, o.maxX), Math.max(maxY, o.maxY), Math.max(maxZ, o.maxZ));
        }

        public Box inflate(int by) {
            return new Box(minX - by, minY - by, minZ - by, maxX + by, maxY + by, maxZ + by);
        }

        public boolean isEmpty() {
            return maxX <= minX || maxY <= minY || maxZ <= minZ;
        }

        /** First cell of lattice k touching the box, per axis. */
        public static int cellMin(int k, int worldMin) {
            return k >= 0 ? worldMin >> k : worldMin << -k;
        }

        /** Last cell of lattice k touching the box (inclusive), per axis. */
        public static int cellMax(int k, int worldMaxExclusive) {
            return k >= 0 ? (worldMaxExclusive - 1) >> k : (worldMaxExclusive << -k) - 1;
        }
    }
}
