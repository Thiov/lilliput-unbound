package gulliverblocks.lattice.octree;

import gulliverblocks.lattice.octree.CellStore.Box;
import gulliverblocks.lattice.octree.LatticeOctree.Cell;
import gulliverblocks.lattice.octree.LatticeOctree.Info;
import gulliverblocks.lattice.octree.LatticeOctree.Kind;
import gulliverblocks.lattice.octree.MapStore.T;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

/** The ownership octree (DESIGN.md 4 and 21.5) on an in-memory store. */
class LatticeOctreeTest {
    private static final Box REGION = new Box(0, 0, 0, 16, 16, 16);

    private static MapStore store() {
        return new MapStore(-3, 3, -16, 48);
    }

    private static void assertValid(LatticeOctree<T> tree, Box box) {
        List<String> v = tree.verify(box);
        if (!v.isEmpty()) fail(v.size() + " violations, first: " + v.subList(0, Math.min(5, v.size())));
    }

    @Test
    void tinyTorchInAirSplitsTheChainAndCoalescesBack() {
        MapStore s = store();
        LatticeOctree<T> t = new LatticeOctree<>(s);
        assertNull(t.place(-3, 5, 9, 2, T.TORCH, false));
        assertEquals(T.SPLIT, s.get(0, 0, 1, 0));
        assertEquals(T.SPLIT, s.get(-1, 1, 2, 0));
        assertEquals(T.SPLIT, s.get(-2, 2, 4, 1));
        assertEquals(T.TORCH, s.get(-3, 5, 9, 2));
        assertEquals(Kind.REAL, t.classify(-3, 5, 9, 2).kind());
        assertEquals(Kind.SPLIT, t.classify(0, 0, 1, 0).kind());
        assertValid(t, REGION);

        assertNotNull(t.place(-3, 5, 9, 2, T.AIR, false), "a torch isn't replaceable");
        assertNull(t.remove(-3, 5, 9, 2));
        for (int k = -3; k <= 3; k++) assertEquals(0, s.storedCount(k), "lattice " + k + " left data behind");
        assertValid(t, REGION);
    }

    @Test
    void sameBlockAtFinerScaleIsANoOp() {
        MapStore s = store();
        LatticeOctree<T> t = new LatticeOctree<>(s);
        s.set(0, 3, 3, 3, T.STONE, CellStore.Write.PLACE);
        // Not replaceable without force ...
        assertNotNull(t.place(-3, 24, 24, 24, T.STONE, false));
        // ... and with force the eighths coalesce straight back into the stone.
        assertNull(t.place(-3, 24, 24, 24, T.STONE, true));
        assertEquals(T.STONE, s.get(0, 3, 3, 3));
        for (int k = -3; k <= -1; k++) assertEquals(0, s.storedCount(k));
        assertValid(t, REGION);
    }

    @Test
    void chippingAndRefilling() {
        MapStore s = store();
        LatticeOctree<T> t = new LatticeOctree<>(s);
        s.set(0, 1, 1, 1, T.STONE, CellStore.Write.PLACE);
        assertNull(t.place(-3, 8, 8, 8, T.AIR, true));
        assertEquals(T.SPLIT, s.get(0, 1, 1, 1));
        assertEquals(7, countReal(s, -1, T.STONE));
        assertEquals(7, countReal(s, -2, T.STONE));
        assertEquals(7, countReal(s, -3, T.STONE));
        Info<T> stone = t.classify(-3, 15, 15, 15);
        assertEquals(Kind.COVERED, stone.kind());
        assertEquals(-1, stone.owner().k());
        assertValid(t, REGION);

        assertNull(t.place(-3, 8, 8, 8, T.STONE, false), "the chipped hole is air, so it can be refilled");
        assertEquals(T.STONE, s.get(0, 1, 1, 1));
        for (int k = -3; k <= -1; k++) assertEquals(0, s.storedCount(k));
    }

    @Test
    void indivisibleBlocksRefuseFinerContent() {
        MapStore s = store();
        LatticeOctree<T> t = new LatticeOctree<>(s);
        s.set(0, 2, 2, 2, T.CHEST, CellStore.Write.PLACE);
        assertNotNull(t.place(-2, 8, 8, 8, T.TORCH, false));
        assertEquals(T.CHEST, s.get(0, 2, 2, 2));
        assertNull(t.place(-2, 8, 8, 8, T.TORCH, true));
        assertEquals(T.TORCH, s.get(-2, 8, 8, 8));
        assertValid(t, REGION);
    }

