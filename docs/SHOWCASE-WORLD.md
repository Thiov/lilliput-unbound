# The showcase world

A survival world for showing and testing everything at every size, 1/8 to 8x, built by `debug/ShowcaseWorld` on a
dedicated 26.3 Fabric server with Gulliver Unbound 1.7.0 and saved in `build/showcase-world/world`. **Survival,
cheats on** (`/gulliver size @s 0.125`), keepInventory on, no phantoms, clear weather (the day and night cycle runs),
normal difficulty. You spawn on the plaza between two rows of kit chests, looking north at the 1/8 village.

Every feature stands in a **row of the same build at all seven sizes** (1/8, 1/4, 1/2, 1x, 2x, 4x, 8x), smallest by
the main street, biggest at the far end, so one camera pan along a row shows the whole scale range. A sign in front
of each build names its size; a sign at the start of each row says what to try. Paths join everything; lanterns
light them.

```
                               north
   MOB PENS    8x 4x 2x 1 ½ ¼ ⅛ | ⅛ ¼ ½ 1 2x 4x 8x   HOUSES
   FARMS       8x 4x 2x 1 ½ ¼ ⅛ | ⅛ ¼ ½ 1 2x 4x 8x   WATER & BOATS (pond, waterfall, a boat of its size)
   ARCHERY     8x 4x 2x 1 ½ ¼ ⅛ | ⅛ ¼ ½ 1 2x 4x 8x   REDSTONE (door, button, plate, lever, dust, lamp)
                           1/8 VILLAGE
   WATER JOINS ------------- PLAZA (spawn) ------------- REACH, DUST, COMPARATOR, PISTONS
   BOAT LAKE, 1/8 POND                                   VILLAGERS AND GOLEMS BEHIND GLASS
                               south
```

