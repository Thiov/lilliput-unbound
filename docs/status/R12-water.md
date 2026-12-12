# Round 12 — water across scales, both directions (play-test 8)

Decisions D422–D425 (D426 unused), self-test part 33 (`debug/SelfTestR12Water`), client picture station
`client/WaterShots` (`scripts/watershots.sh`). Branch `worktree-agent-af55517552c8bccee` (from main 697b431).

The owner (play-test 8): "Water across scales: broken, both ways. A 1/8 channel built against a normal pond: the water
doesn't join, a gap stays between the 1/8 water and the normal water." Part 32 had logged the coarse-into-fine half
since round 9 (`selftest open R9`, 0 of 36 cells wet in both build orders).

## What was wrong, and why

DESIGN 6.5's mechanism was there: a cover (a slice of a coarse fluid) presents the fluid, and a fluid tick at a cover
spreads it into the fine cells beside it (`MixinFlowingFluid`). Traced at the channel's mouth, the fine level reads the
pond's slices correctly (sources), `canSpreadTo`/`getNewLiquid` would give the mouth flowing 7, and the write into the
channel passes the guard. What was missing:

1. **Nothing ever scheduled the slices' fluid tick** (coarse into fine). Vanilla schedules a liquid's tick when it is
   placed (`onPlace`) or a neighbour changes. Covers are written by the octree as structure, and the only wake was a
   cover's `neighborChanged` (`FluidMatter.wake`). A channel's inside is owned air that the octree's splits create
   without a write (no neighbour update); a pond filled beside an existing channel wakes nothing in the fine level;
   and a world loads with no tick pending. (R9's attempt woke covers in `onPlace`: the covers beside the channel's
   inside were mostly never stored, see 2, so there was nothing to wake.)
2. **The shell of covers (D36) was incomplete**: it was computed only around fine cells that were *written*. The air
   children of a split are written only where their chunk already holds data, and a coarse block that appears beside
   finer content (the pond filled beside a channel) got no covers at all until the fine content next changed. The
   client meshes the stored covers: where they are missing the 1/8 water draws a wall towards the pond, its surface
   sinks towards it, and the pond's own side face shows inside the channel (the before pictures).
3. **The slices' top was a full source** (the round-5 open item): a normal source's top 1/8 slice presented a source,
   so 1/8 water beside a pond stood a 1/8 block above the pond's drawn surface (and a 1/8 body floated there).