    @Test
    void bigBlocksCoverTheirVolume() {
        MapStore s = store();
        LatticeOctree<T> t = new LatticeOctree<>(s);
        assertNull(t.place(1, 2, 2, 2, T.STONE, false));
        for (int x = 4; x < 6; x++) for (int y = 4; y < 6; y++) for (int z = 4; z < 6; z++) assertEquals(T.COVER, s.get(0, x, y, z));
        assertEquals(Kind.COVERED, t.classify(0, 5, 5, 5).kind());
        assertEquals(Kind.COVERED, t.classify(-3, 40, 40, 40).kind());
        assertValid(t, REGION);

        // A normal block can't go into it without force; with force the big block goes whole.
        assertNotNull(t.place(0, 4, 4, 4, T.DIRT, false));
        assertNull(t.place(0, 4, 4, 4, T.DIRT, true));
        assertEquals(T.AIR, s.get(1, 2, 2, 2));
        assertEquals(T.DIRT, s.get(0, 4, 4, 4));
        assertEquals(T.AIR, s.get(0, 5, 5, 5));
        assertValid(t, REGION);
    }

    @Test
    void bigBlocksNest() {
        MapStore s = store();
        LatticeOctree<T> t = new LatticeOctree<>(s);
        assertNull(t.place(1, 0, 0, 0, T.STONE, false));
        assertNotNull(t.place(2, 0, 0, 0, T.DIRT, false), "a 4x block can't swallow a 2x block without force");
        assertNull(t.place(2, 0, 0, 0, T.DIRT, true));
        assertEquals(T.AIR, s.get(1, 0, 0, 0));
        assertEquals(64, countReal(s, 0, T.COVER));
        assertNotNull(t.place(1, 1, 1, 1, T.STONE, false), "inside the 4x block");
        assertValid(t, REGION);
        assertNull(t.place(2, 0, 0, 0, T.AIR, true));
        assertEquals(0, s.storedCount(0));
        assertEquals(0, s.storedCount(2));
    }

    @Test
    void bigBlockOverFineContent() {
        MapStore s = store();
        LatticeOctree<T> t = new LatticeOctree<>(s);
        assertNull(t.place(-3, 1, 1, 1, T.TORCH, false));
        assertNotNull(t.place(1, 0, 0, 0, T.STONE, false));
        assertNotNull(t.place(-3, 1, 1, 1, T.WATER, false), "a torch isn't replaceable");
        assertNull(t.place(1, 0, 0, 0, T.STONE, true));
        for (int k = -3; k <= -1; k++) assertEquals(0, s.storedCount(k));
        assertValid(t, REGION);
    }

    @Test
    void fluidSourcesDivideAndJoin() {
        MapStore s = store();
        LatticeOctree<T> t = new LatticeOctree<>(s);
        for (int i = 0; i < 8; i++) {
            Cell c = new Cell(-1, 6, 6, 6).child(i);
            assertNull(t.place(c.k(), c.x(), c.y(), c.z(), T.WATER, false));
        }
        assertEquals(T.SPLIT, s.get(0, 3, 3, 3));
        assertEquals(T.WATER, s.get(-1, 6, 6, 6));
        assertValid(t, REGION);
    }

    @Test
    void outsideTheWorldIsRefused() {
        MapStore s = store();
        LatticeOctree<T> t = new LatticeOctree<>(s);
        assertNotNull(t.place(3, 0, 6, 0, T.STONE, true));
        assertNotNull(t.place(-3, 0, 48 * 8, 0, T.STONE, true));
        assertEquals(0, s.storedCount(0));
    }

    @Test
    void overwrittenMarkersRepair() {
        MapStore s = store();
        LatticeOctree<T> t = new LatticeOctree<>(s);
        assertNull(t.place(-2, 1, 1, 1, T.TORCH, false));
        s.set(0, 0, 0, 0, T.DIRT, CellStore.Write.PLACE); // someone else's /setblock
        t.repairOverwrittenWorldCell(0, 0, 0, true);
        assertEquals(0, s.storedCount(-1));
        assertEquals(0, s.storedCount(-2));
        assertValid(t, REGION);

        assertNull(t.place(1, 3, 3, 3, T.STONE, false));
        s.set(0, 7, 7, 7, T.DIRT, CellStore.Write.PLACE);
        t.repairOverwrittenWorldCell(7, 7, 7, false);
        assertEquals(T.AIR, s.get(1, 3, 3, 3));
        assertEquals(2, s.storedCount(0), "the two dirt blocks remain, every cover is gone");
        assertValid(t, REGION);
    }

    @Test
    void materializedCoversBelongOnCoveredCellsOnly() {
        MapStore s = store();
        LatticeOctree<T> t = new LatticeOctree<>(s);
        s.set(0, 1, 0, 0, T.STONE, CellStore.Write.PLACE);
        assertNull(t.place(-1, 0, 0, 0, T.TORCH, false));
        // The shell: the stone's slice next to the split cell, stored as a cover in the 1/2 lattice.
        s.set(-1, 2, 0, 0, T.COVER, CellStore.Write.STRUCTURE);
        assertValid(t, REGION);
        // A cover on an owned cell is broken.
        s.set(-1, 1, 0, 0, T.COVER, CellStore.Write.STRUCTURE);
        assertTrue(!t.verify(REGION).isEmpty());
    }

