package gulliverblocks.client;

/**
 * Face culling and level-of-detail decisions across lattices (DESIGN.md
 * 14.2), as pure functions over an abstract cell so they are unit-tested
 * without a client.
 *
 * A face is hidden only by a neighbour that is opaque over the whole face:
 * a real block whose face is full and opaque, the slice of a covering block
 * (a 1/8 face pressed against a normal stone), or a split cell whose
 * aggregate face is full, which holds when every child touching that face
 * is itself opaque there (recursively). Anything else leaves the face drawn,
 * so culling can only remove faces nobody can see.
 *
 * Child index convention: bit 0 = x, bit 1 = y, bit 2 = z (1 = upper half).
 */
public final class LatticeCulling {
    private LatticeCulling() {}

    /** What a neighbour cell presents on the face turned towards us. */
    public interface Cell {
        /** A split cell (its look is its children's). */
        boolean split();

        /** For a cell that is not split: whether it is opaque over its whole face on side {@code face}. */
        boolean faceFull(int face);

        /** For a split cell: child 0..7. */
        Cell child(int index);
    }

    /** Faces: 0 down (-y), 1 up (+y), 2 north (-z), 3 south (+z), 4 west (-x), 5 east (+x), as vanilla's Direction. */
    public static final int DOWN = 0, UP = 1, NORTH = 2, SOUTH = 3, WEST = 4, EAST = 5;

    public static int opposite(int face) {
        return face ^ 1;
    }

    /** The four children of a cell that touch its face {@code face}. */
    public static int[] childrenOnFace(int face) {
        int bit = switch (face) {
            case DOWN, UP -> 1;
            case NORTH, SOUTH -> 2;
            default -> 0;
        };
        boolean upper = (face & 1) == 1;
        int[] out = new int[4];
        int n = 0;
        for (int i = 0; i < 8; i++) if (((i >> bit) & 1) == (upper ? 1 : 0)) out[n++] = i;
        return out;
    }

    /** Whether {@code c} is opaque over the whole of its face {@code face}, looking through splits. */
    public static boolean faceFull(Cell c, int face) {
        if (!c.split()) return c.faceFull(face);
        for (int i : childrenOnFace(face)) if (!faceFull(c.child(i), face)) return false;
        return true;
    }

    /**
     * Whether a block's face on side {@code face} is hidden by its neighbour
     * there: the neighbour's opposite face must be full (seen through any
     * splits).
     */
    public static boolean hidden(int face, Cell neighbour) {
        return faceFull(neighbour, opposite(face));
    }

    /**
     * Level of detail (14.2): a lattice-k cell at {@code distance} world blocks
     * covers fewer than one pixel when 2^k * screenHeight / (2 * distance *
     * tan(fov / 2)) &lt; 1; such sections are drawn as impostors.
     */
    public static boolean belowOnePixel(int k, double distance, int screenHeightPx, double fovDegrees) {
        if (distance <= 0) return false;
        double pixels = Math.scalb(1.0D, k) * screenHeightPx / (2.0D * distance * Math.tan(Math.toRadians(fovDegrees) / 2.0D));
        return pixels < 1.0D;
    }
}
