package gulliverblocks.debug;

import gulliverblocks.lattice.LatticeWorld;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;

import java.util.List;

/**
 * One phase's share of the server self-test (P3, P5, P6, ...). Each part
 * gets its own area and is called every tick of both phases; it reports
 * through {@link SelfTest#check}. Phase "place" ends at tick 480, phase
 * "verify" at tick 100 (after the restart): finish checks before that.
 *
 * Areas (world x, z = 4096 + 2048 * index, y around 104; force-load your own
 * chunks with {@link SelfTest#forceArea} and release them at the end).
 */
public interface SelfTestPart {
    String name();

    /** World x (and z) of this part's area. */
    static int origin(int index) {
        return 4096 + 2048 * index;
    }

    void place(MinecraftServer server, ServerLevel world, LatticeWorld w, int tick);

    void verify(MinecraftServer server, ServerLevel world, LatticeWorld w, int tick);

    /** Every part, one line per phase. */
    List<SelfTestPart> ALL = List.of(
            new gulliverblocks.debug.SelfTestP3(), // P3
            new gulliverblocks.debug.SelfTestP5(), // P5
            new gulliverblocks.debug.SelfTestP6(), // P6
            new gulliverblocks.debug.SelfTestP4(), // P4 (index 4)
            new gulliverblocks.debug.SelfTestP7(), // P7 (index 5)
            new gulliverblocks.debug.SelfTestPages(), // P8 (index 6, only with minLattice -5)
            new gulliverblocks.debug.SelfTestP1(), // P1 (index 7)
            new gulliverblocks.debug.SelfTestP8Ship(), // P8 ship: 1.x migration, config (index 8)
            new gulliverblocks.debug.SelfTestRange(), // R4 range (index 9, only with maxLattice 4/5 or minLattice -4/-5)
            new gulliverblocks.debug.SelfTestP7Rest2(), // R4 life: despawn distances, farmers, trampling, cats (index 10)
            new gulliverblocks.debug.SelfTestP6Rest(), // R4 things: bundles, ammo, stations, shulker boxes (index 11)
            new gulliverblocks.debug.SelfTestCompat(), // R4 compat: config caps, level lists (index 12)
            new gulliverblocks.debug.SelfTestGulliver(), // R4 Gulliver ScaleFrame API (index 13, only with Gulliver loaded)
            new gulliverblocks.debug.SelfTestCarry(), // R5: what a body carries away, D247 (index 16)
            new gulliverblocks.debug.SelfTestR5Frames(), // R5 frames: fluids in the view, player frame rules (index 14)
            new gulliverblocks.debug.SelfTestItemsR6(), // R6 items: the holding law, inert and uncarried too-big items, armor fit (index 19)
            new gulliverblocks.debug.SelfTestR5Fluid(), // R5 fluid frames: a body moving by its own rules reads fluids in its frame (index 17, only with Gulliver loaded)
            new gulliverblocks.debug.SelfTestR6Effects(), // R6: sounds, effects and menus of scaled blocks, D320-D329 (index 20)
            new gulliverblocks.debug.SelfTestR6Redstone(), // R6 redstone across scales: power through blocks, dust, comparators (index 21)
            new gulliverblocks.debug.SelfTestR6Blocks(), // R6 block families: soil of another scale, spawners, beacons, hoppers (index 23)
            new gulliverblocks.debug.SelfTestR6Projectiles(), // R6 projectiles carry their scale: arcs, damage, pickup, thrown items, bobbers (index 24)
            new gulliverblocks.debug.SelfTestEntitiesR6(), // R6 items that make entities: boats, carts, frames, crystals, loot at scale (index 22)
            new gulliverblocks.debug.SelfTestR7Redstone(), // R7 redstone across scales: side inputs, observers, quasi-connected pistons (index 26)
            new gulliverblocks.debug.SelfTestEntitiesR7(), // R7 entities: lattice mobs' gear at scale, the holding law for mobs, leads, eggs, stands (index 27)
            new gulliverblocks.debug.SelfTestR7Blocks(), // R7 blocks: insertion keeps scale, cake portions, contact across scales, replaceable cells, lodestones, rods (index 25)
            new gulliverblocks.debug.SelfTestR8Redstone(), // R8 redstone across scales: step-up/down dust, deep split-cell changes, support shapes (index 28)
            new gulliverblocks.debug.SelfTestR8Effects(), // R8 effects: game-master block screens, command blocks in the world, the server's place sound (index 31)
            new gulliverblocks.debug.SelfTestEntitiesR8(), // R8 entities: scaled boats' speed check, bullets and eyes in their frame, mobs' too-big items, leashed boats (index 30)
            new gulliverblocks.debug.SelfTestR8Blocks(), // R8 blocks: more contact blocks, insertion coverage, lightning in pages (index 29)
            new gulliverblocks.debug.SelfTestR9(), // R9 play-test 7: pressure plates across scales, melee reach in the mob's size (index 32)
            new gulliverblocks.debug.SelfTestR12Redstone(), // R12 play-test 8: a source's reach counts in its own scale (index 34)
            new gulliverblocks.debug.SelfTestR12Boats(), // R12 boats: ride only your size or bigger, boats and carts pick up mobs by size (index 36)
            new gulliverblocks.debug.SelfTestR12Water(), // R12 water across scales, both directions, both build orders, the restart (index 33)
            new gulliverblocks.debug.SelfTestR12Life(), // R12 life: babies of scaled animals, drop velocity at scale, grazing (index 35)
            new gulliverblocks.debug.SelfTestR13Life(), // R13 life: feeding across scales, turtles' eggs, mobs that change blocks, slimes' children (index 37)
            new gulliverblocks.debug.SelfTestR13Rest() // R13 rest: pitch beyond vanilla's limits, brushing at scale (index 38)
    );
}
