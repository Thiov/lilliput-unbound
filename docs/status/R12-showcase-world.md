# R12 showcase world — every feature at every size, in survival (play-test 8, owner request)

Round 12 package from `PLAYTEST-8.md`, "Owner request: a showcase world": "A PERFECT testing world where I can test
and showcase everything, really cool", survival with cheats and kits in chests, for the owner's own filming. The
owner added during the round: **every size from 1/8 to 8x for every feature**, each area a row of the same build at
all seven sizes side by side, smallest to biggest; the giant's house becomes the 2x/4x/8x members of the house row.
No video, no camera tour: only the world, checked with screenshots. `GB/` = `src/common/java/gulliverblocks/`. The
owner's guide is `docs/SHOWCASE-WORLD.md`.

## What was built

- `GB/debug/ShowcaseWorld` (whole file `MC >= 26.3`, like `TestPark`; hooked in `LatticeLevels.onTickEnd` inside the
  existing 26.3 block): with `-Dgulliver_blocks.showworld=true` a dedicated server picks the site, levels it, builds,
  spawns, writes its notes and stops. Phases by tick: 0 site and rules, 1 trees and the ground level, 2 ground,
  4 plaza and paths, 6 east rows, 8 west rows, 10 village, 12 redstone demos, 14 water joins and lake, 16 trees,
  grass and flowers, 60 mobs and boats, 160 settle, notes, stop. `probe=<from>,<to>` instead scores the best site of
  each numeric seed by the generator's noise alone (no chunk of those seeds is generated) and stops.
- `GB/client/ShowcaseWorldShots` (whole file `MC >= 26.3`, ticked from `ClientLattices.tick` inside an `MC >= 26.3`
  block): with `-Dgulliver_blocks.showworld.shots=true` the client opens `saves/showcase-world-shots` (a copy), reads
  the builder's viewpoints, flies to each as a spectator at noon (render distance 16, the view's field of view) and
  saves `screenshots/showworld_<nn>_<name>.png`.
- `scripts/showcase-world.sh`: build (`[seed]`, default seed 12 at -256,-224), `probe <from>,<to>`, `shots [names]`
  (optional, opens a game window on `scripts/client-lock.sh` with the first-start screens turned off in
  `options.txt`). Gradle properties `showworld`, `showworldAt`, `showworldProbe`, `showworldShots`,
  `showworldOnly` (26.3 Fabric). The round-9 test park (`TestPark`, `testpark.sh`, `TestParkShots`) and the video
  tour (`showcase.sh`, `ShowcaseTour`) are unchanged.

### Templates (cells of the build's scale; the front faces south)

| Build | Cells | Content |
|---|---|---|
| house | 7 x 7, 6 high + floor | planks walls with log corners, eight glass windows, a door, a pitched stair roof; bed, chest (bread, torches, apples, planks, seeds of its size), furnace, crafting table, a table (fence + pressure plate) with two stair chairs, a hanging lantern, a wall torch inside, two outside (or a stone button by the door), a dirt-path doormat |
| redstone | 7 x 4 | an iron door in a stone-brick wall, a stone plate in front of it, a stone button beside it; a floor lever, three dust, a lamp |
| water | 6 x 6 | a cobblestone cliff three high with a grass top and a spring in a notch at its top edge; the fall lands in a 4 x 3 pond (sand floor, grass rim); flowers; a boat of the same size on the pond |
| farm | 5 x 5 | farmland around one water cell; wheat at ages 7, 5, 3, 1; carrots and potatoes |
| archery | 3 x 2 | a hay wall three high with a target in front of its middle |
| pen | 7 x 7 | an oak fence ring with a gate, lanterns on the corner posts, a hay bale; a cow, sheep, pig and chicken of the pen's size |

Each row places its template at k = -3 .. 3 (1/8 .. 8x) from the main street outward, x aligned to the scale, gaps
growing with the size; a sign with the size in front of each member, a title sign at the row's start, a path and
lantern posts along its front. Fences, gates, bars, walls, dust and stairs placed before their neighbours take their
shape from them afterwards (`Block.updateFromNeighbourShapes` in their own level).