4. **Fine into coarse** needed no new logic: fine water spreading towards the pond stops at its slices (sources, or a
   film a fine fluid can't enter), so "a 1/8 stream reaching a normal lake simply ends there". The owner's gap was the
   dry stretch left by 1 (the owner's 1/8 bucket's water reaches seven cells; the rest of the channel waited for the pond) and
   the look of 2 and 3.

A slice that *did* get a tick could also have split coarse air beside the pond (flow-driven splitting from a slice),
letting the same water flow twice: in the world and as fine water.

## The fix

- **Wake slices as vanilla wakes a liquid (D423)**: `LatticeWorld.writeCover` schedules the fluid tick of every cover of
  the shell that presents fluid (new, changed or confirmed), so the shell's upkeep is the trigger. The shell is now
  complete: a split's air children enter the shell work even where nothing is stored for them
  (`LevelCellStore` → `structureWritten`), and a changed owner (`refreshOwners`) also brings in its covered cells on
  every face whose neighbour is split, at every finer lattice (`shellAround`/`faceLayer`), so a pond filled beside a
  channel gets its slices at once. Fine owners (1/2, 1/4 blocks) refresh their finer covers too.
- **A slice flows only into cells its own lattice owns (D423)**: `MixinFlowingFluid` answers `canMaybePassThrough`
  false for a cover's spread into a cell whose parent isn't split (`LatticeWorld.ownedAt`). Coarse air beside a coarse
  fluid is the coarse lattice's.
- **The slices follow the coarse surface (D422)**: `Seams.sliceFluid`/`sliceFill` (JUnit `SliceFillTest`), from the
  fluid's own height (amount / 9; the whole cell with the same fluid above it, a split cell above not counting,
  `LatticeWorld.fluidAbove`). A slice filled more than half is full (a source where the coarse cell is one), the slice
  the surface cuts thinner is a film of flowing fluid whose own height ends exactly at the coarse surface (a normal
  source's top 1/8 slice: amount 1, too thin to feed); above, empty. The client's frame view (`ClientFrames.slice`)
  uses the same rule. Covers follow the cell above their owner (`aboveChanged`).
- **A world saved without the tick still flows (D424)**: `LatticeLevel.startTickingChunk` wakes every stored cover
  presenting fluid in a fine chunk that starts ticking (`FluidMatter.wakeChunk`; sections without such covers are
  skipped by the palette). The owner's test-park pond fills its channel on the first load with this version.

## Decisions

| D | Decision | Why |
|---|---|---|
| D422 | **The slices of a coarse fluid follow its surface.** The surface is vanilla's own height of the coarse fluid (amount / 9 of its cell, the whole cell with the same fluid above it; a split cell above doesn't count: finer fluid there lies in its own cells). A slice the fluid fills more than half is full (a source where the coarse cell is one, else falling); the slice the surface cuts thinner is a film of flowing fluid whose own height ends exactly at the coarse surface (a normal source's top 1/8 slice is 1/9 full: amount 1); slices above are empty | A full top slice stood 1/8 above the pond's drawn surface (round 5's open item: a tiny floated a body height above normal water) and pulled the 1/8 water's surface there. An exact film for every partial slice was tried first: a flowing slice on a source slice never spreads sideways (vanilla's water hole), so a 1/2 channel beside a pond stayed dry and a normal bucket missed the top half of a 2x source (P5 round 3). "More than half" keeps every slice that holds a real share of the body a source that feeds and can be taken, and is exact where the error would be large (at 1/8 a full top slice errs 7/9 of a block, at 1/2 only 1/9) |
| D423 | **Slices are woken as vanilla wakes a liquid, and flow only into cells their lattice owns.** Every cover of the shell that presents fluid gets its fluid tick when the shell is brought in line around it (new, changed or confirmed); the shell is complete around owned cells (a split's children count even where nothing is stored, a changed owner checks its faces towards split neighbours at every finer lattice). A cover's spread into a cell whose parent isn't split is refused | The shell is exactly "a covered cell beside an owned cell", i.e. a liquid beside space it may flow into: keeping it is the natural trigger, and a tick with nothing to do costs one spread. Coarse air beside a coarse fluid is where the coarse fluid flows by itself; a slice splitting it would make the same water flow twice (in the world and as fine water) |
| D424 | **A fine chunk that starts ticking wakes the covers presenting fluid in it** | Vanilla saves a liquid's pending tick with its chunk; worlds saved before D423 (the owner's test park) have none, and their channels would stay dry until something beside them changed. Only sections holding such covers are read (palette test); a cover with nothing owned beside it ticks once and does nothing |
| D425 | **What sits on water treats a coarser source's surface film as the source body's top.** A lily pad or frogspawn placed by a finer body on coarser water goes above the film (vanilla places it in the cell above the top source it aims at; on a coarse source that cell is the film, which belongs to the coarse cell), and a film over a source slice supports it like a source | Since D422 a 1/8 lily pad on a normal pond aimed at the top source slice and tried the film's cell (refused: the coarse cell owns it), and the cell above the film has a flowing fluid below it, which vanilla's lily pad and frogspawn refuse. Above the film is where they lay before D422 (a 1/8 pad then sits 1/9 of a block above the pond's drawn surface, as before); placing into the film itself would need the normal source split into 1/8 water |

## Stations

Self-test part 33 (`SelfTestR12Water`, area origin 4096 + 2048 · 33, every pond a 3 x 3 of normal sources in a ring
under a roof so nothing flows or freezes in the world; the biome there is dark forest):

| | Station | Before the fix (8dedf60) | After |
|---|---|---|---|
| A | pond first, R9's 1/8 channel (floor, three-high walls) built beside it | 0 of 42 cells wet, 0 of 6 at the mouth | 42 of 42, 6 of 6 |
| B | channel first, the pond filled beside it 8 ticks later | 0 of 42 | 42 of 42 |
| C | 1/2 channel (two world cells, 1/2 floor) beside a pond | 0 of 8 | 8 of 8 |
| D | normal lava beside a 1/8 channel: flows in, no 1/8 lava source, nine normal sources kept (also after the restart) | 0 cells with lava | 42 with lava, 0 sources, 9 of 9 |
| E | the owner's case: a 1/8 channel two wide and seven deep dug through two bank blocks of 1/8 dirt, a 1/8 bucket of water at its far end | 17 of 32 wet, first dry cell at the mouth (`.......1234567S7`) | 32 of 32 (`87654321234567S7`), pond 9 of 9 |
| F | pond and channel built three ticks before the save as an older version left them (every fluid tick in the area cleared at every fine lattice, its 1/8 chunks ticking long before): dry and no tick pending at the pond's 1/8 cells beside the mouth at the save, wet after the restart | dry, and still dry after the restart | dry with nothing pending before, 42 of 42 after |
| G | pond and channel built 4 ticks before the save (ticks pending) | 0 of 42 after the restart | 42 of 42 |
| H | 1/8 water poured in the air above a pond: falls in vanilla's plus (five columns) and ends at the surface, no sheet on it, pond unchanged | (its first form expected one column and failed on vanilla's plus, also on main) | 5 falling cells, 0 lying |
| I | a 2x water source (lattice 1) beside a 1/8 channel; the 2x block stays one source | (added with the fix) | 42 of 42, the 2x source kept |
| A' | A after the restart | 0 of 42 | 42 of 42 |
| J | (after the merge into main, the integrator's question) a 1/8 body's uses on H's settled pond, looking straight down: a 1/8 spawn egg (eye 0.46 and 0.25 above the surface) makes a 1/8 pig, a 1/8 bucket fills, a 1/8 boat goes on the water, a 1/8 lily pad lies on it | — | on 38faec9: egg, bucket, boat, lily pad (on 23fa2c9, before D425: the lily pad failed, Fail[]) |

Part 32's open water log is removed (moved here).

Client picture station `client/WaterShots` (`scripts/watershots.sh 26.3 fabric`): the owner's case in a superflat
grass world (a 3 x 3 pond dug into the grass, the two bank blocks east of it 1/8 grass and dirt with the channel dug
through, a 1/8 bucket of water at the far end), pictures from above the mouth, along the channel and from above, and
two client checks (the client's channel layer wet from the pond to the far end; the pond's 1/8 cells beside the mouth
stored on the client and presenting water). Pictures in `docs/status/water/`:

| | Before (8dedf60 + the station) | After |
|---|---|---|
| client checks | FAIL: channel 17 of 32 wet (`.......1234567S7`), the pond's cells beside the mouth 0 of 14 stored | PASS: 32 of 32 (`87654321234567S7`), 14 of 14 (`SSSSSS1`: six sources and the film) |
| from above (`*_top.png`) | the 1/8 water stops half way, dry dirt between it and the pond | the channel full from the pond to the far end, joined at the mouth |
| over the mouth (`*_mouth.png`) | the pond's side face shows as a dark wall inside the dry channel | the 1/8 water's surface leaves the pond at the pond's height and slopes down the channel (vanilla's flowing water), no wall, no gap |

## Verification

| Check | Result |
|---|---|
| baseline: part 33 on the unfixed code (8dedf60, 26.3 Fabric) | place 1201 checks, **6 R12 failures** (A, B, C, D, E; H in its first form), verify 78, **4 R12 failures** (A, D after the restart, F, G); nothing else failed |
| `scripts/selftest.sh 26.3 fabric` (c5efccd, final) | place **1206** PASS, verify **78** PASS, 0 `selftest FAIL`, 0 torn light reads (rerun; the first run on c5efccd, beside a parallel run under a load of ~100, failed only R7 redstone's two comparators, see below; also passed on f52b371 and 37b9cc5) |
| `scripts/selftest.sh 26.3 neoforge` (c5efccd) | place **1206** PASS, verify **78** PASS, 0 `selftest FAIL` (also on f52b371 and bf57f1d) |
| `GB_SELFTEST_GULLIVER_JAR=…c288869…fabric-26.3.jar scripts/selftest.sh 26.3 fabric` (c5efccd) | place **1248** PASS, verify **78** PASS, 0 `selftest FAIL` (bf57f1d: the same on the second run) |
| `scripts/selftest.sh 1.21.11 fabric` (c5efccd) | place **1206** PASS, verify **78** PASS, 0 `selftest FAIL` (rerun; the first run, under a load of ~110, failed only R7 redstone's two comparators) |
| `scripts/selftest.sh 1.21.10 neoforge` (c5efccd) | place **1206** PASS, verify **78** PASS, 0 `selftest FAIL` (also on f52b371; on bf57f1d station F's first form failed, see below) |
| `scripts/quickcheck.sh` (all ten targets: build, JUnit incl. `SliceFillTest`, mixin checker, remapped jars) | **OK** on all ten on 37b9cc5 (the final fix code) and on c5efccd (final code), where 1.21.11 NeoForge's mixin checker first reported `ArmorStand` (R6's armor-stand mixin) not found while checking only 1332 references under a load of ~75 (javap reads failing; the class is in the patched jar); run again by itself it checked all 1338 and passed |
| `scripts/watershots.sh 26.3 fabric` (client) | before (8dedf60 + the station): FAIL (channel 17 of 32 wet, the pond's cells beside the mouth 0 of 14 on the client); after (2c1b814): **PASS** (32 of 32, 14 of 14), pictures checked by eye (`docs/status/water/`); `scripts/watershots.sh 26.3 neoforge` (25f809a): **PASS** (32 of 32, 14 of 14), the same pictures |

The stations that guard 6.5's other rules pass unchanged in every run above: P5's normal lava that 1/8 lava flows out of
but never multiplies, 1/8 water between two normal sources becoming a source, the taken 1/8 lava never coming back,
buckets at scale (P5 round 3, also a normal bucket taking a normal source out of a 2x source), the 1/8 basin whose
water leaves it and splits the normal air it flows into (flow-driven splitting), the water across a tile seam, and R6's
1/8 bobber floating in 1/8 water.

During the work: the first form of D422 (an exact film for every partial slice) failed P5 round 3's 2x bucket, left
station C dry (a flowing slice on a source slice doesn't spread sideways), and in one run made P3 gaps' "boat on water"
stations at lattices −1, −2, −3 fail at tick 6 (the lattice boat got a water push at landing that the normal one
didn't; not understood, not seen again with the final rule in any later run). R4T's "destroyed box spilled ... other 1
[oak_sapling]" failed once (an unrelated sapling fell into the box's area) and passed in every later run. Station F
was first built 13 ticks before the save: on 26.3 the pond's 1/2 and 1/4 slices (not cleared then) flowed into the
parts of the channel their lattices own; with every fine lattice cleared it passed on 26.3 (both loaders, with
Gulliver), but on 1.21.10 NeoForge something still woke the slices before the save (the whole channel wet; most likely
its chunks entering the ticking state again, which is D424's own wake). It is now built three ticks before the save,
too soon for any fluid tick, and checks that none is pending. Part 33 now forces and builds its area from tick 30, after
the other parts' busy first ticks.

R7 redstone's two normal comparators in subtract mode ("takes a 1/8 redstone block / 1/8 dust at its side") failed in
several runs while the machine's load was 55–115 (other sessions' servers and clients; up to six seconds a server
tick): their output was still 0 at tick 12, ten ticks after they and their input were placed, i.e. their first
scheduled tick had not run (their chunk not yet block-ticking). The same two checks fail on the base commit 697b431
(no R12 change) with Gulliver under the same load, and they passed in the reruns listed above. Counting: part 33 adds
20 checks to the place phase and 4 to the verify phase (the place phase counts 1206 lines of checks with it, 1186
without).

### After the merge (integrator's report: 1.21.11 Fabric once failed R7 entities' "1/8 spawn egg on normal water")

Not reproduced: R7's egg station passed in two 1.21.11 Fabric runs here on main 3fb7214 + station J, and in the
integrator's next run (gb-verify, 21:14). The egg's clip is SOURCE_ONLY, so it passes the 1/8 film and hits the source
slice under it (the pig appears at y 104.75, 6/8 into the pond); at R7's eye height that hit is 3.8 1/8 blocks away
(reach 4.5; before D422 it was 2.8). Station J checks the egg, a bucket and a boat on a settled pond on 26.3 and
1.21.11, and found the one real break: since D422 a 1/8 lily pad (and frogspawn) could no longer be placed on normal
water (D425, fixed).

Verification after the merge (main 3fb7214 + station J + D425):

| Check | Result |
|---|---|
| station J without D425 (23fa2c9 with J's final eye heights, 26.3 Fabric) | the lily pad fails (Fail[], 0 pads); egg, bucket, boat pass |
| `scripts/selftest.sh 26.3 fabric` (5fec7de) | place **1295** PASS, verify **79** PASS, 0 `selftest FAIL` (the pad at 1/8 y 8, on top of the pond's cell) |
| `scripts/selftest.sh 26.3 neoforge` (5fec7de) | place **1295** PASS, verify **79** PASS, 0 `selftest FAIL` |
| `scripts/selftest.sh 1.21.11 fabric` (5fec7de) | place **1295** PASS, verify **79** PASS, 0 `selftest FAIL` (the pad at 1/8 y 8; 1.21.x's `WaterlilyBlock`) |
| `scripts/quickcheck.sh` (5fec7de, ten targets) | **OK** on all ten |

## Open

- **The coarse side of the junction is drawn by vanilla's renderer against the split cell's aggregate.** The pond's
  surface corners at its edge average with the split cell's presented (volume) height, so the pond's edge dips a
  little where a channel opens beside it; in the pictures the junction shows no gap or wall. Exact per-face heights
  for split cells would need a client renderer hook.
- **Mixed lattices in one channel.** Each lattice's slices fill the space that lattice owns: R9's channel (walls three
  1/8 blocks high) is divided to 1/8 only up to its walls, so above them the pond's 1/4 and 1/2 slices fill it with
  1/4 and 1/2 water (station F showed it). That is 6.5's rule; surfaces of different sizes then meet inside the channel
  (not pictured). The owner's dug channel is 1/8 all through.
- The 1/2 and 1/4 top slices stay full (D422's "more than half"): a 1/2 body in normal water floats 1/9 of its block
  above the drawn surface, as before. At 1/8 the top slice is now the film: the round-5 open item "cover water surfaces
  present a full-height top slice" is fixed for 1/8 and finer on the server and in the client's frame view; the player
  scenario's normal-water stations (swimming, the 1/8 boat) were not run.
- Not run: the client pictures on 1.21.x and the older 26.x targets; the player scenario; `GB_SELFTEST_MIN_LATTICE=-5` (1/16 and
  1/32: D423's face scans grow with the number of fine lattices, 1364 cells a world face at −5).
- Freezing of 1/8 water in cold biomes is not covered by a station here (the stations are roofed, as the gotcha says).