    /** DESIGN.md 21.5: 10^5 random operations, the invariant checked after each. */
    @Test
    void ownershipPropertyTest() {
        MapStore s = store();
        LatticeOctree<T> t = new LatticeOctree<>(s);
        Random r = new Random(0x6B10C5L);
        T[] palette = {T.AIR, T.STONE, T.STONE, T.DIRT, T.WATER, T.GRASS, T.TORCH, T.CHEST};
        int done = 0, refused = 0;
        int[] peak = new int[7];
        // Fine lattices are drawn more often, and fine work stays inside a 4x4x4 work area that
        // moves every 2000 operations, so deep structure builds up before it is torn down again.
        int[] lattices = {-3, -3, -3, -3, -3, -3, -2, -2, -2, -2, -1, -1, -1, 0, 0, 0, 1, 1, 2, 3};
        int ax = 0, ay = 0, az = 0;
        for (int i = 0; i < 100_000; i++) {
            s.touched = null;
            if (i % 2000 == 0) {
                ax = r.nextInt(13);
                ay = r.nextInt(13);
                az = r.nextInt(13);
            }
            int k = lattices[r.nextInt(lattices.length)];
            int x, y, z;
            if (k < 0) {
                int f = 1 << -k;
                x = (ax << -k) + r.nextInt(4 * f);
                y = (ay << -k) + r.nextInt(4 * f);
                z = (az << -k) + r.nextInt(4 * f);
            } else {
                int span = 16 >> k;
                x = r.nextInt(span);
                y = r.nextInt(span);
                z = r.nextInt(span);
            }
            int op = r.nextInt(100);
            String result;
            T state;
            if (op < 75) {
                state = palette[r.nextInt(palette.length)];
                result = t.place(k, x, y, z, state, r.nextInt(4) == 0);
            } else if (op < 95) {
                state = T.AIR;
                result = t.remove(k, x, y, z);
            } else if (op < 96) {
                // An "explosion": everything inside a small world box goes.
                state = T.AIR;
                int ex = r.nextInt(14), ey = r.nextInt(14), ez = r.nextInt(14), sz = 1 + r.nextInt(3);
                t.clearBox(new Box(ex, ey, ez, ex + sz, ey + sz, ez + sz));
                result = null;
                k = Integer.MIN_VALUE;
            } else {
                state = T.STONE;
                // Fill one world cell with eight identical half pieces: must coalesce into one block.
                Cell world = new Cell(0, ax + r.nextInt(4), ay + r.nextInt(4), az + r.nextInt(4));
                for (int c = 0; c < 8; c++) {
                    Cell piece = world.child(c);
                    assertNull(t.place(piece.k(), piece.x(), piece.y(), piece.z(), T.STONE, true));
                }
                assertEquals(T.STONE, s.get(0, world.x(), world.y(), world.z()), "op " + i + ": eight halves didn't coalesce");
                result = null;
                k = Integer.MIN_VALUE;
            }
            if (result == null) done++;
            else refused++;

            if (result == null && k != Integer.MIN_VALUE) {
                Info<T> info = t.classify(k, x, y, z);
                if (s.isAir(state)) {
                    boolean emptied = info.kind() == Kind.SPLIT ? k > 0 : s.isAir(info.state());
                    assertTrue(emptied, "op " + i + ": air placed at " + k + " " + x + " " + y + " " + z + " but " + info);
                } else {
                    assertTrue(info.state() == state && (info.kind() == Kind.REAL || info.kind() == Kind.COVERED),
                            "op " + i + ": " + state + " placed at " + k + " " + x + " " + y + " " + z + " but " + info);
                }
            }
            if (s.touched != null) assertValid(t, s.touched.inflate(1));
            for (int j = -3; j <= 3; j++) peak[j + 3] = Math.max(peak[j + 3], s.storedCount(j));
            if (i % 5000 == 4999) assertValid(t, REGION.inflate(8));
        }
        assertValid(t, REGION.inflate(8));
        assertTrue(done > 50_000 && refused > 1_000, "done " + done + ", refused " + refused);
        // The run must have built real structure on every lattice, not just churned an empty region.
        for (int j = -3; j <= 3; j++) assertTrue(peak[j + 3] > 0, "lattice " + j + " never held data");
        assertTrue(peak[0] > 300 && peak[1] > 100 && peak[3] > 200, "peaks " + java.util.Arrays.toString(peak));
        System.out.println("property test: done " + done + ", refused " + refused + ", peak stored per lattice -3..3 " + java.util.Arrays.toString(peak));
        // Every point has exactly one owner.
        for (int i = 0; i < 20_000; i++) {
            Info<T> info = t.classify(-3, r.nextInt(128), r.nextInt(128), r.nextInt(128));
            assertTrue(info.kind() != Kind.BROKEN, String.valueOf(info));
        }
    }

    private static int countReal(MapStore s, int k, T state) {
        int[] n = {0};
        s.forEachStored(k, REGION, (x, y, z, st) -> {
            if (st == state) n[0]++;
        });
        return n[0];
    }
}