| Area | What is there | Try |
|---|---|---|
| **Plaza** (spawn) | Ten kit chests with a sign over each. West: START (the Lattice Wand, two Presses, the guide book, cyan and purple dye, food, normal tools, bow, bed, crafting table), 1/8 GEAR (tools, iron armor, shield, bow, crossbow, trident, arrows, fishing rod, boat, food, cake, pearls, snowballs, eggs, fireworks, leads, shears), 1/4 + 1/2 GEAR, BIG GEAR (2x tools and armor, 2x/4x bows and arrows, 4x/8x swords and axes), BOATS & EGGS (boats at all seven sizes; cow, sheep, pig, chicken eggs at 1/8, 1/2, 2x; villager, zombie, skeleton, iron golem eggs). East: SMALL BLOCKS (1/8, 1/4, 1/2 planks, stone, glass, doors, stairs, slabs, fences, torches, lanterns, beds, chests, crafting tables, furnaces, ladders), BIG BLOCKS (2x, 4x, 8x), REDSTONE (1/8, 1x, 1/2, 2x dust, levers, buttons, plates, lamps, repeaters, comparators, pistons, observers, torches, iron doors), FARM & WATER (seeds, bone meal, hoes, saplings, buckets of water at every size, a 1/8 lava bucket), TO PRESS (normal and 1/8 diamonds, iron, coal, logs). The guide book on a lectern behind the spawn. The Gulliver Press with a lever, a chest of things to press (and a wand), a crafting table | shrink with cyan dye or `/gulliver size @s 0.125`, grow with purple dye; drop items on the Press and flip the lever (1 item -> 8 one size down; use the Press to switch to 8 -> 1 up); load blocks with the wand and place them at the dial's size |
| **1/8 village** (north of the plaza) | Five 1/8 houses (oak, spruce, birch) with beds, chests, furnaces, crafting tables, a table and chairs, lanterns, torches and windows, around a square with a 1/8 well, a 1/8 lamp on a post with a lever, lantern posts; a fenced 1/8 farm (wheat, carrots, potatoes) with water channels; 1/8 paths. Normal grass, tall grass and flowers all around: a jungle at 1/8 | shrink to 1/8 and walk in; the left house of the front row has a 1/8 button by its door (opens it); flip the lamp's lever; sleep in a 1/8 bed |
| **Redstone row** (east, first) | At each size: an iron door in a stone-brick wall, a pressure plate in front of it and a button beside it; a lever, three dust and a lamp | press the plates at different sizes (you press a plate if you are at least 0.3x its size: a normal player presses 1/8 to 2x plates, the 4x and 8x plates need a giant); push the buttons; flip the levers |
| **Water & boats row** (east, second) | At each size: a stone cliff with a spring in a notch at its top, a waterfall into the west end of a pond, and a boat of that size in the pond's east end (a boat that drifts under the falling water sinks, as in vanilla) | ride the boat of your size (or bigger), swim, fill a bucket of that size |
| **Houses row** (east, third) | The same furnished house at each size: bed, chest (with bread, torches, apples, planks and seeds of its size), furnace, crafting table, a table (fence and plate) with two chairs (stairs), a hanging lantern, wall torches, eight windows, a door. The 2x, 4x and 8x houses are the giant's houses: walk in as a normal player | open the doors and chests, sleep in the bed of your size, climb the 8x chairs |
| **Archery row** (west, first) | At each size: a hay wall with a target in front. A kit chest at the start of the row: bows 1/8 to 4x, crossbows and tridents 1/8, 1/2, 1x, 2x, arrows 1/8 to 4x, spectral arrows, snowballs | shoot the targets with bows of each size; look at the arrows stuck in the targets |
| **Farms row** (west, second) | At each size: a 5 x 5 plot of farmland around one water cell, wheat at ages 7, 5, 3 and 1, carrots and potatoes | harvest, replant, bone meal at each size |
| **Mob pens row** (west, third) | At each size: a fenced pen with a gate, lanterns on the corner posts, a hay bale, and a cow, a sheep, a pig and a chicken of that size. The 1/8, 1/4 and 1/2 pens stand inside a normal fence with a gate: Gulliver's tiny animals jump nearly as high as normal ones and would hop over their own small fences | feed, breed, shear, lead them; the 8x pen is the size of a hill |
| **Reach demos** (east of the plaza) | REACH: two 1/8 levers on a normal stone beside a normal door (the one on the stone's edge by the door opens it, the one on the far edge can't: a source reaches at its own scale, D427), and two 1/8 levers on the floor by another door (right by the door's foot opens it, the one five 1/8 blocks away doesn't). DUST JOINS: a 1/8 lever, seven 1/8 dust into normal dust and a normal lamp; a normal lever, normal dust into seven 1/8 dust and a 1/8 lamp. COMPARATOR: a 1/8 comparator reading a normal chest of twelve stacks of cobblestone, three 1/8 dust, a 1/8 lamp (lit; take nine stacks out and it goes dark). The demos stand on smooth stone so the 1/8 parts show. PISTONS: a normal piston pushing a block that holds a 1/8 tower (it moves as one), a 1/8 piston against a normal block (can't move it), a normal lever on a normal block powering a 1/8 piston on its side | flip every lever; take items out of the chest and watch the 1/8 lamp |
| **Glass cases** (south-east of the plaza) | A 1/8 villager, a 1/8 iron golem, a 2x villager and a 2x iron golem behind glass | look, trade through a gap you make |
| **Water joins** (west of the plaza) | A normal pond with an empty 1/8 channel cut into its bank; a 1/8 waterfall from a normal pillar onto normal ground; a normal stream running into an empty 1/2 channel; a 2x pool spilling onto normal ground in a walled yard; a normal stream beside a 1/8 garden | see whether water flows across sizes (see "Not working yet") |
| **Boat lake** (south-west of the plaza) | A normal lake with boats of 1/8, 1/4, 1/2, 1x, 2x and 4x; a 1/8 pond beside it with two 1/8 boats. Sign: you may only ride a boat of your size or bigger | ride the boats at different sizes |

## Not working yet, and what to expect

- **Water across sizes** (the water joins, the 1/8 channel, the 1/2 channel, the 2x pool's spill): normal water does
  not flow into finer cells beside it, and finer or coarser water doesn't turn into normal water, until the round-12
  water fix (R12 water, D422–D426) is merged. The builds are ready for it; the channels are empty on purpose.
- **"Only a boat of your size or bigger"**: the rule is being built in parallel (R12 boats, D438–D441); until it is
  merged you can still get into a smaller boat. The lake's sign already states the rule.
- **Sheep smaller than normal** seem to eat a whole normal grass block: brown squares of normal dirt appeared in and
  around the 1/8 and 1/4 pens in the screenshot check (most likely their grazing turning the normal grass block under
  them to dirt).
- The site is leveled: the rows stand on one flat ground (needed so a 2x, 4x or 8x build sits on whole cells); the
  natural land around it (the sea to the north, a hill with a vanilla village to the south, woods) is untouched. The
  site's own natural animals are removed while it is leveled; the pens and the glass cases hold the showcase's
  animals.

## Rebuilding

```bash
export JAVA_HOME=$HOME/.gradle/jdks/eclipse_adoptium-25-aarch64-os_x.2/jdk-25.0.3+9/Contents/Home
GH_TOKEN=$(gh auth token --user Thiov) gh release download v1.7.0 -R Thiov/gulliver -p 'gulliver-1.7.0+fabric-26.3.jar' -D build/showcase-world
GB_GULLIVER_JAR=$PWD/build/showcase-world/gulliver-1.7.0+fabric-26.3.jar scripts/showcase-world.sh            # the world -> build/showcase-world/world
GB_GULLIVER_JAR=$PWD/build/showcase-world/gulliver-1.7.0+fabric-26.3.jar scripts/showcase-world.sh shots      # optional: screenshots -> build/showcase-world/shots (opens a game window)
```

The seed is 12 and the plaza is at x -256, z -224 (ground top y 71, you stand at y 72): `scripts/showcase-world.sh
probe 1,30` scored seeds 1 to 30 by the generator's noise and seed 12 had the best site (plains by the sea, woods and
a hill around). Another seed: `scripts/showcase-world.sh <seed>` searches around its world spawn (`GB_SHOWWORLD_AT=x,z`
builds at a given spot). The builder levels the site, builds, writes `showcase-world.txt` (where everything is,
timings, problems) and `showcase-shots.txt` (the viewpoints) into the world folder, saves and stops. The game instance needs Lilliput Unbound and Gulliver Unbound
and a config with `minLattice -3` and `maxLattice 3` (the defaults). The round-9 test park (`docs/TESTPARK.md`) is
separate and unchanged.
