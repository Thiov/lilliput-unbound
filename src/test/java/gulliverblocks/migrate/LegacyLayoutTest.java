package gulliverblocks.migrate;

import gulliverblocks.migrate.LegacyLayout.BigCell;
import gulliverblocks.migrate.LegacyLayout.Entry;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Where 1.x content lands in the lattices (DESIGN.md 18). */
class LegacyLayoutTest {
    @Test
    void entrySizesAreLattices() {
        assertEquals(-3, LegacyLayout.microLattice(1));
        assertEquals(-2, LegacyLayout.microLattice(2));
        assertEquals(-1, LegacyLayout.microLattice(4));
        assertEquals(1, LegacyLayout.microSize(0));
        assertEquals(1, LegacyLayout.microSize(3));
        assertEquals(2, LegacyLayout.microSize(2));
        assertEquals(4, LegacyLayout.microSize(4));
    }

    @Test
    void alignedEntriesMapToTheCellCoveringThem() {
        // Host cell 10: 1/8 cells 80..87, 1/4 cells 40..43, 1/2 cells 20..21.
        assertEquals(80, LegacyLayout.microCell(10, 0, 1));
        assertEquals(87, LegacyLayout.microCell(10, 7, 1));
        assertEquals(41, LegacyLayout.microCell(10, 2, 2));
        assertEquals(21, LegacyLayout.microCell(10, 4, 4));
        // Negative hosts: host -1 is 1/8 cells -8..-1.
        assertEquals(-8, LegacyLayout.microCell(-1, 0, 1));
        assertEquals(-1, LegacyLayout.microCell(-1, 7, 1));
        assertEquals(-1, LegacyLayout.microCell(-1, 4, 4));
        // The lattice cell covers exactly the entry: cell * size / 8 is the world position.
        for (int size : new int[]{1, 2, 4}) {
            for (int host = -3; host <= 3; host++) {
                for (int m = 0; m < 8; m += size) {
                    double world = LegacyLayout.microCell(host, m, size) * (size / 8.0);
                    assertEquals(host + m / 8.0, world, 1e-9);
                }
            }
        }
    }

    @Test
    void entriesOnTheGridStay() {
        List<Entry> in = List.of(new Entry(0, 0, 0, 1), new Entry(2, 0, 0, 2), new Entry(4, 4, 4, 4), new Entry(0, 7, 0, 1));
        assertArrayEquals(in.toArray(), LegacyLayout.settle(in));
    }

    @Test
    void anEntryOffTheGridMovesToTheNearestFreeCell() {
        // (5,0,1) of edge 2: (4,0,0), (4,0,2), (6,0,0), (6,0,2) are equally near; ties go to lower y, then z, then x.
        Entry[] out = LegacyLayout.settle(List.of(new Entry(0, 0, 0, 1), new Entry(2, 0, 0, 2), new Entry(5, 0, 1, 2)));
        assertEquals(new Entry(4, 0, 0, 2), out[2]);
        // With (4,0,0) taken by an entry on the grid, the next one.
        out = LegacyLayout.settle(List.of(new Entry(5, 0, 1, 2), new Entry(4, 0, 0, 2)));
        assertEquals(new Entry(4, 0, 0, 2), out[1], "entries on the grid keep their place");
        assertEquals(new Entry(6, 0, 0, 2), out[0]);
        // An entry of edge 4 at (1,1,1) goes to (0,0,0); a second big one off the grid finds another octant.
        out = LegacyLayout.settle(List.of(new Entry(1, 1, 1, 4), new Entry(3, 3, 3, 4)));
        assertEquals(new Entry(0, 0, 0, 4), out[0]);
        assertEquals(new Entry(4, 4, 4, 4), out[1]);
    }

    @Test
    void aHostWithNoRoomLeftDropsTheEntry() {
        List<Entry> in = new ArrayList<>();
        for (int x = 0; x < 8; x += 4)
            for (int y = 0; y < 8; y += 4)
                for (int z = 0; z < 8; z += 4) in.add(new Entry(x, y, z, 4));
        in.add(new Entry(1, 1, 1, 2)); // can't happen in a real save (it overlaps), but must not be placed over another
        Entry[] out = LegacyLayout.settle(in);
        for (int i = 0; i < 8; i++) assertNotNull(out[i]);
        assertEquals(null, out[8]);
    }

    @Test
    void settledEntriesNeverOverlapAndStayInTheHost() {
        Random random = new Random(42);
        for (int round = 0; round < 2000; round++) {
            // Non-overlapping entries at any grid position, as 1.x allowed.
            List<Entry> in = new ArrayList<>();
            boolean[] used = new boolean[512];
            for (int tries = 0; tries < 30; tries++) {
                int size = new int[]{1, 1, 2, 2, 4}[random.nextInt(5)];
                Entry e = new Entry(random.nextInt(9 - size), random.nextInt(9 - size), random.nextInt(9 - size), size);
                if (overlaps(used, e)) continue;
                mark(used, e);
                in.add(e);
            }
            Entry[] out = LegacyLayout.settle(in);
            boolean[] taken = new boolean[512];
            for (int i = 0; i < out.length; i++) {
                Entry e = out[i];
                if (e == null) continue;
                assertEquals(in.get(i).size(), e.size());
                assertTrue(e.isAligned(), e + " is on its lattice's grid");
                assertFalse(overlaps(taken, e), e + " overlaps another settled entry");
                mark(taken, e);
                if (in.get(i).isAligned()) assertEquals(in.get(i), e, "an entry on the grid never moves");
            }
            assertArrayEquals(taken, LegacyLayout.occupied(out));
        }
    }