### Layout (relative to the plaza; x east, z south; the plaza is the spawn)

| Area | x | z |
|---|---|---|
| plaza: spawn (0, 0) facing north, kit stalls at x -9 and 9, lectern (0, 3), Press (-5, 6) | -10 .. 10 | -7 .. 8 |
| 1/8 village (five houses, well, lamp, farm, paths; grass jungle) | -9 .. 9 | -25 .. -9 |
| redstone row | 8 .. 152 | -72 .. -40 |
| water & boats row | 8 .. 136 | -128 .. -80 |
| houses row | 8 .. 152 | -192 .. -136 |
| archery row (kit chest at (-6, -34)) | -88 .. -8 | -56 .. -40 |
| farms row | -120 .. -8 | -104 .. -64 |
| pens row | -152 .. -8 | -168 .. -112 |
| reach, dust joins, comparator, pistons | 16 .. 64 | -10 .. -3 |
| glass cases (1/8 and 2x villager and iron golem) | 18 .. 43 | 6 .. 14 |
| water joins (pond + 1/8 channel, 1/8 waterfall, stream -> 1/2 channel, 2x pool in a yard, stream + 1/8 garden) | -98 .. -24 | -24 .. -6 |
| boat lake (1/8 .. 4x boats) and the 1/8 pond (two 1/8 boats) | -70 .. -20 | 6 .. 28 |
| the street north; paths around the village and east/west along z 0 | | |

The built world (seed 12): plaza at x -256, z -224, ground top y 71 (bodies stand at y 72). The site's natural
animals and loose items are removed while it is leveled (they would be buried); the leveling writes neither drop
nor update shapes. Small pens (1/8, 1/4, 1/2) stand inside a normal fence: Gulliver's jump law lets tiny animals
jump nearly as high as normal ones (`Movement.scaledJump`: 0.375 + size x 0.045 against vanilla's 0.42), so a pen's
own small fence doesn't hold them. Bodies are sized before they are added, never standing at 1x inside a small pen.

## Decisions

| # | Decision | Why |
|---|---|---|
| D431 | **The showcase world is built by code on one level ground whose top is a multiple of 8 blocks.** The builder levels a 320 x 240 site to G (G + 1 a multiple of 8, the median of the real ground rounded) and blends an 18-block margin into the natural land; every row's members stand on that ground, x aligned to their scale, so a 2x, 4x or 8x build sits on whole cells and a 1/8 build's floor is the top layer of the ground block. The site is found by the generator's noise (plains-like biomes, small height spread, little water inside, water, a hill and woods within 120 blocks); the seed was picked the same way among seeds 1–30 (`probe`), then checked with screenshots | a big block needs its whole cell; one ground for all seven sizes keeps the rows comparable in one pan; building by code makes the world reproducible after every change of the mod (rebuild, don't patch a save) |

## How to rebuild

See `docs/SHOWCASE-WORLD.md` ("Rebuilding"). The world and the screenshots are left in `build/showcase-world/`
(`world/`, `shots/`, `build.log`, `shots.log`; the world folder also holds `showcase-world.txt`: positions, timings,
problems, and `showcase-shots.txt`: the viewpoints). Not installed into any game instance (the integrator copies
the world with the final jars).

## Verification

- **World build** (26.3 Fabric dedicated server, Gulliver 1.7.0 release jar `gulliver-1.7.0+fabric-26.3.jar`):
  `GULLIVER BLOCKS SHOWWORLD DONE (0 problems)`, no exception in the server log (only the usual offline-mode notes,
  one "Can't keep up" during the 33 s site phase, and the lattice random-tick budget notes). Whole server run about
  two minutes on the loaded machine (118–184 s over three builds). Phase times of the last build: site 32.6 s (forcing
  and generating the site's ~450 chunks; 14.7 s in the build before, the machine's load varies), trees
  1.0 s, ground 6.2 s (145 270 blocks cut, 180 402 filled), plaza 0.7 s, east rows 10.7 s, west rows 2.8 s, village
  0.7 s, redstone demos 0.8 s, water 2.3 s, decoration 0.7 s (67 trees, 13 649 plants), mobs and boats 0.1 s. **The
  4x and 8x builds don't slow anything noticeably**: a whole row with its 4x and 8x members takes 1–4 s (redstone
  1.4–2.4 s, water 1.5–2.0 s, houses 1.6–1.9 s; the 8x house is the biggest single build, about 170 cells of 8x =
  87 000 covered world blocks). 47 entities spawned with no problem (28 pen animals, 4 in the glass cases, 15 boats),
  at the end 33 mobs and 15 boats in the site, no loose item; the saved entity files hold no item (checked with a
  region-file reader).
