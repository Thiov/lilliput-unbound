package gulliverblocks;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The config file and the option list the settings screen is built from. */
class GBConfigTest {
    @Test
    void defaultsAreTheDesigns() {
        GBConfig c = new GBConfig();
        assertEquals(-3, c.minLattice);
        assertEquals(3, c.maxLattice);
        assertEquals(4096, c.splitsPerTick);
        assertEquals(24, c.latticeChunksPerTick);
        assertEquals(10, c.randomTickBudgetMs);
        assertTrue(c.latticeSpawning);
        assertEquals(4096, c.maxSplitCellsPerChunk);
        assertEquals(256, c.latticeBandwidthKB);
        assertEquals(32, c.latticeRenderDistance);
        assertTrue(c.scaleBadges);
        assertFalse(c.framePlayers);
        assertTrue(c.latticeLevelsDeny.isEmpty() && c.latticeLevelsAllow.isEmpty());
        for (GBConfig.Option o : GBConfig.OPTIONS) {
            assertEquals(o.fallback(), o.get().applyAsInt(c), o.key() + " default");
            assertEquals(o.fallback(), o.clamp(o.fallback()), o.key() + " default in range");
        }
    }

    @Test
    void everyFieldIsAnOption() {
        Set<String> keys = new HashSet<>();
        for (GBConfig.Option o : GBConfig.OPTIONS) assertTrue(keys.add(o.key()), o.key() + " twice");
        Set<String> fields = new HashSet<>();
        for (var f : GBConfig.class.getDeclaredFields()) {
            if (!java.lang.reflect.Modifier.isStatic(f.getModifiers())) fields.add(f.getName());
        }
        keys.addAll(GBConfig.LISTS);
        assertEquals(fields, keys);
    }

    @Test
    void valuesAreClamped() {
        GBConfig c = new GBConfig();
        c.minLattice = -9;
        c.maxLattice = 0;
        c.splitsPerTick = -1;
        c.latticeChunksPerTick = 0;
        c.randomTickBudgetMs = 1000;
        c.sanitize();
        assertEquals(-5, c.minLattice);
        assertEquals(1, c.maxLattice);
        assertEquals(0, c.splitsPerTick);
        assertEquals(1, c.latticeChunksPerTick);
        assertEquals(50, c.randomTickBudgetMs);
    }

    @Test
    void fileRoundTrip(@TempDir Path dir) throws Exception {
        Path file = dir.resolve("config").resolve("lilliput_unbound.json");
        GBConfig c = new GBConfig();
        c.minLattice = -5;
        c.maxLattice = 4;
        c.splitsPerTick = 512;
        c.latticeChunksPerTick = 7;
        c.randomTickBudgetMs = 0;
        c.latticeSpawning = false;
        c.write(file);
        GBConfig back = GBConfig.read(file);
        for (GBConfig.Option o : GBConfig.OPTIONS) assertEquals(o.get().applyAsInt(c), o.get().applyAsInt(back), o.key());
        String text = Files.readString(file);
        for (GBConfig.Option o : GBConfig.OPTIONS) assertTrue(text.contains("\"" + o.key() + "\""), o.key() + " in the file");
        assertFalse(text.contains("INSTANCE") || text.contains("OPTIONS"));
    }

    @Test
    void aFileOfAnOlderVersionKeepsItsValuesAndGetsTheNewDefaults(@TempDir Path dir) throws Exception {
        Path file = dir.resolve("lilliput_unbound.json");
        // What scripts/selftest.sh writes, and what every 2.0 alpha wrote.
        Files.writeString(file, "{\n  \"minLattice\": -5,\n  \"maxLattice\": 3,\n  \"splitsPerTick\": 4096\n}\n");
        GBConfig c = GBConfig.read(file);
        assertEquals(-5, c.minLattice);
        assertEquals(24, c.latticeChunksPerTick);
        assertEquals(10, c.randomTickBudgetMs);
        assertTrue(c.latticeSpawning);
    }

    @Test
    void aMissingOrBrokenFileGivesTheDefaults(@TempDir Path dir) throws Exception {
        assertEquals(-3, GBConfig.read(dir.resolve("none.json")).minLattice);
        Path broken = dir.resolve("broken.json");
        Files.writeString(broken, "{ \"minLattice\": ");
        assertEquals(-3, GBConfig.read(broken).minLattice);
        Files.writeString(broken, "");
        assertEquals(3, GBConfig.read(broken).maxLattice);
    }

    @Test
    void sliderStopsCoverTheRangeAndRoundTrip() {
        for (GBConfig.Option o : GBConfig.OPTIONS) {
            assertTrue(o.stops() >= 2, o.key());
            assertEquals(o.min(), o.at(0), o.key() + " first stop");
            assertEquals(o.max(), o.at(o.stops() - 1), o.key() + " last stop");
            for (int i = 0; i < o.stops(); i++) assertEquals(i, o.stopOf(o.at(i)), o.key() + " stop " + i);
            assertEquals(o.fallback(), o.at(o.stopOf(o.fallback())), o.key() + ": the default is a stop");
        }
    }

    @Test
    void theLevelListsRoundTripAndAreCleaned(@TempDir Path dir) throws Exception {
        Path file = dir.resolve("lilliput_unbound.json");
        Files.writeString(file, "{\n  \"latticeLevelsDeny\": [\"somemod\", \" other.pkg. \", \"\", null, \"somemod\"],\n  \"maxSplitCellsPerChunk\": 7\n}\n");
        GBConfig c = GBConfig.read(file);
        assertEquals(java.util.List.of("somemod", "other.pkg."), c.latticeLevelsDeny);
        assertTrue(c.latticeLevelsAllow.isEmpty(), "a missing list is empty");
        assertEquals(256, c.maxSplitCellsPerChunk, "clamped");
        c.latticeLevelsAllow.add("xaero.");
        c.write(file);
        GBConfig back = GBConfig.read(file);
        assertEquals(c.latticeLevelsDeny, back.latticeLevelsDeny);
        assertEquals(java.util.List.of("xaero."), back.latticeLevelsAllow);
        GBConfig copy = back.copy();
        copy.latticeLevelsDeny.add("x");
        assertEquals(2, back.latticeLevelsDeny.size(), "a copy has its own lists");
        Files.writeString(file, "{\n  \"latticeLevelsDeny\": null\n}\n");
        assertTrue(GBConfig.read(file).latticeLevelsDeny.isEmpty());
    }

    @Test
    void copyResetAndRestart() {
        GBConfig a = new GBConfig();
        GBConfig b = a.copy();
        assertFalse(a.needsRestart(b));
        b.splitsPerTick = 0;
        b.latticeSpawning = false;
        assertFalse(a.needsRestart(b), "live settings need no restart");
        b.minLattice = -4;
        assertTrue(a.needsRestart(b), "the lattice range does");
        assertEquals(-3, a.minLattice, "a copy is independent");
        b.reset();
        for (GBConfig.Option o : GBConfig.OPTIONS) assertEquals(o.fallback(), o.get().applyAsInt(b), o.key());
    }
}
