package gulliverblocks.compat;

import gulliverblocks.GBConfig;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The level allow/deny list (DESIGN.md 17) and the client's lattice render distance (19). */
class LevelListsTest {
    @Test
    void mapModsAreDeniedOutOfTheBox() {
        List<List<String>> l = LevelLists.lists(new GBConfig());
        assertTrue(LevelLists.denied("xaero.common.server.SomeHandler", l.get(0), l.get(1)));
        assertTrue(LevelLists.denied("journeymap.common.Journeymap", l.get(0), l.get(1)));
        assertTrue(LevelLists.denied("xaero.map.WorldMap", l.get(0), l.get(1)));
        assertFalse(LevelLists.denied("xaero.pac.common.server.ServerData", l.get(0), l.get(1)), "Open Parties and Claims is no map mod");
        assertFalse(LevelLists.denied("journeymapx.Other", l.get(0), l.get(1)), "a prefix ends at the package");
        assertFalse(LevelLists.denied("some.other.Mod", l.get(0), l.get(1)));
    }

    @Test
    void theConfigAddsAndTakesOut() {
        GBConfig c = new GBConfig();
        c.latticeLevelsDeny.add("somemod");
        c.latticeLevelsDeny.add("com.example.maps.");
        c.latticeLevelsAllow.add("xaero");
        List<List<String>> l = LevelLists.lists(c);
        assertEquals("somemod.", LevelLists.prefix("somemod"));
        assertTrue(LevelLists.denied("somemod.Main", l.get(0), l.get(1)));
        assertTrue(LevelLists.denied("com.example.maps.a.B", l.get(0), l.get(1)));
        assertFalse(LevelLists.denied("com.example.Other", l.get(0), l.get(1)));
        assertFalse(LevelLists.denied("xaero.common.X", l.get(0), l.get(1)), "allowed again");
        assertTrue(LevelLists.denied("journeymap.X", l.get(0), l.get(1)));
    }

    @Test
    void theGameAndThisModAlwaysSeeEveryLevel() {
        List<String> deny = List.of("net.", "gulliverblocks.", "java.");
        assertFalse(LevelLists.denied("net.minecraft.server.MinecraftServer", deny, List.of()));
        assertFalse(LevelLists.denied("net.neoforged.neoforge.event.EventHooks", deny, List.of()));
        assertFalse(LevelLists.denied("net.fabricmc.fabric.impl.Something", deny, List.of()));
        assertFalse(LevelLists.denied("gulliverblocks.lattice.LatticeLevels", deny, List.of()));
        assertTrue(LevelLists.denied("net.othermod.Thing", deny, List.of()));
    }
}