- **Screenshot pass** (one, before the owner said screenshots aren't needed; 44 viewpoints, `build/showcase-world/shots`,
  taken of the build before the last fixes). It showed and led to fixing: about 1 200 seeds, flowers and drops of
  buried animals lying around (the leveling's shape updates; now quiet writes and the site's animals removed first);
  the water row's boats sunk at the pond floor (they touched the falling water, which sinks a boat in vanilla; the
  fall now lands at the pond's other end); small animals out of their pens (Gulliver's jump law, see above); the
  comparator demo's lamp dark (six stacks gave 4, too weak for six dust) and the dust demo's far lamps dark (15 1/8
  dust lose all power), both shortened; 1/8 demo parts hard to see on grass (now on smooth stone); trees between
  the rows hiding the rows (no trees in row bands now); the row overview cameras blocked by the row in front (higher
  now). It also showed what works: every row at all seven sizes (houses with furniture, waterfalls at every size,
  wheat at four ages, targets, pens with their animals, the 8x builds as hill-sized buildings), the 1/8 village in
  its grass jungle, the kit stalls, lectern and Press, the lake with boats 1/8 to 4x, the glass cases with the 2x
  villager and golem, and the landscape (the sea north of the site, a hill with a vanilla village south, woods).
- **quickcheck**: all ten targets OK at the final builder commit 95c1f78 (26.3, 26.2, 26.1.2, 1.21.11, 1.21.10, Fabric
  and NeoForge; a separate verify worktree), 26.3 Fabric and NeoForge also on the first commit. The only shared
  lines are the two hooks, each inside an `MC >= 26.3` block; both new classes are whole-file `MC >= 26.3`.
- **Self-test** `scripts/selftest.sh 26.3 fabric` at the final builder commit (95c1f78, its own worktree): place
  1233 ok, verify 74 ok, **zero failures**. A first run of the same commit failed four tick-delayed redstone checks
  (R12 redstone: a normal comparator and a normal redstone torch reading a normal stone with a 1/8 lever on its edge;
  R7 redstone: a normal comparator in subtract mode with a 1/8 redstone block or 1/8 dust at its side), 1229 + 74
  otherwise; main without this package (ba3b704) then passed 1233 + 74, and the re-run of this commit passed too.
  The same four checks fail now and then in the other round-12 agents' runs on this loaded machine (their logs in
  the shared scratchpad, also on bases without this package), so they are a load flake of those stations, not this
  package (the builder does nothing unless `-Dgulliver_blocks.showworld=true`).

## Open

- **Water across scales** waits for R12 water (D422–D426): the 1/8 channel by the normal pond (a sliver of water
  entered its first cells), the 1/2 channel after the normal stream, the 1/8 waterfall onto normal ground (it spreads
  as 1/8 water), the 2x pool's spill (2x water in its yard), the 1/8 garden by the stream. Built and left empty on
  purpose; nothing to change in the world when the fix merges, only rebuild it with the new jar.
- **Boats only at your size or bigger** waits for R12 boats (D438–D441); the lake's sign states the rule.
- **Seen in the game, for the owner or a later round:** a 1/8 or 1/4 sheep grazing turns the whole normal grass
  block under it to dirt, most likely (brown squares of normal dirt around the small pens in the screenshots). Tiny animals jump nearly as high as normal ones
  (Gulliver's jump law), which is why the small pens have a normal fence around them.
- The world was not opened again after the last fixes (owner: he tests it in game); the fixes are small and the
  builder logs zero problems.