    private static boolean overlaps(boolean[] used, Entry e) {
        for (int y = e.y(); y < e.y() + e.size(); y++)
            for (int z = e.z(); z < e.z() + e.size(); z++)
                for (int x = e.x(); x < e.x() + e.size(); x++) if (used[LegacyLayout.fluidIndex(x, y, z)]) return true;
        return false;
    }

    private static void mark(boolean[] used, Entry e) {
        for (int y = e.y(); y < e.y() + e.size(); y++)
            for (int z = e.z(); z < e.z() + e.size(); z++)
                for (int x = e.x(); x < e.x() + e.size(); x++) used[LegacyLayout.fluidIndex(x, y, z)] = true;
    }

    @Test
    void fluidBytesBecomeVanillaLevels() {
        assertEquals(-1, LegacyLayout.fluidLevel((byte) 0));
        assertEquals(0, LegacyLayout.fluidLevel(LegacyLayout.fluidByte(8, true, false)), "a source");
        assertEquals(0, LegacyLayout.fluidLevel(LegacyLayout.fluidByte(8, true, true)), "a source stays a source");
        for (int amount = 1; amount <= 7; amount++) {
            assertEquals(8 - amount, LegacyLayout.fluidLevel(LegacyLayout.fluidByte(amount, false, false)), "flow of amount " + amount);
            assertEquals(16 - amount, LegacyLayout.fluidLevel(LegacyLayout.fluidByte(amount, false, true)), "falling flow of amount " + amount);
        }
        assertEquals(8, LegacyLayout.fluidLevel(LegacyLayout.fluidByte(8, false, true)), "a full falling column");
        assertEquals(8, LegacyLayout.fluidLevel(LegacyLayout.fluidByte(8, false, false)), "a full unit that is no source");
    }

    @Test
    void fluidPackingIsTheOldFormat() {
        byte[] units = new byte[512];
        Random random = new Random(7);
        random.nextBytes(units);
        int[] packed = LegacyLayout.packFluid(units);
        assertEquals(128, packed.length);
        // 1.x: out[i] = b[4i] | b[4i+1] << 8 | b[4i+2] << 16 | b[4i+3] << 24
        assertEquals((units[0] & 0xFF) | ((units[1] & 0xFF) << 8) | ((units[2] & 0xFF) << 16) | ((units[3] & 0xFF) << 24), packed[0]);
        assertArrayEquals(units, LegacyLayout.unpackFluid(packed));
        assertArrayEquals(new byte[512], LegacyLayout.unpackFluid(new int[0]), "a host without fluid");
        // index = (y << 6) | (z << 3) | x
        assertEquals(0, LegacyLayout.fluidIndex(0, 0, 0));
        assertEquals(7, LegacyLayout.fluidIndex(7, 0, 0));
        assertEquals(8, LegacyLayout.fluidIndex(0, 0, 1));
        assertEquals(64, LegacyLayout.fluidIndex(0, 1, 0));
        assertEquals(511, LegacyLayout.fluidIndex(7, 7, 7));
    }

    @Test
    void aBigBlockOnTheGridIsItsOwnCell() {
        assertEquals(List.of(new BigCell(5, 50, -3)), LegacyLayout.bigCells(20, 200, -12, 2));
        assertEquals(List.of(new BigCell(1, 2, 3)), LegacyLayout.bigCells(8, 16, 24, 3));
        assertEquals(List.of(new BigCell(-1, 100, -1)), LegacyLayout.bigCells(-2, 200, -2, 1));
    }

    @Test
    void aBigBlockOffTheGridGoesWhereMostOfItIs() {
        // 4x at x 21: 3 of its 4 columns are in cell 5 (20..23), 1 in cell 6.
        List<BigCell> cells = LegacyLayout.bigCells(21, 200, 0, 2);
        assertEquals(List.of(new BigCell(5, 50, 0), new BigCell(6, 50, 0)), cells);
        // At x 23: 1 column in cell 5, 3 in cell 6.
        assertEquals(new BigCell(6, 50, 0), LegacyLayout.bigCells(23, 200, 0, 2).get(0));
        // Off on all axes: 8 candidates, the best shares the most volume.
        cells = LegacyLayout.bigCells(23, 201, 5, 2);
        assertEquals(8, cells.size());
        assertEquals(new BigCell(6, 50, 1), cells.get(0));
        // A 2x block at odd coordinates shares one block with each of 8 cells: ties go to lower y, then z, then x.
        cells = LegacyLayout.bigCells(21, 201, 1, 1);
        assertEquals(8, cells.size());
        assertEquals(new BigCell(10, 100, 0), cells.get(0));
        // Negative coordinates floor.
        assertEquals(new BigCell(-1, 100, -1), LegacyLayout.bigCells(-1, 201, -1, 1).get(0));
    }

    @Test
    void everyCandidateTouchesTheOldVolume() {
        Random random = new Random(3);
        for (int i = 0; i < 2000; i++) {
            int step = 1 + random.nextInt(3), n = 1 << step;
            int x = random.nextInt(200) - 100, y = random.nextInt(200) - 100, z = random.nextInt(200) - 100;
            List<BigCell> cells = LegacyLayout.bigCells(x, y, z, step);
            assertFalse(cells.isEmpty());
            long last = Long.MAX_VALUE;
            for (BigCell c : cells) {
                long shared = shared(x, c.x() << step, n) * shared(y, c.y() << step, n) * shared(z, c.z() << step, n);
                assertTrue(shared > 0, c + " shares nothing with the old block");
                assertTrue(shared <= last, "candidates are sorted by shared volume");
                last = shared;
            }
        }
    }

    private static long shared(int a, int b, int n) {
        return Math.max(0, Math.min(a, b) + n - Math.max(a, b));
    }
}
