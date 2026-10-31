package gulliverblocks.client;

import org.junit.jupiter.api.Test;

import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Culling across lattices (DESIGN.md 14.2): faces disappear only behind full opaque faces, through any splits. */
class LatticeCullingTest {
    /** A solid block (all faces full), air (none), or a split cell. */
    private record Node(boolean split, boolean full, Node[] children) implements LatticeCulling.Cell {
        static final Node STONE = new Node(false, true, null);
        static final Node AIR = new Node(false, false, null);

        static Node split(Node... c) {
            return new Node(true, false, c);
        }

        @Override
        public boolean faceFull(int face) {
            return full;
        }

        @Override
        public LatticeCulling.Cell child(int index) {
            return children[index];
        }
    }

    @Test
    void childrenOnEachFace() {
        assertArrayEquals(new int[]{0, 1, 4, 5}, LatticeCulling.childrenOnFace(LatticeCulling.DOWN));
        assertArrayEquals(new int[]{2, 3, 6, 7}, LatticeCulling.childrenOnFace(LatticeCulling.UP));
        assertArrayEquals(new int[]{0, 1, 2, 3}, LatticeCulling.childrenOnFace(LatticeCulling.NORTH));
        assertArrayEquals(new int[]{4, 5, 6, 7}, LatticeCulling.childrenOnFace(LatticeCulling.SOUTH));
        assertArrayEquals(new int[]{0, 2, 4, 6}, LatticeCulling.childrenOnFace(LatticeCulling.WEST));
        assertArrayEquals(new int[]{1, 3, 5, 7}, LatticeCulling.childrenOnFace(LatticeCulling.EAST));
        for (int f = 0; f < 6; f++) assertEquals(f, LatticeCulling.opposite(LatticeCulling.opposite(f)));
    }

    @Test
    void designExamples() {
        // A 1/8 face pressed against a normal stone (seen through its cover's slice) is culled.
        assertTrue(LatticeCulling.hidden(LatticeCulling.EAST, Node.STONE));
        // Against air it is drawn.
        assertFalse(LatticeCulling.hidden(LatticeCulling.EAST, Node.AIR));
        // A normal face against a split cell is culled only if the aggregate face is full:
        // half-full split (lower half stone): its west face is not full, its bottom face is.
        Node lowerHalf = Node.split(Node.STONE, Node.STONE, Node.AIR, Node.AIR, Node.STONE, Node.STONE, Node.AIR, Node.AIR);
        assertFalse(LatticeCulling.hidden(LatticeCulling.EAST, lowerHalf));
        assertTrue(LatticeCulling.hidden(LatticeCulling.UP, lowerHalf));
        assertFalse(LatticeCulling.hidden(LatticeCulling.DOWN, lowerHalf));
        // A face of stone children one level deeper still counts.
        Node deep = Node.split(lowerHalf, lowerHalf, Node.AIR, Node.AIR, lowerHalf, lowerHalf, Node.AIR, Node.AIR);
        assertTrue(LatticeCulling.hidden(LatticeCulling.UP, deep));
        assertFalse(LatticeCulling.hidden(LatticeCulling.EAST, deep));
    }

    @Test
    void neverCullsAVisibleFace() {
        // Random trees: hidden() must equal "every finest cell touching the face is full".
        Random r = new Random(5);
        for (int i = 0; i < 20_000; i++) {
            Node n = random(r, 3);
            for (int f = 0; f < 6; f++) assertEquals(reference(n, f), LatticeCulling.faceFull(n, f));
        }
    }

    private static Node random(Random r, int depth) {
        int pick = r.nextInt(depth == 0 ? 2 : 3);
        if (pick == 0) return Node.STONE;
        if (pick == 1) return Node.AIR;
        Node[] c = new Node[8];
        for (int i = 0; i < 8; i++) c[i] = random(r, depth - 1);
        return Node.split(c);
    }

    /** Samples the face on a 16 x 16 grid of points and asks the tree at each. */
    private static boolean reference(Node n, int face) {
        for (int a = 0; a < 16; a++)
            for (int b = 0; b < 16; b++)
                if (!fullAt(n, face, (a + 0.5) / 16, (b + 0.5) / 16)) return false;
        return true;
    }

    private static boolean fullAt(Node n, int face, double u, double v) {
        if (!n.split()) return n.full();
        int axisBit = switch (face) {
            case LatticeCulling.DOWN, LatticeCulling.UP -> 1;
            case LatticeCulling.NORTH, LatticeCulling.SOUTH -> 2;
            default -> 0;
        };
        int side = (face & 1) == 1 ? 1 : 0;
        int[] other = axisBit == 0 ? new int[]{1, 2} : axisBit == 1 ? new int[]{0, 2} : new int[]{0, 1};
        int ub = u >= 0.5 ? 1 : 0, vb = v >= 0.5 ? 1 : 0;
        int idx = side << axisBit | ub << other[0] | vb << other[1];
        return fullAt((Node) n.child(idx), face, (u * 2) % 1.0, (v * 2) % 1.0);
    }

    @Test
    void levelOfDetail() {
        // A 1/8 cell 100 blocks away on a 1080 px screen at 70 degrees: 0.125 * 1080 / (200 * 0.7) = 0.96 px.
        assertTrue(LatticeCulling.belowOnePixel(-3, 100, 1080, 70));
        assertFalse(LatticeCulling.belowOnePixel(-3, 50, 1080, 70));
        assertFalse(LatticeCulling.belowOnePixel(0, 500, 1080, 70));
        assertFalse(LatticeCulling.belowOnePixel(-5, 0, 1080, 70));
    }

    @Test
    void composedLight() {
        assertEquals(14, ComposedLight.block(6, 14));
        assertEquals(6, ComposedLight.block(6, 0));
        assertEquals(0, ComposedLight.sky(15, 0));
        assertEquals(12, ComposedLight.sky(12, 15));
    }
}
