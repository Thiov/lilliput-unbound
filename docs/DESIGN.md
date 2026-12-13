# Lilliput Unbound (Gulliver Blocks 2) — The Lattice

Name (owner, 2026-12-08): the mod ships as **Lilliput Unbound**, slug `lilliput-unbound` on Modrinth and CurseForge, repository `Thiov/lilliput-unbound`; companion of Gulliver Unbound. The mod id stays `gulliver_blocks` (saves, item components and 1.x migration keep working); "Gulliver Blocks" in this document means the same mod.

Design and implementation specification. Written 2026-10-31. Supersedes the 1.x
"micro host / big block" implementation (last 1.x commit: 6ef3d7e).
**Build status: P0–P8 built (P1/P4 client awaiting the owner's play-test; P7 and P8 partly); see [Status](#status).**

> **Every block, every fluid, every item, at every size — and at your own size,
> the world works exactly like Minecraft.**

This document describes the complete idea and how to build it: the world model,
how blocks and fluids run at other scales, how bodies of other sizes move and
swim in them, how items scale, how you build and craft at any size, how all of
it is drawn and synced, how it stays compatible with Gulliver and other mods,
how it is tested, and the order to build it in. Every decision is recorded with
its reason (section 20).

---

## Status

Updated 2026-12-10 (round 5).

Scope (owner, 2026-10-31): Minecraft 26.3 only, Fabric and NeoForge; finish
P0–P8 there, then the owner play-tests; no ports (P9) until the owner says so.
The owner's design changes of the same day (tiles, cross-scale pistons,
boundary stamping, scale-aware world queries, light from the finer field,
conserved non-renewable fluids, one remaining limit) are written into the
sections below and logged as D27–D33.

| Phase | State |
|---|---|
| **P0 Foundation** | **Built and verified.** Below. |
| **P0b Range (tiles)** | **Built and verified** (D34). |
| **P2 Seams** | **Server part built and verified** (P2a, P2b below). Open: coarse-light shell (D39); occlusion bits and particle scaling are client work. |
| **P3 Bodies (Scale Frame)** | **Built and verified** (`frame/`, D40–D49, D110–D116, D140–D145, `docs/status/P3.md`): mobs, server players, item entities, falling blocks, boats, minecarts, projectiles (block hits in the lattice, entity hits in the world), primed TNT and TNT minecarts, player-steered vehicles, lattice-k nether portals to lattice k, anvils, plate/rail re-checks; scenarios bit-exact at −3..+2. Round 4: 16x and 32x (`SelfTestRange`: geometry, place/restart, big blocks, explosions, a falling mob and sand bit-exact), frames in pages (1/16, 1/32 matter, D181), the −5 falling-sand failures fixed (`Exporter.rehome`, D180), the portal flake's cause (a new entity after a dimension change, D183); **Gulliver bodies** framed through Gulliver's `ScaleFrame` API (Gulliver main eaad5fc, unreleased; `SelfTestGulliver`: 1/8 and 2x Gulliver mobs walk, fall, jump and swim bit-exact, D230–D239, `docs/status/R4-gulliver.md`). Open: client prediction, fishing hooks/fireworks/shulker bullets, end gateways, Gulliver *players* in frames and non-power-of-two residual sizes, a body crossing a page seam, walking/swimming at 16x/32x. |
| **P5 Matter** | **Built and verified** (`matter/`, D70–D78, D150–D155, `docs/status/P5.md`): export, explosions, conserved fluids, fine buckets, pistons across scales, escalation; round 3: coarse-light shell (dark 1/8 caves read 0), `useOn` items across scales, buckets in their own lattice incl. big sources, lava ignition, piston glue. Open: piston sliding, light view for k > 0 and pages, container items on other-scale blocks. (`Exporter.rehome` fixed in round 4, D180.) |
| **P6 Things** | **Built and verified** (`item/`, D50–D59, `docs/status/P6.md`); round 3 (D156–D158) bundles, ammo window and stations; round 4 (`SelfTestP6Rest`, D210–D215, `docs/status/R4-things.md`): all three verified unchanged, shulker boxes of other scales (contents, drops, restart), menu slots that skip `Slot.mayPlace` (shulker, brewing stand) and grindstone XP fixed. Open: the inventory badge and bundle tooltip scale mark (client), projectile scale, enchanting-table mixed scales, mob ammo. |
| **P1 See it** | **Built; golden images run unattended and pass** (`client/`, `network/`, D60–D69, D160–D167, `docs/status/P1.md`, pictures in `docs/status/golden/`, `scripts/golden.sh 26.3 <loader> [keep]`): lattices −3, −1, 1, 3 pixel-alike to lattice 0 (worst 0.15 %, distance fog at 8x), pool region checked separately; big-water double meshing fixed; clientbound `Light` packet and border light. Round 4 (D200–D209, D229, `docs/status/R4-client.md`): coarse blocks against the sky can be targeted (`Aim.beats`), golden pictures for crumbling, transparency, OIT, a chest lid and night pass on both loaders, lattice block entities get breaking overlays; **Sodium 0.9.4**: lattices drawn and matching (D229; water shading differs slightly). Open: an early lattice-3 chunk send, border light work on the server thread, Iris, golden at 16x/32x, client for 1/16 and 1/32 (pages share a client key). |
| **P4 Hands** | **Server built and verified, client written but never run** (`hands/`, D80–D89, D120–D129, `docs/status/P4.md`): ratio-law breaking with server-driven held mining, chipping, sweeping, placing, using with the 12.2 window and push rule, loader break/use events on Fabric and NeoForge (listeners in the self-test), beds and respawn in lattices (survives a restart), Chisel (flint 1/2 … netherite 1/32) and Lattice Wand with recipes and textures. Client: lattice targeting, outline, use prediction (needs the owner's play-test). Open: pick block, mining prediction and particles, slab/stair chisel octants, `useOn` items on lattice blocks, languages. |
| **P7 Life** | **Built and verified** (`life/`, D90–D94, D130–D139, `docs/status/P7.md`): path finding in the frame; natural spawning per lattice with per-lattice caps (1/8 monsters in a dark 1/8 cave, 1/8 pigs and cows on 1/8 grass, none without a near player); POI bridge (a 1/8 villager claims a 1/8 bed and bell, sleeps, takes a 1/8 fletching table, its golem spawns at 1/8, all after a restart); jumps in frame units. Round 4 (`SelfTestP7Rest2`, D190–D199, `docs/status/R4-life.md`): the villager flake's cause (a pre-bed stroll off the test floor) fixed in the test, despawn distances in lattice units, farmers harvest and sow in their frame, trampling, cats of lattice villages; phantoms, patrols and traders stay the world's by decision. Open: raids, bees, zombie sieges, POIs across tile seams, baby/breeding beds and bells in world units. |
| **P8 Ship** | **Pages, 1.x migration, config, languages built and verified** (D100–D109, D170–D179, `docs/status/P8-pages.md`, `docs/status/P8-ship.md`): 1/16 and 1/32 pages with band ticks fixed; 1.x worlds and items converted on load (fixtures from 1.x save code); `GBConfig` + settings screen (Mod Menu / NeoForge, never opened); 15 languages. Round 4 (`SelfTestCompat`, D220–D228, `docs/status/R4-compat.md`): `maxSplitCellsPerChunk`, `latticeBandwidthKB`, `latticeRenderDistance`, level allow/deny list (JourneyMap/Xaero skip lattice levels), claims verified with Open Parties and Claims, Jade plugin (client part never run), `-Pcompat=` dev runs from Modrinth Maven; EMI and Create wait for 26.3 releases. Open: JEI/REI/WTHIT plugins, Iris, client for pages, a real 1.x world, store page (text in `docs/store/lilliput-unbound.md`; 16x/32x advertised as experimental, D188). |
| **P9 Ports** | Approved by the owner 2026-12-11 (all of Gulliver's versions). **26.2 and 26.1.2, Fabric and NeoForge: built, server self-test 1185 + 74 and golden images on all four** (round 10, D409–D415, `docs/status/R10-ports.md`; one source tree written against 26.3, `versions/<mc>/remap.txt` and `//#if MC` blocks). **1.21.11 and 1.21.10, Fabric and NeoForge: built, server self-test 1185 + 74 on all four, golden images on both Fabric targets** (round 11, D416–D421, `docs/status/R11-ports.md`). **1.21.1, Fabric and NeoForge** (round 12, D445–D459, `docs/status/R12-port-1.21.1.md`). **1.20.1 on Forge, NeoForge and Fabric** (round 13, D470–D481, `docs/status/R13-port-1.20.1.md`) **and Forge on 1.21.1, 1.21.10, 1.21.11, 26.1.2, 26.2 and 26.3** (round 13, D490–D494, `docs/status/R13-forge.md`): server self-test 1332 + 80 on each, the shipped jars on production servers. All of Gulliver's versions and loaders are covered. |

**Round 8 (2026-12-11, same day)** (D381–D399): redstone — step-up/step-down dust across scales, deep split-cell changes and support shapes in the same tick, the side of direct updates from removed diodes/observers; blocks — slime, honey, turtle eggs, redstone ore, sculk, lava cauldrons across scales, NeoForge trample hooks, lightning in paged lattices, Gulliver's prick rule for scaled spines, the asked cell; entities — a server speed check for steered scaled boats (D380 clients keep zero corrections), shulker bullets and eyes of ender at scale, mobs and too-big items, leashed boats' lead scale; effects — command/structure/jigsaw/test block screens of lattices, lattice command blocks run in the world, the place sound only when the server placed. Open items are in each `R8-*.md`.

**Round 7 (2026-12-11, same day)** (D365–D380): block families — insertion keeps scale, cake portions, contact effects across scales (cactus/berries prick below 4x the block, fire/magma from 1/8, cobwebs/powder snow from 1/2), placing into replaceable world cells, lodestones, lightning rods, hopper minecarts; redstone — diode side inputs and repeater locks across seams, observers and fine→coarse shape updates in the same tick, quasi-connected 1/8 pistons, removed sources remembered per face, the experimental wire evaluator; entities — lattice-made mobs' gear at their scale, the holding law for mobs, leads keep scale, spawn eggs on normal water, explosion/splash/cloud particles at size, and **steering of scaled boats** (a server bug dropped every steered scaled vehicle from its rider's view each tick; client prediction for the steered vehicle, D380). Open items are in each `R7-*.md`.

**Round 6 / play-test 6 (2026-12-11)** (`docs/status/PLAYTEST-6.md`, `R6-*.md`, D310–D364): a crafting table of a world block no longer crashes the server; lattice sounds reach the acting player. **Items (D310–D319)**: one holding law, items up to 8x their body's size (supersedes D301 and the r <= 4 window of 10.2/12.1/25.2 and Appendix C); bigger items are inert, can't be picked up, taken from menus or kept when shrinking (creative exempt); armor only at your own size; Gulliver's `ItemScale.Holding`. **Effects (D320–D329)**: scaled ender chests, crafters and lecterns, sign editing, block-entity updates, left-click attack, item-use sounds, particles, broadcasts for framed players, jukebox songs, TNT hiss, step/landing effects, game events across scales. **Redstone (D330–D336)**: power through blocks of another scale, dust connects only where offered, dust to dust across seams, comparators. **Entities (D340–D344)**: boats, chest boats, carts, armor stands, spawn eggs, crystals, frames, paintings at their item's scale, scaled drops and mob loot, hanging things stay, maps. **Projectiles (D345–D349)**: born at their item's scale and flown in its frame, fishing bobbers. **Block families (D350–D353)**: soil of another scale for plants, spawners/trial spawners/vaults, beacons, conduits, bells, hoppers, dispensers. **Wand look (D360–D364)**: a black 3D rod with a white tip and the loaded block floating above it (replaces D304). Open items are listed in each `R6-*.md` and in SESSION_PROMPT's round-7 list.

**Round 5 (2026-12-10)**: play-test 1 fixed (`docs/status/PLAYTEST-1.md`): client marker shapes (D242, the jitter's root cause), client frame prediction for players with D240 lifted for predicting clients (D250–D259, `R5-frames.md`), items drawn at their scale with an inventory badge (D260–D265, `R5-items.md`), chip cracks, one mining law with Gulliver, sweeping below the handling window, what a body carries away (D243–D247, `R5-client.md`), the start-tiny design (section 24). Verified on both loaders: quickcheck; server self-test 911 + 65, with the Gulliver jar 948 + 65; golden images; and three new client checks that drive a real player: `scripts/playtest.sh` (16 stations at size 1 and 1/8, zero server corrections; a baseline without D242 counts 51–60), `scripts/framecheck.sh` (sizes 1/8–8, zero corrections, client = server), `scripts/itemcheck.sh`.

Verification on main after round 4 (2026-12-08, a2ab001): quickcheck on both loaders; server self-test **894 + 65 checks pass on both Fabric and NeoForge** (round 3: 800 + 58); minLattice −5: 928 + 78; maxLattice 5: 961 + 71; with Gulliver's ScaleFrame jar: 931 + 65 on both loaders; golden images pass on both loaders (six stages per lattice), Fabric with Sodium matches apart from water shading. The round-3 flakes (portal arrival, villager night) are explained and fixed in the tests (D183, D190). Round 3 (2026-12-08): quickcheck (build, JUnit, mixin checker) on both loaders; server self-test with all parts **800 + 58 checks pass on both Fabric and NeoForge 26.3** (round 2: 623 + 39); golden images pass at lattices −3, −1, 1, 3 (`scripts/golden.sh`, run by the client agent). Known flakes: P3 −3 portal second arrival, P7 villager night checks; known failures: P3-gaps falling sand under minLattice −5. Phase notes in `docs/status/` hold the full detail.

**What P0 contains** (`src/common/java/gulliverblocks`):
- `lattice/octree` — the ownership octree of section 4, written once against an
  abstract cell store with no Minecraft types: classify, place (with chipping of
  divisible coarser blocks), remove, split, join, coalescing, big-block
  placement and removal, clearing a box, repair of overwritten markers,
  verification of the invariant, statistics.
- `lattice/LatticeLevel` — the per-lattice `ServerLevel` (generated dimension
  type, void flat generator, derived level data, no entities, write guard,
  saves `lattice.dat`). `LatticeLevels` creates, registers (right after its
  world in the server's level map), reloads from disk and hides them
  (`levelKeys`, `DimensionArgument`). `LatticeGeometry` is the vertical layout
  (D16), `LatticeIndex` the chunks-with-data set (D17), `TicketMirror` the
  chunk-ticket mirroring (D22), `LatticeWorld` the per-dimension octree, guard
  (D20) and end-of-tick work (repairs, coalescing).
- `block/LatticeMarkerBlock` — `gulliver_blocks:split` and `gulliver_blocks:cover`
  (P0 placeholders: invisible, no shape, unbreakable, immovable, fluid-proof,
  wither/dragon-proof; D24).
- `/gulliver_blocks place|remove|owner|verify|stats` (positions in world
  coordinates, fractions allowed; the cell is the lattice-k cell containing the
  point).

**What P0b adds:** fine lattices live in tiles (`LatticeWorld.tile`, `tileAt`,
`levelOrCreate`; level ids `.../<k>/<tx>_<tz>`); `LatticeLevel` maps absolute
lattice coordinates to tile-local ones, its seam bands hold inert copies of
the neighbouring tiles' border rows (`mirrorToNeighbours`, `initBands`), writes
into a band are forwarded to the owning tile (`forwardBandWrite`), band chunks
never tick (`shouldTickBlocksAt`, `MixinServerLevelBands`), band copies don't
react to neighbour or shape updates (`MixinBlockStateBands`), and a band cell's
block entity is the owner's. The cell store, ticket mirror and level registry
work per tile; the octree core is unchanged (it always used absolute
coordinates).

**What P2a adds:** markers carry `opacity`, `light` and `fluid` properties
(8448 states each) kept current at the end of every tick (split aggregates
bottom-up, slices of changed owners); their collision, outline and support
shapes, redstone signals, comparator output and neighbour reactions are
computed live from the octree (`seam/Seams`), so a split cell is exactly the
union of its children and a cover exactly the slice of its owner. Fine
lattices read covered cells through the view (`LatticeLevel.getBlockState`)
and store a one-cell shell of covers around owned content (D36). Light
queries in the world and in fine lattices take every scale's light at that
spot (`LatticeWorld.composedLight`, `MixinServerLevelLight`). Sounds from a
lattice play in the world, volume × 2^k, pitch × 2^(−k/2).

**How P0, P0b and P2a are verified:**
- `src/test/java` (runs on every build): 11 JUnit tests of the octree,
  including the ownership property test of 21.5 — 10^5 random place / force
  place / remove / explode / fill operations over lattices −3..+3, the
  invariant verified over every touched area after each operation and over the
  whole region every 5000, coverage asserted (every lattice must hold data at
  some point; fine lattices peak at several hundred cells). Mutation-checked:
  disabling coalescing or leaving covers behind makes it fail.
- `scripts/selftest.sh 26.3 <fabric|neoforge>`: a dedicated server, twice on
  the same world. Phase `place`: registration, geometry, level order and
  hiding, `/execute in` refusal, scenarios (1/8 torch in air and back, 1/8 stone
  in stone, chipping and refilling, 2x block covers and forced replacement,
  `/setblock` over a split repaired), the write guard (refused into covered
  stone, splits normal air, coarse writes only into empty volume, no
  entities), 3 × 3000 random octree operations (three seeds, real block
  states including torches, grass and chests, so vanilla reacts to every
  write) on the real levels with the invariant verified after each, a closed
  1/8 water basin where vanilla flow fills all 35 cells, then is opened: the
  water leaves by splitting normal air, falls through more of it, and once the
  source is gone the split air coalesces back into normal air; then fixtures
  placed by command at lattices −3..+3 and 1/8 wheat on 1/8 farmland.
  Phase `verify` (after the restart): all 6 lattice levels reload, every
  fixture is back, the tree is valid, the 1/8 chunk is ticketed from its
  forced world chunk, and the 1/8 wheat random-ticks and grows (age 7).
  P0b adds to both phases: a 1/8 water channel and a 1/8 redstone line
  crossing the seam between 1/8 tiles 0 and 1 (world x 2,097,152) — redstone
  reads 13 before the seam and 8 at the end, water crosses and stops 7 cells
  from its source, exactly as inside one tile; every band copy equals the cell
  it mirrors; all of it again after the restart. And blocks beyond the old
  single-level range: 1/8 at x = z = 5,000,000 (tile 2 2) and 1/2 at
  x = 20,000,000, z = −20,000,000 (tile 2 −3), placed, valid, and back after
  the restart.
  P2a adds (phase 1): a 1/8 torch stands on a normal stone's opaque slice,
  stays when the stone becomes dirt and drops when it is removed; a split
  cell with a 1/8 floor collides exactly like the floor (top 0.125) for world
  collision queries; a normal redstone block powers a 1/8 wire (15) and a 1/8
  redstone block a normal wire (15), both go dark (0) when the source goes;
  the 1/8 lattice sees the inside of a normal block as its slice; a split cell
  half full of 1/2 water is water of amount 4 to the world; a 1/8 torch
  lights the world 1 block away with 6 (14 − 8), not the rounded 0.
  P2b adds: the 2x lattice sees a normal redstone block's cell as a split
  cell, the block powers a 2x wire next to it (15), and the wire goes dark (0)
  when the block is removed (through the world cover's port).
  Result 2026-10-31: 94 + 20 checks pass on both Fabric and NeoForge 26.3.
- `scripts/quickcheck.sh`: builds both targets (with the tests) and runs the
  static mixin checker.

**Known gaps overall** (each phase's status note has its own list): nothing
has been drawn yet (P1's renderer has never run: no game windows until the
owner's play-test); server players, Gulliver bodies (needs Gulliver 1.4's
ScaleFrame API) and non-living bodies don't move in frames yet; falling blocks
don't land in their lattice; item entities aren't framed (a 1/8 drop is
pushed out of a 1/8 hole); the coarse-light shell (D39); the open items of P4,
P7 and most of P8.

## Contents

1. Why 1.x can't become perfect
2. The promise (testable requirements)
3. Vocabulary
4. The world model: one world, many lattices
5. Lattice levels (storage)
6. How lattices touch each other
7. Bodies at scale: the Scale Frame
8. Things that move between lattices
9. Building, breaking, using
10. Items at scale
11. Crafting, smelting and obtaining
12. Interaction limits (who can do what to what)
13. Every block family, checked
14. Client: rendering
15. Networking
16. Gulliver integration contract
17. Other mods
18. Persistence, migration, repair
19. Performance model and budgets
20. Decisions log
21. Testing: the Scale Equivalence Harness
22. Roadmap
23. Honest limits
24. The start-tiny game (D241, round 5 design, built from round 6)
25. The Lattice Wand, holding and the Press (play-test 4)
Appendix A: Scale Frame method list. Appendix B: escalation table.
Appendix C: item law numbers.

---

## 1. Why 1.x can't become perfect

Gulliver Blocks 1.x *emulates* small and big blocks. A ⅛ block is an entry in an
8×8×8 grid inside one host block entity; a big block is a master plus fillers.
Everything a real block does had to be re-created by hand: guest block entities,
a write-redirect guard that catches `setBlock` calls, forwarded scheduled ticks,
a captured-write view for tree growth, a hand-written voxel fluid simulator,
forwarded particles, sounds, chest lids, TNT, doors, beds, bonemeal.

Each of those patches is a copy of vanilla behaviour that is *almost* right, and
every vanilla mechanic not yet patched is simply missing (fences don't join,
beds can't be slept in, comparators don't read scaled containers, micro water is
not real water so nobody can swim in it, modded blocks work only as far as they
happen to use the patched paths). The list never ends, because the approach is
"teach the host to pretend".

**2.0 inverts it: never re-implement vanilla — run vanilla.** A ⅛-scale block is
a completely ordinary block in an ordinary `ServerLevel` whose every block is ⅛
of a world block. Vanilla (and every mod) runs there unmodified, at 1×. The only
new code is the *seam*: how those levels are laid over the real world, how they
touch each other, and how bodies of any size experience them. The seam is finite
and fully specified below; the number of blocks it supports is unbounded.

## 2. The promise

Each line is a requirement and a test (section 21 turns every one into an
automated equivalence check).

| # | Requirement |
|---|---|
| R1 | Any block from any mod can exist at every supported scale (default ⅛, ¼, ½, 1, 2, 4, 8; extended 1/32 to 32). |
| R2 | A block at scale *s* looks exactly like the vanilla block, magnified by *s*: same models, same textures pixel for pixel, same animations, same block-entity renderers. |
| R3 | A block at scale *s* behaves exactly like the vanilla block when measured in *s*-sized units: same shapes, same ticks and timings, same redstone, same growth, same drops (at scale *s*), same sounds (pitched for size). |
| R4 | Fluids at scale *s* are real fluids of that lattice: a ⅛ water source spreads 7 ⅛-blocks, a 2× lava pool flows 3 two-blocks in the Overworld. Every fluid, vanilla and modded, with all its properties. |
| R5 | A body of size *s* in content of scale *s* moves, collides, steps up, jumps, climbs, swims, sinks, floats and drowns exactly like a size-1 body in normal content. A ⅛ player swims normally in ⅛ water; an 8× giant swims normally in 8× water. |
| R6 | Placing, breaking, using and targeting a block of scale *s* with a body of size *s* is exactly vanilla (placement rules, facings, slab halves, double blocks, break times, tool tiers, Silk Touch, Fortune). |
| R7 | Every item exists at every scale. Its stats follow physical laws relative to the user's size (section 10): matching size = exactly vanilla. |
| R8 | A scaled item is made only from ingredients of the same scale, in any recipe type, from any mod. |
| R9 | Scales mix freely in one build: a ⅛ lever on a normal wall, a 2× door in a normal house, ⅛ water running out of a normal pipe. Where scales meet, the result is physically sensible and defined (section 6). |
| R10 | Works with Gulliver bodies of any continuous size and with players who have no Gulliver at all. |
| R11 | Multiplayer-correct, saves and loads losslessly, survives mod updates. |
| R12 | Costs nothing where nothing is scaled. |

## 3. Vocabulary

- **Lattice _k_** — the grid of cubes with edge 2^k world blocks, aligned to the
  world origin. Lattice 0 is the normal block grid. Lattice −3 is the ⅛ grid,
  lattice 3 the 8× grid. Because every edge is a power of two, cells nest
  exactly: one lattice-k cell is exactly eight lattice-(k−1) cells.
- **Scale** — 2^k. Labels: 1/32, 1/16, ⅛, ¼, ½, 1, 2, 4, 8, 16, 32.
- **Lattice level** — the `ServerLevel` that stores lattice _k_'s blocks for one
  dimension (section 5). Lattice 0's lattice level is the real dimension.
- **Real cell** — a cell holding a block of its own lattice.
- **Split cell** — a cell whose volume is managed by the next finer lattice (it
  was "split" into 8). Stored as the marker block `gulliver_blocks:split`.
- **Covered cell** — a cell whose volume belongs to a block of a coarser lattice.
  Where it must exist as data it is the marker block `gulliver_blocks:cover`.
- **Owner** — for every point of space, exactly one real cell of exactly one
  lattice owns it (the **ownership invariant**, section 4).
- **View** — what a lattice level presents to code running in it: its own real
  cells, plus covered cells (coarser content, sliced) and split cells (finer
  content, aggregated), all expressed in its own block units.
- **Scale Frame** — running a body's physics inside the view of the lattice that
  matches its size, in that lattice's units (section 7).
- **Port** — a face of a split or covered cell through which redstone, fluid,
  light and neighbour updates cross between lattices (section 6).

## 4. The world model: one world, many lattices

Space is a sparse **octree** whose root level is lattice 0 and which extends
both ways: down (split cells, finer lattices) and up (big blocks of coarser
lattices covering lattice-0 cells).

```
lattice  2   [        2x oak log        ]                    (real, lattice level 2)
lattice  0   [cover][cover][cover][cover][stone][split ][air ]  (real world)
lattice -1                               [ . ][ . ][lever][ . ]  (inside the split cell)
```

**Ownership invariant.** Every point of space has exactly one owner: one real
cell of one lattice. A real cell at lattice _k_ means: at every finer lattice
the same volume is *covered*, at every coarser lattice the cell containing it is
*split* (directly or through intermediate split cells). Air is a real block like
any other.

**Operations** (all atomic, all server-side, all undoable as one step):

| Operation | Effect |
|---|---|
| **Split** a real cell at k | Its 8 children at k−1 become real. If the block is *divisible* (below), all 8 children get the same block (or the octants of its shape, see "shape division"); otherwise splitting is refused. The cell becomes `split`. |
| **Join** a split cell at k | Allowed when all 8 children are real, identical, divisible and carry no block entity, or are all air. The cell becomes that block again; children become covered. Happens automatically ("coalescing") whenever a change makes a split cell joinable, so the tree stays minimal. |
| **Place** a block of lattice k at cell c | c must be real and replaceable in its own view (vanilla rules). A big block (k>0) needs all 2^(3k) lattice-0 cells inside to be air or replaceable, or split cells whose whole subtree is replaceable; they become covered. A small block (k<0) needs every ancestor down from lattice 0 to be split or splittable: placing a ⅛ torch into a normal air cell splits the air cell to ½, ¼, ⅛ (air divides trivially). |
| **Remove** a real cell | It becomes air of its lattice (vanilla). Then coalescing runs upward. |

**Divisible blocks.** A block state is divisible when it can be cut into octants
that are themselves blocks of the same material:
- full-cube blocks without a block entity whose state properties are
  orientation-free or axis-like (stone, dirt, ore, planks, logs with `axis`,
  glass, wool, concrete, leaves, sand, gravel...): every octant is the same state;
- block-family shapes (vanilla `BlockFamily` data plus a data-driven
  `gulliver_blocks:division` map for mods): a bottom slab is the 4 lower octants
  of its base block, stairs are the 6 occupied octants of the base block, a
  double slab is the full base block;
- air and fluids divide trivially (a water source divides into 8 sources; a
  flowing level divides by height, see 6.5).
Everything else (torches, fences, doors, chests, modded machines) is
**indivisible**: it can exist at any scale, but a single one can't be cut.

Splitting a divisible block happens only where finer content is placed into a
coarser cell (section 4). Players don't carve normal blocks: the Chisel and
chipping were removed (owner, play-test 2, D271).

**Supported depth.** Lattices −3 to +5 (⅛ to 32×) are full citizens. Lattices −4
and −5 (1/16, 1/32) use paged storage (5.3) and ship after the core. The default
config enables −3..+3, matching Gulliver's default body range.

## 5. Lattice levels (storage)

### 5.1 One level per lattice per dimension

For every dimension D that has scaled content and every lattice k ≠ 0, Gulliver
Blocks creates a server level with id
`gulliver_blocks:lattice/<D namespace>/<D path>/<k>` for a coarse lattice (e.g.
`gulliver_blocks:lattice/minecraft/overworld/3`) and
`gulliver_blocks:lattice/<D namespace>/<D path>/<k>/<tx>_<tz>` for each tile of
a fine one (e.g. `gulliver_blocks:lattice/minecraft/overworld/-3/0_0`, 5.3). It is a subclass
`LatticeLevel extends ServerLevel`, created at server start for every lattice
that has saved data and on demand for new ones, registered in the server's level
map so vanilla saving, chunk storage, ticking and lighting all work (the
technique of runtime-world libraries such as Fantasy: construct the level with
its own `LevelStorageAccess` sub-directory and chunk generator, put it in
`MinecraftServer.levels`, fire the loader's level-load event; removal on
shutdown only), with a generated dimension type:

| Field | Value |
|---|---|
| `min_y`, `height` | the parent's range divided by 2^k, rounded outward to multiples of 16. At +1: −32, 192. At +3: −16, 64. Where the pure range doesn't fit a level's limits, the cells are stored shifted (D16): Overworld at −3 covers absolute lattice y −512..2560, stored as level y −1536..1536 (offset 1024). |
| `coordinate_scale` | 1 (portals are handled by the parent, section 8.6) |
| `has_skylight`, `ultrawarm`, `natural`, `piglin_safe`, `bed_works`, `respawn_anchor_works`, `has_raids`, `monster_spawn_light_level`, `infiniburn`, `effects`, `ambient_light`, `fixed_time` | copied from the parent dimension type, so lava flows like the Nether in a Nether lattice, beds explode there, water evaporates there |
| generator | none (void); chunks are only ever created by Gulliver Blocks |

Coordinates: lattice-level block (X, Y + yOffset, Z) is the cube
`[X·2^k, (X+1)·2^k) × [Y·2^k, …) × [Z·2^k, …)` of the parent dimension. No
allocation tables: horizontally the map is a pure scale, vertically a pure
scale plus a constant offset that is 0 unless the level limits force one (D16),
so neighbourhood in the world is neighbourhood in the lattice level and every
vanilla neighbour rule works across chunk borders by construction.

Lattice levels are **never visible as dimensions**: no portals lead there, no
player is ever in one, `/execute in` refuses them, `MinecraftServer.getAllLevels`
still lists them (vanilla needs that to save and tick them) but every level is
tagged `gulliver_blocks:lattice` so mods can skip them, and a shared helper
`LatticeLevels.isLattice(level)` is offered (section 17).

**Ticking.** A lattice level ticks in the same server tick as its parent, right
after it (block ticks, fluid ticks, random ticks at the gamerule's rate,
block-entity tickers, block events, raids none, weather mirrored from the
parent, time mirrored from the parent). It never ticks entities (it has none;
section 8.1).

**Chunk loading.** A lattice chunk is loaded exactly while the parent region it
maps to is loaded *and* the chunk has data. Gulliver Blocks mirrors the parent's
chunk tickets: when a parent chunk enters the ticking range, the lattice chunks
over its footprint (8×8 lattice chunks per world chunk at −3, one lattice chunk
per 8×8 world chunks at +3) receive a matching ticket — but only those whose
"has data" bit is set in the lattice's region index (a 1-bit-per-chunk sidecar
file per region, `lattice_index.dat`). Empty lattice chunks are never created,
loaded or saved. Reads of a position with no chunk are answered by the view
function (5.2) without creating anything.

### 5.2 The view of a lattice level

`LatticeLevel` overrides every block read path so that code running in it sees
the complete world at its scale:

- `getBlockState`, `getFluidState`, `getBlockEntity` (null for virtual cells),
  `getChunk(x, z, status, load)` (returns a `VirtualChunk` — an
  `EmptyLevelChunk` subclass whose sections are generated by the view function —
  instead of null or a generated chunk), `getChunkForCollisions`,
  `isEmptyBlock`, `getHeight(Heightmap…)`, `getBrightness`, `getRawBrightness`,
  `getLightEngine` (composed, 6.6), `getSignal`/`hasNeighborSignal` (ports, 6.4).

The **view function** for a lattice-k position p that holds no real data:
1. Find the owner by walking up: the parent position at k+1, k+2, … until a
   level whose cell is real (the coverer) or the lattice-0 world.
2. If the owner is coarser: return the **slice** of the owner's block state for
   p's sub-cube (6.1).
3. If p's cell is split: return the **aggregate** of its children (6.2).

Within loaded lattice chunks that contain real data, covered and split cells are
**materialized** as marker blocks (`cover` and `split`) so that code paths that
read chunk sections directly (light engine, path-finding regions, the client
mesher, structure saving) see them without going through the overrides. The
view function and the markers always agree; a debug command
`/gulliver_blocks verify` checks it.

### 5.3 Pages (vertical) and tiles (horizontal)

A level is bounded twice: at most 4064 blocks tall (y in [−2032, 2032)), and
±30,000,000 blocks wide. Fine lattices outgrow both, so a fine lattice is not
one level but a set of **lattice levels, one per occupied piece**:

- **Tiles (horizontal, every fine lattice).** A fine lattice k < 0 is cut into
  square tiles of W × W world blocks with W · 2^|k| ≤ 2^24 (lattice −1:
  W = 2^23, −2: 2^22, −3: 2^21, −4: 2^20, −5: 2^19). Tile (tx, tz) covers world
  x in [tx·W, (tx+1)·W) (same for z) and is its own lattice level, keyed by
  (dimension, k, tx, tz), with level coordinate
  `x_level = (x_world − tx·W) · 2^|k| − 2^23`, so every tile's coordinates stay
  inside [−2^23, 2^23), far within the level bound.
- **Pages (vertical, only where a fine lattice is taller than 4064).** Overworld
  at 1/16 needs 6144: page n holds parent heights [n·H, (n+1)·H). Pages and
  tiles combine: a level is keyed by (dimension, k, tx, tz, page).
- **Seam bands.** Every tile and page carries a 16-block band along each edge
  it shares with a neighbour: read-only mirrors of the neighbour's border rows,
  kept in sync on every block change, so every local neighbour read (fluids,
  redstone, shapes, light) is exact across the seam. Writes into a band are
  forwarded to the owning level. Long-range effects (falling fluids, beacon
  beams, light columns, falling blocks, pistons) cross a seam through those
  forwarded writes.
- **Lazy.** A tile or page is created on the first write into it and costs
  nothing before. Coarse lattices need neither (their coordinates shrink).
- The octree works in absolute lattice coordinates (world · 2^k, at most
  ±2^30 at 1/32, an int); only the cell store maps them to (level, position).
  Scale Frames (7) pick the tile containing the body; a body straddling a tile
  edge reads the seam band.

### 5.4 Range

With tiles, scaled content and scaled bodies work anywhere inside the
±30,000,000 world, at every enabled lattice. The cost is one extra level per
occupied tile or page.

## 6. How lattices touch each other

Every cross-lattice rule follows one principle: **each lattice sees its
neighbours as what they physically are at its own scale.** A ⅛ lattice sees a
normal stone as a huge block of stone; an 8× lattice sees a split cell full of
tiny things as a lump with a shape. Nothing reaches across lattices by any other
path.

### 6.1 Coarser content seen from finer: slices and covers

A covered cell at lattice k shows the **slice** of its owner's block: the part
of the owner's shapes that falls inside the cell, scaled up by 2^(owner−k).

The marker block `gulliver_blocks:cover` has these state properties, computed
once when the cover is materialized and again when the owner changes:

| Property | Meaning |
|---|---|
| `fill` (none / full / partial) | slice of the owner's collision shape; partial slices read the exact shape from the owner on demand, cached per (owner state, sub-cube) |
| `occlusion` (0..63 bit mask of full faces) | for face culling, `isFaceSturdy`, support checks (a ⅛ torch can stand on the top of a normal slab: the slab's slice is sturdy on top) |
| `opacity` 0..15, `emission` 0..15 | light, from the owner (`getLightBlock`, `getLightEmission` are per-state in 1.21.2+, so they must be properties) |
| `surface` (normal, slippery, very_slippery, bouncy, sticky, slow, soul) | friction, speed and jump factor and fall behaviour of the owner's top face, so a ⅛ body slides on normal ice and sinks into normal soul sand |
| `fluid` (none, or the owner's fluid with a level) | the owner's fluid as fine sources/flows (6.5) |

A cover has no behaviour of its own: it is immovable (`PushReaction.BLOCK`),
never replaceable, has the owner's hardness for explosions (scaled, 8.5), plays
the owner's sounds, and **every interaction with it is the owner's**: breaking a
cover breaks (or chips, 9.2) the owner, using a cover uses the owner, picking a
cover picks the owner's item. Code in the finer lattice that tries to *write* a
cover (fire spreading into a coarse log, a ⅛ piston pushing a normal block)
goes through the **escalation table** (Appendix B): by default the write is
refused, the few physically meaningful ones are forwarded to the owner with a
size-dependent chance.

Covers also exist in lattice 0, under big blocks: a 2× stone owns 8 world cells,
each a `cover`. This is how every vanilla code path in the real world — path
finding, mob spawning, collision, light, fluids, pistons, explosions — sees big
blocks correctly without knowing about them.

### 6.2 Finer content seen from coarser: split cells

The marker block `gulliver_blocks:split` stands where a cell has been split. Its
state properties summarise the children and are recomputed when any descendant
changes (a dirty flag per split cell, resolved at the end of the tick, bottom
up):

| Property | Aggregate rule |
|---|---|
| `fill` | union of the children's collision shapes, scaled down (exact `VoxelShape`, cached by the subtree's version) |
| `occlusion` | a face is full when every child face on it is full and opaque |
| `opacity` | minimum child opacity along the cell (light passes where anything lets it) |
| `emission` | `floor(max child emission × 2^(k_child − k))` — a ⅛ torch (14) reaches 1.75 normal blocks, so it shows as 1 in lattice 0 (6.6) |
| `fluid` | majority fluid of the children by volume; amount = filled volume in eighths (vanilla levels 1–8); a source when every child is a source |
| `surface` | taken from the children under the cell's top face, majority by area |

Splits behave like covers otherwise: immovable, not replaceable, and every
interaction is routed to the child under the cursor (9.1).

### 6.3 Neighbour and shape updates

When a cell changes at lattice k:
1. vanilla notifies its neighbours inside lattice k;
2. the **ports** on the cell's faces that touch a split or covered neighbour
   forward a `neighborChanged` (and `updateShape` with the slice or aggregate
   state) to the cells across that face in the other lattice, in that lattice's
   own coordinates and units;
3. the cell's ancestors' split aggregates are marked dirty, and covers below a
   changed big block are re-materialized.

Because the forwarded state is the slice or aggregate, vanilla's own rules
decide what happens: a ⅛ fence next to a normal fence post connects if it
touches the post's solid slice (sturdy face) and doesn't if it touches the gap
— exactly what a real small fence would do.

### 6.4 Redstone across lattices

Redstone is electrical, so it crosses scales. A port face carries signal both
ways:
- **fine → coarse:** the split cell's signal out of face F is the maximum
  signal that any child on F emits towards F (direct and indirect, strong and
  weak kept apart). A ⅛ redstone torch on the edge of a split cell powers the
  normal redstone wire next to it.
- **coarse → fine:** every child cell on face F of a split cell receives the
  coarse neighbour's signal through F. A normal lever next to a split cell
  powers every ⅛ wire touching that face.
- **A source's reach counts in its own scale (D427, owner, play-test 8).** A
  source powers what vanilla says it powers, measured in its own blocks: a ⅛
  lever, button, plate, lightning rod or sculk sensor the ⅛ block it stands on, a
  ⅛ torch the ⅛ block above it, a ⅛ repeater, comparator or observer the ⅛ block
  in front of it, ⅛ dust the ⅛ block under it and the one it points into. Where
  that ⅛ block is part of a coarser block, only that ⅛ part of the coarse block is
  powered: a consumer beside the coarse block sees it powered only where a powered
  ⅛ part lies on the coarse block's face toward the consumer (a ⅛ consumer reading
  one ⅛ cell of the coarse block: only where the powered part is that cell). The
  coarse block's power toward a consumer is the strongest of what powers it whole
  (sources of its own or a coarser scale) and of the powered finer parts on that
  face (D428). So a ⅛ lever on the far side of a normal stone doesn't open the
  normal door beside the stone (it is seven of its own blocks away), the same
  lever on the stone's edge by the door does, and so does a ⅛ lever on the floor
  right beside the door. A normal lever still powers its whole normal stone, so
  every ⅛ door, lamp or dust touching any face of the stone is powered; one scale
  up, a normal lever on a 2× stone powers only its normal block of it. Weak
  signals (a source, or a finer block it powers, touching the consumer's face)
  were local already; dust to dust, diode side inputs, comparators reading
  containers and observers are contact rules and don't change (D429).
- Comparators read containers across lattices through the same port (the fine
  comparator reads the slice's owner container; the coarse comparator reads the
  child containers on that face, the strongest wins).
- Timing is each lattice's own: a ⅛ repeater delays 1–4 redstone ticks, like
  every repeater. Scale does not change time.

### 6.5 Fluids across lattices

Fluids are where 1.x hurt most, and where the lattice model is strongest.

**Inside a lattice** fluids are vanilla `FlowingFluid`s in a vanilla level: a ⅛
water source makes a ⅛ river that runs 7 ⅛-blocks, falls, makes ⅛ waterfalls,
infinite-source rules apply, ⅛ lava meeting ⅛ water makes ⅛ cobblestone,
obsidian and basalt by vanilla rules, modded fluids do whatever their mod says.

**Coarse fluid into fine content.** A coarse fluid cell seen from a finer
lattice is a body of fine fluid: a normal water source covering a split cell's
neighbour shows, in the finer lattice, as fine *sources* in every slice cell
below the coarse surface. The slices follow the surface vanilla draws and
measures (D422): the fluid's own height (amount / 9 of its cell; the whole
cell when the same fluid is above it, a split cell above doesn't count). A
slice the fluid fills more than half is full (a source where the coarse cell
is one, else falling fluid); the slice the surface cuts thinner is a film of
flowing fluid whose own height ends exactly at the coarse surface (the top ⅛
slice of a normal source is 1/9 full: amount 1), too thin to feed anything;
slices above it are empty. So ⅛ water beside a normal pond stands at the
pond's surface, and a ⅛ body floats there. Fine fluid logic does the rest:
water flows out of the normal stream into the ⅛ house and floods it, by
vanilla rules. A slice's fluid tick is scheduled as vanilla schedules a
liquid's (D423): when the shell of covers around owned cells forms or
changes (an owned cell appears, also by a split, or a fluid owner appears or
changes beside owned cells), when a fine neighbour changes, and when a fine
chunk starts ticking, so a world saved without the tick still flows (D424).
A slice flows only into cells its own lattice owns (inside split cells): coarse
air beside a coarse fluid is the coarse lattice's, where the coarse fluid flows
by itself at its own scale. What sits on water (a ⅛ lily pad, frogspawn) treats
a coarse source's film as the top of the body: it goes above the film, on top
of the coarse cell, and lies on it (D425).
The coarse fluid itself never enters the split cell (to lattice 0 the split cell
is solid where its aggregate is solid and fluid where its aggregate is fluid).

**Fine fluid out into coarse space: flow-driven splitting.** When a fine fluid
spreads (or falls) into a cell that is covered by *coarse air*, the coarse air
cell is split (air divides trivially) and the fine fluid continues in the new
fine cells. A ⅛ waterfall falling off a normal table splits each air cell it
falls through, then pools on the floor as ⅛ water. Coalescing joins the cells
back into air when the fluid is gone. A per-chunk budget (19) bounds how many
cells a fluid may split per tick; the rest waits in the scheduled-tick queue
(vanilla fluid ticks are already delayed, so this never shows).

**Fine fluid into coarse fluid** of the same type merges: a ⅛ stream reaching a
normal lake simply ends there (the slices of the lake are already sources).
Different types meet by the finer lattice's vanilla rules (⅛ lava into normal
water: the slices are water sources, so the ⅛ lava turns to ⅛ obsidian or
cobblestone at the boundary — not the whole lake).

**Buckets** pick up and place fluid at the bucket's scale (10.6). A ⅛ bucket
emptied into normal space places a ⅛ source (splitting as needed).

**Volume.** A source at lattice k is 2^(3k) world block volumes, and splitting
a source into 2^(3|Δ|) finer sources conserves that volume exactly.

- **Renewable fluids** (water, and modded fluids whose `FlowingFluid` makes
  new sources, `canConvertToSource`) stay fully vanilla at every scale:
  infinite-source rules apply in every lattice as usual.
- **Non-renewable fluids** (lava, and modded fluids not marked infinite) are
  conserved across scales. A coarse source becomes fine sources only by being
  consumed: when finer content takes fluid from it (a fine bucket, a fine
  flow pulling a source out of a slice), the coarse source cell is split into
  its 2^(3|Δ|) fine sources and the taken one is removed; the coarse source
  is gone. Slices of a coarse non-renewable source let fine fluid *flow* from
  them but never count as sources a fine lattice can multiply. Flowing fluid
  never creates a source across a seam in either direction.
- Converting buckets between scales in the Gulliver Press (11.4) conserves
  volume exactly (1 bucket ↔ 8 half-buckets).

### 6.6 Light

Each lattice level runs vanilla's light engine on its own blocks, so a ⅛ torch
lights 14 ⅛-blocks (1.75 world blocks), a 2× glowstone lights 15 two-blocks (30
world blocks): light falls off per block of its own lattice, which is exactly
"the same light at that size".

What a lattice-k position finally shows is composed:
`light(p) = max(own_engine(p), parent_light(p))`
- `own_engine` is the lattice level's block light (sky light disabled there);
- `parent_light` is the light of the owner context at p, sampled from the
  coarser world and interpolated trilinearly between the coarse cell centres,
  for sky and block light separately (so a ⅛ room under a normal roof is dark,
  and sunlight through a normal window falls on a ⅛ floor exactly where the
  window's light reaches).
Coarser lattices see fine light **from the finer field itself, with no
rounding**: every gameplay light query at a coarse position (block light, raw
brightness, `getMaxLocalRawBrightness`, the light read by mob spawning, crop
growth, mob burning, daylight sensors) returns
`max(coarse light, the finest light at that position)`, where the finest light
is the light the finest lattice holding content around that position has
computed there (its own engine, its own block units, mapped to the position).
A 1/8 torch therefore lights exactly 14 1/8-blocks — 1.75 world blocks — in
the eyes of every scale: a normal zombie 1 world block from it stands in its
light just as a 1/8 zombie would. The split aggregate's `emission` (6.2) is
only a hint for the coarse light engine's own propagation; queries never
round to it.
The client composes the same way (14.3), so what is drawn and what gameplay
sees agree.

### 6.7 Sounds and particles

A sound emitted in lattice k plays at the world position with volume × 2^k
(capped by vanilla's attenuation range rules: volume > 1 widens the range) and
pitch × 2^(−k/2) — the same √ curve Gulliver uses for bodies, so a ⅛ chest
squeaks and an 8× door booms, and a ⅛ player (whose Gulliver listener pitch is
relative) hears the ⅛ chest at its normal pitch.

A particle emitted in lattice k is mapped to world coordinates, its velocity
multiplied by 2^k, and its size multiplied by 2^k (a `ScaledParticleOption`
wrapper for every particle type, applied through the particle engine's
`createParticle` hook, so modded particles scale too).

### 6.8 World queries see every lattice

Code that never runs inside a lattice still sees scaled content where it
asks the world about blocks. These world queries are scale-aware and answer in
world units, built from the slices and split-cell aggregates:

- block collision shapes for a box (`getBlockCollisions`, `noCollision`,
  `collidesWithSuffocatingBlock`, `findSupportingBlock`): a split cell
  contributes the exact union of its children's shapes, a cover the slice of
  its owner;
- ray casts (`clip`, `clipWithInteractionOverride`): the ray continues into
  split cells and hits the real fine block, returning a lattice hit (9.1);
- fluid state and fluid height (`getFluidState`, the fluid-height scan of
  `updateFluidHeightAndDoFluidPushing`, `isInWater`-style checks): split cells
  report the aggregate fluid with its real surface height.

So an entity whose movement never reaches vanilla's `move`/`travel` (a modded
vehicle, a custom projectile) still collides with, stands on and floats in
scaled blocks. The Scale Frame (7) stays the way bodies get vanilla movement
*feel* at their own scale; these queries are what makes everything else
correct.

## 7. Bodies at scale: the Scale Frame

### 7.1 The idea

Entities never live in lattice levels. Every entity stays in its real dimension,
tracked, rendered and targeted exactly as now — with its Gulliver size.

But its **physics** runs in the frame of the lattice that matches its size:
each tick, for the duration of its movement code, the body is presented to
vanilla in lattice-k units inside lattice k's view. A ⅛ player, for its own
movement, *is* a size-1 player standing in a world where ⅛ blocks are normal
blocks and normal blocks are 8× giants. Vanilla's own `travel`, `move`,
`collide`, fluid pushing, step-up, ladder climbing, bubble columns, cobwebs,
powder snow, honey, slime and soul sand run unmodified, and every number they
use is automatically right for that size. This is what makes R5 exact rather
than approximate — nothing is re-implemented.

### 7.2 Frame selection

- `k_e = round(log2(size))`, clamped to the enabled lattices. A Gulliver body of
  size 0.3 has k_e = −2 (¼) and a **residual** size 0.3 / 0.25 = 1.2 inside the
  frame; Gulliver applies its own size rules to the residual (16.2).
- A body with no Gulliver size (no Gulliver installed, or size 1) has k_e = 0:
  its physics runs in the real world, where scaled content is visible as covers
  and splits. Nothing about it changes.
- Hysteresis: k_e changes only when log2(size) crosses the midpoint by 0.05, so
  a body resizing slowly doesn't flip frames every tick.

### 7.3 Entering and leaving the frame

`ScaleFrame.run(entity, k, Runnable physics)`:

1. Save the body's position, old position, velocity, bounding box, dimensions,
   eye height, fall distance, `xo/yo/zo`, `walkDist`, `moveDist`,
   `onGround`, `horizontalCollision`, `verticalCollision`, `wasTouchingWater`,
   `fluidHeight` map, `stuckSpeedMultiplier`, `blockPosition`, `chunkPosition`,
   `feetBlockState`, `inBlockState`, `mainSupportingBlockPos`.
2. Write the frame values **directly into the fields** (accessor mixins), not
   through `setPos` — so no section move, no tracker update, no event fires:
   position and every length divided by 2^k, velocities divided by 2^k, the
   cached block positions recomputed in lattice coordinates.
3. Make `entity.level()` return lattice k's level for this thread while the
   frame is active (a `ThreadLocal` checked by one mixin on `Entity.level()`;
   one int compare when inactive).
4. Run the physics.
5. Read back every changed field, multiply lengths and velocities by 2^k, write
   them through the normal setters (`setPos`, `setDeltaMovement`,
   `setOnGround`…) so the real world sees one ordinary move.

What runs inside the frame is listed exactly in Appendix A (movement, fluid
state update, inside-block effects, step sounds and step effects, fall handling
before damage, climbing, supporting-block search, `isInWall`, swimming pose
checks, powder snow freezing, bubble column, honey slide, elytra collision).
What never runs inside: damage application, AI goal selection, network sync,
interaction with other entities, inventory. Those stay in world units.

**Other entities inside a frame.** While a body is in frame k, entity queries
made from lattice k (`getEntities(AABB)`, entity collisions, pressure plates
counting bodies, tripwires, sculk, a bed checking for monsters) go through the
**Entity Window**: the box is mapped to world coordinates, the real world's
entity sections are queried, and the results are filtered by their *world*
boxes (never by the framed body's temporary fields). The framed body itself
appears with its framed box. Entity-to-entity pushing stays in world units;
a boat's or minecart's contact zone and pickup speed are measured in its frame
(D440, D441), and a boat pushes a body of another size at the smaller one's
scale (D440).

**Block code that touches a framed body.** `entityInside`, `stepOn`, `fallOn`,
`updateEntityMovementAfterFallOn`, projectile hits are called by vanilla from
inside the frame with lattice k's level and lattice-k positions, so a ⅛ cactus
pricks, a ⅛ sweet berry bush slows, a ⅛ bubble column lifts, a ⅛ slime block
bounces — all with vanilla code and vanilla constants, correct at that size.

### 7.4 The two-layer physics rule (and Gulliver)

Gulliver gives bodies size rules that are *not* similarity rules on purpose
(square–cube law: tinies are light, giants are heavy). Gulliver Blocks keeps
both, with one rule that decides which applies:

- **Kinematics** — how a body moves through blocks and fluids (walking speed,
  jump arc, step height, swimming, climbing, collisions, buoyancy) — always run
  in the body's frame. At any size, moving through your own scale feels
  vanilla.
- **Body rules** — damage, fall damage, knockback received, health, hunger,
  reach, carrying, trampling, breath gusts — stay Gulliver's, computed in world
  terms from the body's real size, applied after the frame ends.

To make the two meet without double-scaling, Gulliver (≥ 1.4) reads sizes
through its `ScaleFrame` API (16.1): inside a frame, Gulliver's own movement
mixins see the residual size (≈1), so they leave vanilla's numbers alone; its
body rules see the real size.

Example, a ⅛ player stepping off a normal table (1 world block = 8 frame blocks):
the fall itself is vanilla in frame (it takes as long as a normal player falling
8 blocks); the fall *damage* is Gulliver's rule for a ⅛ body falling one world
block: Gulliver keeps a ⅛ body safe up to 1.14 world blocks and charges about a
third of vanilla's damage per block beyond, so the tiny lands unhurt — the
square–cube law, a body rule. Two settings choose the other taste where the
layers disagree:
- `frame.gulliverFalling` (default **on**): Gulliver's lower terminal velocity
  for tinies (the "leaf-light drift") caps frame kinematics;
- `frame.coherentFallDamage` (default **off**): fall damage is vanilla's,
  measured in frame blocks (a ⅛ body falling off a normal table takes what a
  normal player takes falling 8 blocks) — perfect similarity instead of
  square–cube.

### 7.5 Worked examples

**A ⅛ player swims in ⅛ water.** k_e = −3. In frame the player is size 1 in
lattice −3, the ⅛ water is plain water there: `updateInWaterStateAndDoFluidPushing`
finds it, `isInWater` is true, the swimming pose and `travel`'s water branch use
vanilla constants, the oxygen bar drains when the eyes are under the ⅛ surface,
and the player surfaces when they swim up. Bit for bit the same as a normal
player in normal water, divided by 8.

**An 8× giant swims in 8× water.** Same, with k_e = 3.

**A normal player in a ⅛ pond (two ⅛ blocks deep).** k_e = 0: the pond is a row
of split cells whose aggregate fluid is level 2 water. The player is a normal
player wading through 1/4-block-deep water: wet feet, no swimming, no
drowning — exactly what a normal player in a 2/8-deep puddle should get.

**A ⅛ player falls into a normal lake.** k_e = −3: the lake is covered cells,
seen in frame as fine water sources down to the lake's surface: the tiny swims
in it like an ocean (8× its normal depth).

**An 8× giant wades through a normal river.** k_e = 3: the river is lattice-0
content inside split cells of lattice 3 whose aggregate fluid is a fraction of
an 8× block: ankle deep, as it should be.

### 7.6 Mobs

Mob physics run in frames exactly like players'. Mob **path finding** runs in
the mob's frame too: `PathNavigationRegion` is built from lattice k_e's view
(its `getChunk` returns real or virtual lattice chunks), so a ⅛ zombie paths
through ⅛ doorways, around ⅛ fences and over ⅛ slabs with vanilla's node
evaluator. Mob AI that measures distances (follow range, attack reach,
`closerThan`) stays in world units, as Gulliver already scales those; melee
reach was not scaled by either mod and is scaled by the mob's size (D404).

**Spawning in scaled terrain.** Natural spawning also runs per lattice: for each
loaded lattice chunk with real data, vanilla's spawner picks positions and
checks rules in the lattice's view (light composed, 6.6). A spawned mob is
exported (8.1) to the world with size 2^k. A ⅛ meadow grows ⅛ sheep; a ⅛ dark
cave grows ⅛ zombies. Mob caps count world mobs by their lattice (each lattice
has its own cap, scaled by the number of loaded lattice chunks, so filling a
room with ⅛ grass doesn't starve the world of normal mobs).

**Breeding (D434, D437).** An animal breeds at the lattice of its size
(as its loot, D341). Animals of different lattices don't mate (`canMate`); what
is born while parents breed is of their lattice (home tag and size, as an
exported body; a sniffer's egg item stamped), so two ⅛ cows have a ⅛ calf. A
spawn egg used on a mob makes a baby of the egg's lattice (D340). A frog lays
its spawn in its frame, onto water of its lattice; villagers take the free bed
of a birth in their frame (a bed of their lattice) and give it to the child.
Conversions (curing, slime splits, tadpoles) keep the lattice. The distances an
animal measures while breeding (partner search, mating distance) count in its
size, as melee reach does (D404). Open: turtles lay their eggs in world units
(block-target goals aren't framed), and food of any scale puts an animal in love.

**Grazing (D435).** A sheep of another size grazes in its frame: it eats short
grass and grass blocks of its lattice (a ⅛ grass block becomes ⅛ dirt); on
coarser grass it is fed and the coarser block stays (its bite is a 512th of a
normal grass block); a bigger sheep whose frame shows only finer grass grazes
the world's grass under it as vanilla does.

### 7.7 Performance of frames

A body runs in a frame only when k_e ≠ 0. The frame itself costs a field copy
and back (~60 fields). Reads in frame hit lattice chunks (real or virtual);
virtual chunks are generated per section on first use and cached by the owner
chunk's version. A ⅛ player in plain terrain costs a slice lookup per block read
— cheaper than a normal player because the frame box covers fewer coarse cells.

## 8. Things that move between lattices

### 8.1 Entity export

Lattice levels hold no entities. Every `addFreshEntity` (and `addWithUUID`,
`tryAddFreshEntityWithPassengers`) on a lattice level is intercepted and the
entity is **exported**: re-homed into the parent dimension at the mapped
position, with its velocity × 2^k and its Gulliver size × 2^k, and a `home`
lattice tag where it matters (below). This one rule makes everything that blocks
spawn correct at scale:

| Spawned by a lattice-k block | Becomes |
|---|---|
| a broken block's drops | item entities of size 2^k carrying items of scale 2^k |
| experience from ores, furnaces | XP orbs of size 2^k (value × 2^(3k) — volume) |
| a mob spawner, trial spawner, egg, frogspawn, sniffer egg, turtle egg | mobs of size 2^k |
| TNT, dispensed arrows, fireballs, fireworks, tridents | projectiles of size 2^k (8.5) |
| sand, gravel, anvils, pointed dripstone, concrete powder falling | falling block entities of size 2^k with `home = k`: when they land, they place into lattice k (8.2) |
| boats and minecarts placed from scaled items | vehicles of size 2^k |
| lightning from a ⅛ lightning rod's channeling | normal lightning (lightning has no size) — Appendix B |

**Drops at scale (D436).** Every new item entity entering the world moves at
vanilla's spawn speed × min(2^k of its item, size of what drops it): vanilla's
speed in the smaller of the item's and the dropper's units (a ⅛ cow's ⅛ beef
rises and slides as far in its own blocks as a normal cow's normal beef; a
normal chest's ⅛ contents pop like ⅛ things; a ⅛ body tosses a normal item as
it tosses its own). Drops without a body (world blocks, world containers)
count as size 1; an export from lattice k is vanilla's speed in the lattice's
units, × 2^(k_item − k) for a smaller item. Fixed offsets vanilla gives from a
body (a hand 0.3 below the eyes, a sheep's wool 1 up) are in the body's units.
XP orbs are size-1 world bodies (the export awards normal orbs, D72).

### 8.2 Things that come back

A falling block entity with `home = k` lands by vanilla rules *in its frame*
(it is a body like any other, 7.1) and places its block into lattice k. An
enderman carrying a ⅛ block places it in lattice −3. A dropped ⅛ item picked up
by a hopper: hoppers collect item entities through the Entity Window (7.3), with
the slot rules of 12.3.

### 8.3 Items picked up by bodies

Unchanged vanilla pick-up, with Gulliver's size-scaled pick-up box: a ⅛ player
picks up ⅛ items naturally; a giant sweeps them up in heaps.

### 8.4 Projectiles

A projectile is a body. Its flight physics run in its frame (k from its size):
a ⅛ arrow flies a ⅛ arc, sticks into ⅛ wood, is slowed by ⅛ water. It hits
blocks of any lattice through the composed collision view and entities in world
units. Damage is vanilla × Gulliver's size rules for the arrow's size against
the target (Gulliver already scales projectile damage by the size gap).

### 8.5 Explosions

An explosion of power P at world position x is processed once per lattice that
has content within its radius, in that lattice's frame: power P / 2^k there. So a
normal TNT (P 4) is a P 32 explosion for ⅛ blocks (it shreds 32 ⅛-blocks — 4
world blocks, the same physical radius) and a P 0.5 puff for 8× blocks (scratches
nothing). Each pass uses that lattice's vanilla blast resistance, ray marching
through the view (so a normal stone wall shields ⅛ blocks behind it, and ⅛
blocks shield nothing worth mentioning from a normal blast). Entities are hit
once, in world units, by the original explosion. A ⅛ TNT is an exported
PrimedTnt of size ⅛ whose power is 4 × ⅛ = 0.5 in world units — and P 4 in its
own lattice.

### 8.6 Portals

A nether portal frame built in lattice k is a lattice-k portal: entering it
(a body in frame k touching the portal block) sends the body to the target
dimension's matching position, and the portal search/creation runs in the
target dimension's lattice k (a ⅛ portal leads to a ⅛ portal in the Nether,
created there if needed). End portals, end gateways: same. Normal portals keep
working for bodies of any size (Gulliver already handles giant arrival).

## 9. Building, breaking, using

### 9.1 Targeting

The crosshair ray is cast against every lattice that has content within reach:
lattice 0 with covers and splits resolved, each lattice level in its own
coordinates (the ray mapped by 1/2^k). The nearest hit wins; ties go to the
finer lattice. The result is a `LatticeBlockHitResult` (extends
`BlockHitResult`, carries k and the lattice-k position and face) so every
consumer (outline rendering, mining, use, pick block, Jade/WTHIT tooltips) gets
the real block and lattice. The outline is the hit block's own shape in its
lattice, drawn with the lattice transform — the exact vanilla outline, at size.

Reach is checked in the *player's* frame units: a ⅛ player reaches 4.5 ⅛-blocks
(Gulliver's reach scaling already gives exactly that in world units).

### 9.2 Breaking

Break progress is vanilla's `getDestroyProgress` evaluated for the hit block in
its lattice with the player frame-shifted into that lattice (so tool tiers,
Efficiency, Haste, Mining Fatigue, on-ground and in-water penalties are all
vanilla), multiplied by the scale ratio law:

`progress per tick = vanilla × (s_tool / s_block)`

where `s_tool` is the held tool's item scale when it is a tool for that block,
else the body's size. Matching tool and block: vanilla. A normal player mining a
⅛ block: 8× faster. A ⅛ player mining a normal block takes it whole at ⅛ of
vanilla's speed and carries a ⅛ item away (D247, D271).

**No carving (D271, owner).** Earlier rounds had *chipping* (a tiny mining a
divisible coarser block split it and took its own piece) and the Chisel; the
owner's play-test 2 found a normal block turning into a heap of tiny blocks
weird, so both are gone: every block a body mines within or above its handling
window is taken whole.

**Sweeping.** A body mining content much finer than itself (k_block ≤ k_e − 5,
finer than 1/16 of its size, D245; within that window blocks are mined one by one)
breaks the whole lattice-k_e cell's subtree in one action, at the speed of the
hardest piece × the ratio law, dropping everything (Gulliver's giant fist area
applies on top). A giant swiping at a ⅛ village flattens a block-sized chunk of
it per swing.

Crack overlay: the vanilla crumbling texture drawn on the hit block's model in
its lattice (submitted with the lattice transform).

### 9.3 Placing

Using a scaled block item runs vanilla's `BlockItem.useOn` **inside the frame of
the item's lattice**: the player is frame-shifted to lattice k_i, the hit result
is mapped there, and vanilla computes the `BlockPlaceContext` (clicked face,
click position, player facing and looking direction, sneaking) — so stairs face
the right way, slabs pick the right half, doors check the cell above, beds check
the cell beside, signs and banners attach, `canSurvive` decides, all at that
scale. The ownership rules of section 4 run first (splitting air as needed).

Placing a normal block item works as today. A body can place items whose scale
is within its **handling window** (12.1).

### 9.4 The Lattice Wand (the Chisel was removed, D271)

- **Lattice Wand** (creative; also a survival end-game item): bring a placed block
  to the user's own size (D283), or shrink or grow it by one lattice step, *as an object* (a normal chest becomes a ½
  chest at the clicked corner, keeping its contents), join a split cell, show
  the lattice grid overlay (client toggle).

### 9.5 Using blocks

`useItemOn` / `useWithoutItem` on a lattice-k block run in lattice k with the
player frame-shifted (so beds, doors, buttons, levers, note blocks, comparators,
repeaters, cauldrons, composters, jukeboxes, lecterns, respawn anchors,
crafting tables and every container behave vanilla). Menus opened from a
lattice level carry a `ContainerLevelAccess` of that level; its `stillValid`
distance check is evaluated in the player's frame units for that lattice, so a ⅛
player at 8 ⅛-blocks from a ⅛ chest keeps it open and loses it beyond — vanilla.
Items moving through such a menu cross the lattice boundary (11.2): a slot of
a lattice-k block entity takes only scale-k items, stripped of their scale on
the way in and stamped with it on the way out.

Sleeping in a lattice-k bed: the player (of lattice k_e = k) sleeps in frame
terms; the respawn point is stored as a lattice position (dimension, k, pos) and
Gulliver respawns the player at the mapped world position with the bed's
lattice size (if Gulliver is present and allows that size).

## 10. Items at scale

### 10.1 One component, every item

Every `ItemStack` may carry the data component `gulliver_blocks:scale` (byte k,
absent = 0). No item is registered twice; modded items work automatically.
Stacks of different scales never merge (components differ). Every other
component (enchantments, damage, custom names, contents) is preserved.

Rendering: the item model is the vanilla model. In inventories a small badge in
the lower-left corner shows the scale (½, ¼, ⅛, 2, 4, 8) — the only visual
difference, and it can be turned off. Held and dropped items are drawn at
`item scale / body size` relative to vanilla's hand transform (a ⅛ player's ⅛
sword looks exactly like a normal sword in a normal hand; a ⅛ player holding a
normal sword shows a sword 8× too long, dragging). The tooltip shows "Scale ⅛ ·
for bodies ⅛" and, when it doesn't match the holder, the effective stats.

### 10.2 The laws

All item stats depend on one number, the **handling ratio**
`r = item scale / user size` (user size is the body's continuous Gulliver size,
so a size-0.3 body using a ¼ item has r = 0.83). At r = 1 every stat is exactly
vanilla. Away from 1:

| Stat | Law | r = 8 (tiny with a normal item) | r = 1/8 (giant with a tiny item) |
|---|---|---|---|
| Can hold | r ≤ 4; 2 < r ≤ 4 needs both hands (offhand empty), movement × 0.7 | cannot hold | yes |
| Can use as a tool or weapon | 1/16 ≤ r ≤ 4 | no | yes |
| Melee damage | vanilla × r (before Gulliver's size-gap rule) | — | ×1/8 |
| Attack speed (cooldown length) | × r for r ≥ 1, × √r for r < 1 (at most 4× faster) | — | 2.83× faster |
| Knockback (weapon part) | × r | — | ×1/8 |
| Durability wear per use | × r^(−2), stochastic rounding, vanilla max damage kept | — | 64× wear |
| Mining speed | the ratio law (9.2) with s_tool = item scale | — | ⅛ of hand speed on own-size blocks |
| Bow/crossbow draw time | × r (bigger bow, longer draw) | — | ×1/8 |
| Projectile launched | its own scale = the ammo's scale; ammo must be within one lattice of the launcher | — | — |
| Armor | fits when 2^(−½) ≤ r ≤ 2^(½) (same lattice as the body) | doesn't fit | doesn't fit |
| Shield | holds when 1/2 ≤ r ≤ 2; blocks only attackers whose size ≤ 2 × shield scale | — | — |
| Elytra, saddles, horse armor, leads | fit when the body is within one lattice of the item | — | — |
| Food and potions | dose ratio D = r³ (volume). See 10.3. | sips | crumbs |

Gulliver's own item rules (pointy items reach, paper glider, lily-pad raft,
slimeball climbing) use the item's scale instead of assuming a normal item: a ⅛
player glides on ⅛ paper; normal paper is a ⅛ player's parachute — r = 8 is
"cannot hold", so with Gulliver Blocks installed tinies use paper of their own
scale (11.4 makes it). A config switch `gulliver.legacyItemRules` keeps 1.x
behaviour for servers that want normal items to keep working for tinies.

### 10.3 Food and potions: portions

Edible and drinkable stacks get a second component, `gulliver_blocks:portion`
(float 0..1, absent = 1) the first time someone not of their scale bites:

- One bite or sip takes `min(portion, 1 / D)` of the item (D = r³).
- Its effect is the vanilla effect × (taken × D): nutrition, saturation, potion
  duration (amplifier unchanged — same concentration), suspicious stew effect
  duration, honey bottle cure, milk cure (all-or-nothing when taken × D ≥ 1).
  Effects are capped by vanilla's caps; the rest of the portion stays in the
  item.
- Eating time × clamp(r, 1, 4) — a tiny gnaws at a normal apple for longer.
- A normal player eating a ⅛ apple (D = 1/512) gets 1/512 of its food per
  apple: crumbs. A ⅛ player eats a normal apple in many bites: one bite fills
  the hunger bar (4 × 512 food capped at 20), the apple remains ~99% whole,
  drawn with a bite mark.

### 10.4 Containers of things

Buckets, bottles, bowls, shulker boxes and bundles carry their contents at
their own scale: a ⅛ bucket holds a ⅛ source; filling a bottle from normal water
with a ⅛ bottle gives a ⅛ water bottle. Bundles and shulker boxes hold items of
exactly their own scale, stored without the scale component (the container
defines it), the same boundary rule as block entities (11.2, D29).

## 11. Crafting, smelting and obtaining

### 11.1 Same scale in, same scale out

One rule covers every recipe type from every mod (crafting, smelting, blasting,
smoking, campfire, stonecutting, smithing, brewing, and mod machines that use
vanilla `RecipeManager` lookups):

1. Gulliver Blocks wraps the recipe input given to `Recipe.matches` /
   `RecipeManager.getRecipeFor`: if all non-empty ingredients carry the same
   scale k (absent = 0), they are presented to the recipe without the scale
   component; if scales are mixed, the input matches nothing.
2. The result (`assemble`, `getResultItem` for display) is stamped with scale k.
3. Remainders (buckets, bottles) keep their scale.

So ⅛ planks come from a ⅛ log, ⅛ sticks from ⅛ planks, a ⅛ pickaxe from ⅛ sticks
and ⅛ cobblestone — never from normal ones (R8). The wrapper is for crafting
that doesn't happen inside a lattice block entity: the player's 2×2 grid,
crafting tables and other stations without a block entity, wherever they
stand. Machines that are block entities need no wrapper and no adapter at all
(11.2).

### 11.2 Stations and machines: boundary stamping

**Stations without a block entity** (crafting tables, stonecutters, looms,
smithing tables, the 2×2 grid) accept any one-scale ingredient set through the
recipe wrapper: the table's size doesn't decide the product, the ingredients
do (a giant can make ⅛ sticks on a normal table — fiddly, see 12.1 — and a ⅛
player crafts on a ⅛ table).

**Machines and containers that are block entities** — furnaces, brewing
stands, hoppers, chests, crafters and every modded machine — use **boundary
stamping**:

- A block entity living in lattice k keeps its items **without** the scale
  component. The lattice defines their scale. So every vanilla and modded
  machine runs completely unmodified on normal-looking items, with its own
  recipes, fuel and timings, and needs no adapter: a ⅛ furnace smelts a ⅛ ore
  in 10 seconds on ⅛ coal, exactly like any furnace.
- The scale exists only where items cross the lattice boundary. **In** (a
  player's menu slot, a hopper or pipe or transfer capability reaching in from
  another lattice, an item entity picked up): only items of scale k are
  accepted, and their scale component is stripped. **Out** (taking from a
  menu, extraction by hoppers, pipes and capabilities from outside, drops
  when the block breaks, item entities the block entity spawns): the
  lattice's scale is stamped on.
- The hooks: menu slots (`Slot` / container menus of lattice block
  entities), hopper transfer, the 26.3 transfer APIs (Fabric Transfer API
  `Storage`, NeoForge item handler capabilities) and block-entity drops.
- Energy and fluids crossing a seam through a port (6.4) convert by volume,
  × 2^(3k) from lattice k to the world.
- Block entities in the normal world are simply lattice 0: they accept only
  scale-0 items. A ⅛ coal can't fuel a normal furnace; the Gulliver Press
  (11.4) converts matter between scales.

XP from machines is vanilla inside the lattice; exported XP orbs carry the
volume rule of 8.1.

### 11.3 Recipe book and viewers

The recipe book and JEI/EMI/REI show every recipe once, with a scale selector
(defaults to the player's lattice); the shown ingredients and results carry
that scale.

### 11.4 Obtaining scaled things

Scaled materials come from where physics says they come from:

1. **Mining**: a ⅛ player breaking normal terrain carries ⅛ materials away (D247,
   D271); a giant mining 8× stone gets 8× cobblestone.
2. (The Chisel was removed, D271.)
3. **Scaled mobs drop scaled loot**: a ⅛ cow drops ⅛ beef and ⅛ leather (with
   Gulliver Blocks present, Gulliver's loot scaling changes from "more or fewer
   items" to "items of the mob's lattice", which is the same amount of matter).
4. **The Gulliver Press** (a block, crafted from normal iron, a piston and an
   amethyst shard): converts any item stack between adjacent scales at constant
   volume — 1 item ↔ 8 items one step smaller, for any item (tools keep their
   relative durability; enchantments are kept; stacks above 64 output over
   several slots). It takes 1 second per item and redstone power. It's the
   bridge for everything mining doesn't give (ingots, string,
   ender pearls, modded parts).
5. **Creative**: the Gulliver Blocks tab lists every block and item at every
   enabled scale, generated from the registries.

## 12. Interaction limits

### 12.1 Handling window (bodies and items)

As in 10.2: hold when r ≤ 4, use when 1/16 ≤ r ≤ 4, both hands when r > 2.
Placing a block item follows "use".

### 12.2 Bodies and blocks

Let `q = block scale / body size`.

| Action | Allowed when | Notes |
|---|---|---|
| Collide, stand, swim, climb | always | it's geometry |
| Break | always | ratio law; whole, or a sweep of much finer content (9.2, D245, D271) |
| Use (doors, levers, buttons, beds) | 1/8 ≤ q ≤ 8 | a giant can't press a ⅛ button with a finger; a ⅛ can't swing a normal door (it's 64× its height... but see "push") |
| Open a container or GUI | 1/8 ≤ q ≤ 8 | |
| Push (doors, trapdoors, fence gates) | q ≤ 2, or with redstone at any q | a tiny can't open a normal door by hand but can wire a ⅛ button to it through a port |
| Sleep in a bed | same lattice | |
| Ride (boats, rafts, minecarts, living mounts) | the vehicle is the body's own size or bigger: rider ≤ 2^½ × vehicle (D438); forced rides (`/ride`, saved rides) excepted, an outgrown rider is put off (D439) | vehicle size: a boat's or cart's home lattice, a mount's body size; boats and carts don't pick up mobs too big for them; Gulliver's own riding rules apply on top |

### 12.3 Containers and items

A container of scale c (a block entity in lattice c, or a container item of
scale c) holds items of exactly scale c, stored without the component (11.2,
D29); storage (chests, barrels, shulker boxes) also holds smaller items, which
keep their stamp inside (D408). Hoppers, droppers and pipes between lattices follow the boundary rule at
both ends, so items only ever move between containers of their own scale;
crossing scales is the Gulliver Press's job. Stack sizes stay vanilla (a stack
is a stack at its own scale).

### 12.4 Cross-scale effects summary

| Effect crossing lattices | Rule |
|---|---|
| Collision, support, shapes | always exact (slices, aggregates) |
| Redstone | through ports, max signal; a source's reach counts in its own scale (6.4, D427) |
| Fluids | coarse → fine as sources, fine → coarse by splitting air (6.5) |
| Light | composed (6.6) |
| Neighbour/shape updates | through ports with slice/aggregate states (6.3) |
| Fire spread, ignition | Appendix B (chance × area ratio) |
| Pistons | push across scales (12.5): a split cell moves as a rigid group, covers move with their big block, a finer piston can't move a coarser block, fine blocks pushed into coarse air split it |
| Growth (trees, bamboo, vines, sculk, chorus) | grows into its own lattice; into coarser space only through air splitting; never overwrites other lattices' blocks |
| Explosions | per lattice with power / 2^k (8.5) |

### 12.5 Pistons across scales

A piston pushes and pulls by vanilla rules in its own lattice; at the seams:

- **Coarse piston, split cell in the way.** The split cell's whole finer
  content moves as one rigid group, by one block of the piston's lattice. In
  every finer lattice the content is shown and animated as vanilla moving
  blocks (moving-piston block entities in that lattice), and arrives as real
  blocks at the destination cell, which must be air or replaceable at every
  lattice (else the push fails, as for any blocked push).
- **Push limit by volume.** Each pushed cell counts its filled volume against
  vanilla's limit of 12: a full cell counts 1, a partly filled split cell its
  filled fraction rounded up (a split cell with one ⅛ torch counts 1, an empty
  one — air — doesn't exist, it would have coalesced).
- **Immovable inside.** If any fine block inside a pushed split cell is
  immovable by vanilla rules (obsidian, bedrock, extended pistons, block
  entities that vanilla won't push), the whole cell is immovable; destroy-on-push
  fine blocks are destroyed and drop at their scale, as vanilla.
- **Glue.** A coarse slime or honey block's face drags the fine blocks touching
  that face, by vanilla's sticky rules applied in the fine lattice (honey and
  slime don't stick to each other, across scales too).
- **Fine piston, coarse block in the way.** Treated as immovable, like
  obsidian: a ⅛ piston can't move a normal block by an eighth.
- **Fine blocks pushed into coarse air.** The air splits to make room, the
  same way fluids claim it (6.5).
- **Big blocks.** A coarse piston in a coarse lattice pushes big blocks by
  vanilla rules; their covers in finer lattices and the world move with them.

## 13. Every block family, checked

The lattice model makes vanilla behaviour automatic *inside* a lattice. This
table records, family by family, what happens at the seams and anything that
needs explicit code. "Auto" = no code beyond the seam rules.

| Family | Inside a lattice | At the seams / special code |
|---|---|---|
| Full cubes, slabs, stairs, walls, fences, panes, bars, chains | auto | joins across scales by sturdy faces of slices (6.3) |
| Doors, trapdoors, fence gates | auto | push rule (12.2) |
| Beds | auto | respawn as lattice position (9.5) |
| Redstone wire, torches, repeaters, comparators, observers, targets, lamps, rails (powered/detector/activator) | auto | ports (6.4); observers see slice/aggregate changes through ports |
| Pistons, sticky pistons, slime/honey blocks | auto within lattice | cross-scale pushing, volume push limit, glue across faces (12.5) |
| Crops, saplings, stems, sugar cane, cactus, bamboo, kelp, vines, cave vines, glow berries, chorus, mushrooms, nether wart, sweet berries, pitcher, torchflower | auto (light composed, soil read through slices: a ⅛ wheat grows on a ⅛ farmland, or on the top slice of a normal farmland when hydrated by water in its own lattice) | growth into coarse air splits it (12.4) |
| Fluids, waterlogging, bubble columns, kelp, sea pickles, conduits | auto | 6.5; conduit effect radius × 2^k in world units for bodies |
| Fire, soul fire, campfires, candles, lanterns | auto | Appendix B for spreading into coarser fuel |
| Containers and machines (chests, barrels, shulkers, hoppers, droppers, dispensers, crafters, furnaces, brewing stands, decorated pots, chiseled bookshelves, every modded machine) | auto: items inside carry no scale | boundary stamping (11.2); comparators through ports; energy/fluid by volume through ports |
| Crafting/enchanting/anvil/grindstone/smithing/loom/cartography/stonecutter | auto (enchanting table counts bookshelves of its own lattice, read through the view: normal bookshelves around a ⅛ table count only if the slice between is air, which never happens at 2 ⅛-blocks — so build ⅛ bookshelves) | scale-stamped results (11.1) |
| Signs, banners, item frames (entity), paintings (entity), armor stands (entity) | signs/banners auto; frames/paintings/stands are entities exported with size | — |
| Spawners, trial spawners, vaults | auto | spawned mobs exported with size (8.1) |
| Beacons | auto (pyramid of its own lattice; beam drawn to the sky, through finer and coarser transparent content) | effect range × 2^k in world units; applies to bodies of any size |
| Bells, note blocks, jukeboxes | auto | sound scaling (6.7) |
| Sculk sensors, shriekers, catalysts | auto | vibrations from world entities through the Entity Window with frame distances; wardens spawned are exported with size |
| Portals (nether, end, gateway) | auto frames | lattice-matched destinations (8.6) |
| Respawn anchors, lodestones, compasses | auto | positions stored as lattice positions |
| Gravity blocks | auto | exported falling blocks with home lattice (8.2) |
| Leaves decay, snow and ice forming/melting, farmland drying, concrete hardening, copper weathering | auto (weather, time and biome are the real world's at that spot, by design: a ⅛ field lies in the same rain and the same season as the normal field around it) | — |
| TNT | auto | power per lattice (8.5) |
| Beehives, nests, turtle eggs, frogspawn, sniffer eggs | auto | bees/babies exported with size |
| Structure blocks, jigsaws, command blocks | work in the lattice; command blocks execute at the mapped world position | — |

Modded blocks are in the "auto" column by construction: they run in a vanilla
`ServerLevel`. The only modded behaviour that needs attention is code that
reaches *outside* its level (global registries keyed by level, world-saved data
assuming real dimensions) — section 17.

## 14. Client: rendering

### 14.1 Client lattice levels

For each lattice with content near the player, the client keeps a
`ClientLatticeLevel` (a `ClientLevel` subclass that is never the "current"
level): block storage, block entities, light. It is fed by the lattice chunk
packets (15). It never ticks entities; it ticks block entity *client* tickers
(chest lids, bells, campfire smoke, conduits) and `animateTick` for blocks in
range (particles via 6.7).

### 14.2 Meshing and drawing

Lattice sections are meshed by Gulliver Blocks' own `LatticeSectionCompiler`,
which runs vanilla's block model renderer (`ModelBlockRenderer` / `BlockModelSet`,
fluid renderer) against a `LatticeRenderRegion` (the client view: real blocks,
slices and aggregates for culling and AO, composed light). Meshes are drawn in
the terrain passes (solid, cutout, translucent with sorting) with a model matrix
`translate(origin) · scale(2^k)` per lattice. Textures, models, tints, animated
textures, emissive layers and resource packs are vanilla's — R2 by construction.

Face culling across lattices uses the `occlusion` bits of slices and
aggregates: a ⅛ block face pressed against a normal stone is culled; a normal
face against a split cell is culled only if the aggregate face is full.
Lattice-0 faces next to covers of an opaque big block are culled the same way.

Block entity renderers run per block entity with the lattice pose (a ⅛ chest
opens its ⅛ lid, a ⅛ banner waves, a 2× enchanting table's book floats at 2×).

Smooth lighting / AO: the mesher reads neighbours through the region, so AO
shades ⅛ blocks next to normal walls exactly like vanilla blocks next to
vanilla walls.

**Level of detail.** Lattice sections whose screen-space cell size drops below
one pixel (`2^k × distance factor`) switch to an **impostor**: one cube per
split cell of the next coarser lattice, coloured by the average of its
children's top textures. Fine detail never costs frame time at distance.

### 14.3 Light on the client

The client composes light exactly like the server (6.6): `LatticeRenderRegion`
returns `max(lattice block light, interpolated parent light)` per vertex.

### 14.4 Sodium, Iris, and friends (P8)

Sodium/Embeddium/Nvidium replace vanilla chunk meshing. Gulliver Blocks does not
need theirs: lattice meshes are its own buffers drawn in the terrain pass via
the vanilla render-type state. Compat targets: Sodium (draw after its terrain
pass with its fog/shader uniforms), Iris shader packs (draw lattice meshes
inside the gbuffers_terrain program using Iris's pipeline API), Distant
Horizons (lattices excluded; DH's LODs show covers and splits as their
aggregate appearance via a provided block-colour hook).

### 14.5 Outline, crumbling, pick block, overlays

Outline and crumbling from 9.1/9.2. Pick block gives the hit block's item with
its scale. In-wall/in-fluid camera overlays come from the camera's frame (the
local player's lattice): a ⅛ player under ⅛ water sees the water overlay and fog,
exactly as vanilla.

## 15. Networking

Server → client (per player, only lattices with content inside the player's
view distance, measured in world units):
- `LatticeChunk` (k, chunk pos, sections, block entities, light) — built with
  vanilla's chunk packet data classes for the lattice level;
- `LatticeSectionUpdate`, `LatticeBlockUpdate` (vanilla's encodings);
- `LatticeBlockEntityData`, `LatticeBlockEvent`, `LatticeLevelEvent`;
- `LatticeForget` when out of range.
Client → server: interactions carry a `LatticeBlockHitResult` (k + lattice
position), validated against the player's reach in frame units.

Lattice chunks are tracked like vanilla chunks but with a view distance in
lattice chunks of `ceil(view / 2^k)` — a ⅛ lattice needs 8× as many
lattice chunks per radius but only where they have data (most don't exist).
Bandwidth is bounded by the per-player budget (19).

## 16. Gulliver integration contract

### 16.1 What Gulliver provides (Gulliver ≥ 1.4)

- `gulliver.api.ScaleFrame` — `float frameScale(Entity)` (2^k of the active
  frame, 1 when none), `float residualSize(Entity)`, and a hook
  `ScaleFrame.setProvider(...)` that Gulliver Blocks installs.
- Every Gulliver movement mixin (speed, jump, step, gravity cap, swim, climb)
  reads `residualSize`; every body rule (damage, fall damage, knockback,
  health, reach, carrying, trampling, breath gust, boss bars) reads the real
  size.
- `gulliver.api.ItemScale` — `float scaleOf(ItemStack)` (1 without Gulliver
  Blocks). Gulliver's held-item rendering, pointy-item reach, paper glider,
  lily pad, slimeball, string and grapple rules read it.
- Loot scaling hook: with Gulliver Blocks present, `LootScaling` stamps drops
  with the mob's lattice instead of multiplying counts.

### 16.2 What Gulliver Blocks provides back

- The frame provider; the item scale provider; `LatticeLevels` queries
  (`isLattice`, `latticeOf`, `toWorld`, `toLattice`, `ownerAt`) so Gulliver's
  trample, crater, breath gust and ground shock affect scaled content correctly
  (a giant's footstep tramples ⅛ crops; a breath gust blows out ⅛ candles; a
  giant's crater breaks split cells by sweeping, 9.2).

### 16.3 Without Gulliver

Everything works with normal-size players: they see, build and use every scale
through the handling windows. Frames simply never activate (every body is
lattice 0). Without Gulliver, players can't become small — the Lattice Wand's
"Shrink Me" is not offered; the mod is a scale-building mod.

## 17. Other mods

- **Modded blocks and fluids**: run natively in lattice levels (no code).
- **Mods that iterate levels** (`getAllLevels`): lattice levels are real levels
  and will be visited. They are tagged; known problem mods get a tiny compat
  patch that skips them (an allow/deny list in the config). Map mods
  (Xaero, JourneyMap) skip lattices (they render the world's covers/splits by
  their aggregate colour).
- **Claims** (FTB Chunks, Open Parties and Claims, GriefPrevention-likes): every
  lattice position is checked at its mapped world position through the
  loader's break/place/interact events, fired with the world position.
- **WorldEdit/Axiom**: lattice 0 edits that hit splits/covers are rejected or
  applied to owners (a schematic copy carries `gulliver_blocks:lattice_data`
  for the subtree so pasting restores scaled content).
- **Create**: contraptions move split cells as rigid groups and covers with
  their big blocks, by the same rules as pistons (12.5), through Create's
  block-moving API (P8 compat module).
- **JEI/EMI/REI, Jade/WTHIT**: scale selector (11.3); tooltips via
  `LatticeBlockHitResult`.
- **Machines of every mod** (Mekanism, Thermal, AE2, Create...): no adapters.
  Inside a lattice they run on unscaled items (boundary stamping, 11.2); their
  item, fluid and energy transfer crosses lattices only through the boundary
  hooks (Fabric Transfer API, NeoForge capabilities) and ports, by scale for
  items and by volume for fluids and energy.

## 18. Persistence, migration, repair

- Lattice levels save like dimensions: `<world>/dimensions/gulliver_blocks/lattice/<ns>/<path>/<k>/region/*.mca`
  plus `lattice_index.dat` per region (5.1).
- Lattice 0 stores `split` and `cover` marker blocks in its own chunks (so a
  world opened without the mod shows them as unknown blocks — and nothing is
  lost: reinstalling restores everything).
- **Repair** on chunk load (cheap, hash-checked): every split in lattice 0 must
  have a non-empty subtree; every cover must have an owner; violations are
  logged and fixed by the rule "the finest real data wins".
- **Migration from 1.x**: `micro_host` entries become real blocks of their
  lattice (entry size 1/2/4 → lattices −3/−2/−1), with guest NBT restored as
  block entities; micro fluid voxels become sources/flows of lattice −3;
  `big_block` masters become lattice-k blocks and fillers become covers.
  Runs on chunk load, once per chunk, versioned.

## 19. Performance model and budgets

| Cost | Model | Budget / control |
|---|---|---|
| Memory | a lattice chunk section exists only where content is; ~2–10 KB per non-empty section | `maxSplitCellsPerChunk` (default 4096) |
| Tick | vanilla per lattice block; random ticks per lattice section at the gamerule rate | per-lattice tick-time budget (default 10 ms/tick): beyond it, random ticks of that lattice are deferred (never block/fluid ticks) and a warning is logged |
| Fluid splitting | at most `fluidSplitsPerTick` (default 64) coarse cells per chunk per tick | queue |
| Frames | ~1 µs per framed body per tick + reads | none needed |
| Network | vanilla chunk encoding; ⅛ data is 512× denser per world volume where it exists | per-player lattice bandwidth cap (default 256 KB/s), farthest sections first deferred |
| Rendering | meshes per lattice section; impostors at distance | `latticeRenderDistance` per lattice |

R12 (costs nothing where nothing is scaled): with no lattice data in a region,
the only work is one bit test per chunk load and one `ThreadLocal` read per
`Entity.level()` call.

## 20. Decisions log

| # | Decision | Reason |
|---|---|---|
| D1 | Run vanilla in real `ServerLevel`s per lattice instead of emulating blocks | only way to make R3/R4 exact for every block, including modded ones; 1.x proved emulation never ends |
| D2 | Power-of-two lattices aligned to the origin | cells nest exactly; neighbours stay neighbours; no allocation tables |
| D3 | Entities stay in the real world; physics runs in frames | moving entities between levels breaks tracking, AI, multiplayer and other mods; frames give the same exactness for physics with none of that |
| D4 | Lattice levels hold no entities (export rule) | one rule makes drops, mobs, projectiles, falling blocks, vehicles scale correctly |
| D5 | Kinematics in frame, body rules Gulliver's (two-layer) | R5 needs vanilla kinematics; Gulliver's square–cube taste is a feature worth keeping for damage and health |
| D6 | Markers (`split`, `cover`) materialized in lattice 0 and in lattice chunks with data | every vanilla code path that reads chunks directly stays correct without patches |
| D7 | Redstone crosses scales; fluids cross by splitting air; pistons push across scales (12.5, amended 2026-10-31 by the owner, see D30) | redstone is signal, not matter; fluids are matter and must find room |
| D8 | Item stats by handling ratio r, matching = vanilla | one law, physically motivated, never touches the r = 1 case |
| D9 | Same-scale recipe rule by input wrapping | works for every recipe type and most mod machines with no per-recipe data |
| D10 | Volume-conserving Gulliver Press; chipping for survival (chipping removed, D271) | no bootstrap dead-ends (a tiny can always obtain tiny materials), no free matter |
| D11 | Lattices −3..+5 core; −4/−5 with pages (5.3) on 26.3 when needed (amended 2026-10-31, D27) | dimension height limit; pages share the seam-band machinery of tiles |
| D12 | Fine light reaches coarse queries from the finer field itself, no rounding (6.6; amended 2026-10-31 by the owner, see D32) | light falloff is per block of its own lattice, and every scale must see the same light |
| D13 | Own lattice mesher, not Sodium's | lattice meshes need a transform and composed light; owning the mesher keeps it renderer-independent |
| D14 | Minecraft 26.3 (Fabric + NeoForge) in Gulliver's shared-source layout. Owner decision 2026-10-31: 26.3 only until P0–P8 are complete; no ports (P9) until the owner says so | newest APIs, one codebase with Gulliver's preprocessor; finishing every phase on one version before porting avoids porting moving code |
| D15 | (P0) What a stored cell means depends on its lattice. Coarse lattices (k > 0): air = not owned here, anything else is a real big block; there is no "big air". Lattice 0: `split`, `cover` or a real block. Fine lattices (k < 0): `split` or, when the parent is split, a real block (air included); otherwise covered, stored as air. Covers are materialized only in lattice 0. This deviates from 5.2's "markers materialized in loaded lattice chunks with data" | materializing covers over whole 1/8 chunk columns would make up to 192 non-empty sections per chunk (light data alone ~384 KB); the meaning above is unambiguous from the split chain, writes into covered cells are caught by the guard (D20), and reads get the real answer from the view function (P2). Lattice 0 keeps its markers because the world is visible and vanilla runs there |
| D16 | (P0) Lattice levels may store cells with a vertical offset | a level holds y in [−2032, 2032) (12-bit packed Y); the 1/8 Overworld spans [−512, 2560) and the 1/8 Nether [0, 2048). The offset is 0 whenever the pure range fits, chosen to centre the range otherwise, and saved with the level so it never changes for existing data |
| D17 | (P0) One `lattice.dat` per lattice level (parent, geometry, chunks with data) instead of a `lattice_index.dat` per region | one small file written atomically with the level's save; 8 bytes per chunk with data. Lattices are found at start by scanning `dimensions/gulliver_blocks/lattice/` for it |
| D18 | (P0) Minimality is strict: a split never stays joinable after an operation | the tree stays canonical (one representation per world state), which the property test checks. Consequence for the chisel (P4): a split on its own would be undone at once, so the chisel removes (or replaces) pieces at a chosen depth, splitting as part of that operation, instead of a persistent "split only" click |
| D19 | (P0) Splits, joins and subtree clears write with no neighbour updates, drops or block-entity side effects; placements and removals write like vanilla | the former change the representation, not the physical world (from P2 on, markers present exactly what their children or owner are) |
| D20 | (P0) Vanilla writes into a lattice level pass a guard: a cell owned by the lattice takes the write; a fine write into a cell covered by coarse air splits the air down first (flow-driven splitting of 6.5, already in P0, at most `splitsPerTick` per tick); a coarse write may create a big block only where its whole volume is air; everything else is refused. A marker overwritten by anything but the octree is repaired at the end of the tick, and the new block wins: a lost split takes its subtree, a lost cover takes its big block | one rule for every vanilla mechanic that writes (fluids, growth, redstone, pistons, commands) instead of per-mechanic code; "the new block wins" makes `/setblock`, `/fill` and mod machines behave as their users expect |
| D21 | (P0) Entities added to a lattice level are dropped | lattice levels hold no entities (D4); the export rule (8.1) arrives with P5 |
| D22 | (P0) Lattice chunks are kept loaded by a non-persistent ticket (loading + simulation + keep-active) whose radius mirrors the full status of the world chunks over them (entity ticking 2, block ticking 1, full 0). Lattice chunks without data are never saved | vanilla ticking (block ticks, random ticks, block entities) needs vanilla tickets. Cost found while building it: vanilla also loads and void-generates neighbours around every ticketed chunk (ring of about 10 chunks at partial statuses), ~40 KB per empty 1/8 chunk column. So 5.1's "empty lattice chunks are never created or loaded" holds for saving but not for loading; a lattice-specific chunk pyramid is listed for the performance pass (P8) |
| D23 | (P0) Mod id `gulliver_blocks` (1.x used `gulliverblocks`), Java package `gulliverblocks` | matches the namespace used throughout this design; 1.x was never released, and the 1.x migration (18) reads the old ids explicitly |
| D24 | (P0) Markers are invisible and shapeless until P2 | any fixed shape is wrong for some content (a split air cell holding a 1/8 torch must not be a wall; a split stone must not be walk-through); P2 gives them the slice/aggregate properties of 6.1/6.2 |
| D25 | (P0) Lattice levels copy the parent's `has_skylight` and run their own sky light | weather, daylight sensors, crop growth and many mods key off `has_skylight`; turning it off would break vanilla behaviour inside lattices. 6.6's composition (P2) replaces the values where coarse content shades fine content |
| D26 | (P0) The octree's trust covers exactly one chunk write: the first write of the block it is writing, at that level and position. Everything vanilla does in reaction, including a later write to the same position, is untrusted and passes the guard | found by the in-game property test, twice: trusting a whole operation let a 4x torch that popped during it skip the guard; trusting "this position" let a just-placed 4x short grass that couldn't survive be removed again without uncovering its world cells. Both left covers without an owner |
| D27 | (owner, 2026-10-31) Fine lattices are tiled horizontally into levels of W × W world blocks with W · 2^|k| ≤ 2^24, keyed by (dimension, k, tile), with 16-block seam bands shared with neighbours; pages add the same vertically where needed (5.3, 5.4) | replaces the range limit: scaled content and bodies work anywhere in the ±30M world, for one extra level per occupied tile |
| D28 | (owner, 2026-10-31) No honest limits except the 32× block cap (23) | every other former limit is now designed away (tiles, conserving fluids, cross-scale pistons, boundary stamping, scale-aware world queries, light from the finer field) or is intended behaviour or planned work |
| D29 | (owner, 2026-10-31) Boundary stamping: items inside a lattice block entity carry no scale component; the scale is checked and stripped on the way in and stamped on the way out (menus, hoppers, transfer APIs, drops) (11.2). Containers hold exactly their own scale | every vanilla and modded machine runs unmodified, with no adapters; replaces the per-mod adapters of 17 and the "fits in a bigger box" rule of 12.3, which would have put stamped items inside machines that don't understand them. Fuel and ingredients therefore never mix scales inside a machine; the Press converts |
| D30 | (owner, 2026-10-31) Pistons push across scales: split cells as rigid groups counted by filled volume, immovable if anything inside is, glue across faces, finer pistons treat coarser blocks as immovable, fine pushes split coarse air, covers move with their block (12.5) | no rigid flag needed; physically sensible for every combination |
| D31 | (owner, 2026-10-31) Renewable fluids stay vanilla (infinite); non-renewable ones are conserved by volume across scales (6.5) | a coarse lava source must not become a free supply of fine lava; water is infinite in vanilla anyway |
| D32 | (owner, 2026-10-31) Gameplay light queries take max(coarse light, finest light at that position) (6.6) | a 1/8 torch lights exactly what it lights at 1/8, in every scale's eyes, with no rounding |
| D33 | (owner, 2026-10-31) World block-collision, ray-cast and fluid queries are scale-aware (6.8) | entities with fully custom movement still collide with, stand on and float in scaled blocks; the Scale Frame remains for vanilla movement feel |
| D34 | (P0b) A tile spans 2^24 absolute lattice blocks per axis; level x = absolute x − tile·2^24 − 2^23; the 16-block seam band is exactly one chunk column outside each edge. Band chunks never tick (no scheduled, random or block-entity ticks), band copies don't react to neighbour or shape updates, a band cell's block entity is the owner's, writes into a band go to the owning tile through its own guard, and the owner mirrors every change within 16 blocks of its edge into the neighbours' bands (a new tile copies its neighbours' borders) | the owning tile is the only place a cell lives and ticks; the copies exist so that every vanilla read — including direct chunk-section readers like the light engine — sees the neighbour exactly; whole-chunk bands make "is this a band" a chunk test |
| D35 | (P0b) Vertical pages (5.3) are not built yet | only lattices −4 and −5 are taller than a level, and they are off by default (config −3..+3). They reuse the band machinery; they come in P8 together with enabling 1/16 and 1/32 by config |
| D36 | (P2) In fine lattices, covers are materialized as a one-cell shell: a covered cell whose owner isn't air and that touches an owned cell stores a cover with the owner's slice properties; every other covered cell stores air and is answered by the view. Covers of coarse air are never materialized | vanilla code that reads chunk sections directly (light engine, block collisions, path regions) sees real content next to everything it touches, at the cost of a thin shell instead of whole columns (D15); covers of air must stay air so that fine fluids and growth can claim the space by splitting it |
| D37 | (P2) Build order on 26.3: P0, P0b, P2, P3, then P1 and the rest | P1's exit test (golden images) needs a game client, which can't run during development (no game windows until the owner's play-test); P1 also uses P2's occlusion and composed light. P2 and P3 are verified completely on dedicated servers |
| D38 | (P2) Light is one field over all scales: block light at a point is the brightest any lattice's engine computed there, sky light the darkest (an occluder at any scale shades it); lattices without data at the point don't take part | the same formula serves world queries (D32) and fine-lattice queries (6.6) without recursion, and needs no rounding |
| D39 | (P2b) An empty cell of a coarse lattice presents, through the view, the slice of a coarser big block covering it, else a split cell with the aggregate of the finer content inside it, or plain air when all of that is air (cached per cell, invalidated by every world and coarse write below it). Open: a big light source's light in its own lattice still spreads through those cells as if they were air, because the coarse light engine reads chunk sections; until a coarse shell of aggregates is materialized within light range (like D36), the gameplay light of big light sources is taken from the world engine only (their world covers emit) | vanilla in a coarse lattice must see the world the way a big body would (a 2x wire powered by a normal redstone block, 2x water treating normal stone as solid and claiming only empty space); empty volumes must read as air so coarse fluids and growth can claim them |
| D40 | (P3) The frame swaps the entity's `level` field (and its section callback) instead of a `ThreadLocal` checked in `Entity.level()` | vanilla and NeoForge read the field directly too (NeoForge's `setPosRaw` loads the chunk at the new position through `this.level`); zero cost for unframed bodies (no hook on `level()` at all); frames only open on the server thread. The callback swap keeps in-frame `setPos` calls from moving the entity between world sections; removal is forwarded |
| D41 | (P3) Precision carry: a body's exact frame position is kept between frames and reused while its world position is still the one the frame wrote | a fine tile's level coordinates are world x 2^-k minus 2^23 + tile x 2^24, so a world coordinate can't hold every bit of a frame coordinate; re-deriving the frame position every tick re-rounds it and the trajectory drifts from vanilla's. With the carry the frame trajectory is exactly vanilla's and the world position is its correctly rounded image (within 1 ulp). Any outside change (teleport, push) breaks the carry and the frame position is derived afresh |
| D42 | (P3) Frame regions: the whole `LivingEntity.baseTick` and the whole `LivingEntity.aiStep`, with `serverAiStep` and `pushEntities` stepping outside (`ScaleFrame.outside`); a fine body's frame level is the tile holding it, created on demand when the body enters it | aiStep's velocity cut-offs (0.003, 9e-6) and jump logic are absolute numbers and belong in the frame; the base tick holds the fluid state, in-wall, air and block-change effects. Two frames per tick cost two field round trips, exact thanks to D41. A tiny body must see the world at its scale even where nothing has been built at its lattice yet (one level per occupied tile, as for content) |
| D43 | (P3) Fluid heights stay in frame units inside the entity's fluid tracker; `getFluidHeight(TagKey)` read outside a frame is scaled by 2^k | the heights live in loader-specific private trackers (NeoForge keys them by FluidType); one accessor covers AI (FloatGoal) and Gulliver without per-loader code. NeoForge's `getFluidHeight(FluidType)` / `getFluidTypeHeight` are not scaled: a `method =` target that only NeoForge patches in fails the static mixin checker (it checks against the vanilla jar) |
| D44 | (P3) Test bodies (`Bodies.setTestSize`) get dimensions scaled exactly by their size (also `fixed` ones), in `Entity.getDimensions` and `LivingEntity.getDimensions`; inside a frame the result is divided by 2^k, so `refreshDimensions` in a frame gives frame dimensions, which the exit scales back | Gulliver is not in the dev runtime; the frame division also serves Gulliver bodies (contract below) |
| D45 | (P3) Friction (`travelInAir`), speed factor and jump factor are read through markers: a cover is its owner, a split cell the majority of its non-air children (recursively, ties to the first child) — for every body, framed or not | a marker is not the real block; a normal body on a 1/8 ice floor and a 1/8 body on normal ice must both slide |
| D46 | (P3) The Entity Window and the collision view (`getChunkForCollisions` answering through the view, never loading chunks without data) are active only while a body is framed in that lattice level; otherwise lattice levels still hold no entities and collide like vanilla | lattice block code that moves the entities it finds (pistons, P7) would move world entities by lattice-unit amounts; those cases need their own mapping. Inside a frame the view is what the body must stand on: covers of world terrain (fine) and split aggregates of world blocks (coarse) are not materialized in lattice chunks (D15, D36) |
| D47 | (P3) `LivingEntity.hurtServer` and `causeFallDamage` on a framed body are recorded (returning false) and applied after the outermost frame, in the world, fall distance x 2^k | damage must see the world level (death, drops, knockback) and Gulliver's body rules; with `frame.coherentFallDamage` off (the default) this is the square-cube taste: a 1/8 body falling 8 frame blocks falls 1 world block |
| D48 | (P3) Gulliver bodies (size from Gulliver, not a test size) get frames only when Gulliver accepted the frame provider (Gulliver >= 1.4, `GulliverFrames.installed()`) | Gulliver 1.3 scales speed, jump, step and gravity by the full size itself; inside a frame that would scale a second time (a 2x giant would walk 4x as far). Without the 1.4 API bodies keep Gulliver 1.x movement and still collide with, stand on and float in scaled content through the scale-aware world queries (6.8) |
| D49 | (P3) Body scenarios are placed so that B's frame coordinates are A's world coordinates exactly, and are driven by inputs applied right after the AI (`TestDrive`) on pigs with their goals removed | IEEE rounding of x + dx depends on the binade of x: same coordinates give bit equality without any tolerance; NoAI mobs don't travel at all in 26.3, and a mob's move control zeroes `zza` every tick, so the inputs must come after the AI, like a player's |
| D50 | (P6) A bite takes `min(portion, 1/D)` and gives the vanilla effect × taken·D, as 10.3's formula says: a ⅛ body's bite of a normal apple gives 4 food (one ⅛ apple's worth) and leaves the apple 511/512 whole. 10.3's sentence "one bite fills the hunger bar (4 × 512 capped at 20)" contradicts that and is not followed | the formula conserves matter and matches "the apple remains ~99% whole"; 4 × 512 food would be the whole apple |
| D51 | (P6) Scaled nutrition is rounded stochastically (floor plus one with probability of the fraction), saturation is scaled exactly | a normal body eating a ⅛ apple (4/512 food) would otherwise always get 0; the expectation stays exact, like durability wear |
| D52 | (P6) Both hands from r ≥ 2 (Appendix C's row 2), movement × 0.7 only above r = 2 (10.2's table); "both hands" refuses use while the other hand holds anything | the two tables differ at r = 2 exactly; Appendix C is the number table, and neither lists the slowdown at r = 2 |
| D53 | (P6) Damage × r applies to the weapon part: the attack-damage attribute above the body's base value (the fist); enchantment bonuses are added unscaled. An item outside the use window adds 0 (the body hits with its fist). Knockback × r applies to the whole `getKnockback` (attribute and enchantments) | "weapon part" in 10.2; a fist's damage is the body's, not the item's |
| D54 | (P6) An item that can't be held (r > 4) stays in its slot but does nothing: use refused, damage part 0, mines like the hand, attack speed unchanged. Armor and wearables that don't fit are moved off the body every player tick | moving a held item to the inventory puts it straight back into the selected empty hotbar slot; armor slots don't have that problem |
| D55 | (P6) Menus of lattice block entities see them through a `StampedView` installed in every `Slot` constructed on such a container (one view per container, shared by all menus): it shows stamped copies, keeps them, and writes a shown stack the menu changed back stripped (on the next access, `setChanged` or close); a changed stored stack is shown anew. Menu slots of block entities in the world refuse stamped stacks | stripping in `Slot.set` and stamping in `Slot.remove` alone leaks: swaps and shift-clicks move the raw slot stack (`getItem()`) and mutate it in place, so a ⅛ item would leave unstamped, i.e. as a normal item; the view makes every path see stamped stacks, and every vanilla path ends a mutation with `setChanged` or `set` |
| D56 | (P6) The boundary for hoppers, droppers and item entities is `HopperBlockEntity.addItem(from, to, stack, dir)`: a stack's real scale is its stamp, else its source block entity's lattice (code handing an unstamped stack to a lattice container counts as that lattice); the move happens only when that equals the target's lattice. A stamped stack entering its own lattice is stripped, the remainder stamped again | one call site covers every vanilla move and most mods' hoppers; unstamped stacks from code inside a lattice are that lattice's own (D29), so mod machines there keep working |
| D57 | (P6) The recipe wrapper strips `CraftingInput`, `SingleRecipeInput` and `SmithingRecipeInput`; other input types (brewing, mod inputs) pass unchanged when one-scale (they still match by item; their result isn't stamped) and match nothing when mixed. Results are stamped where the station builds them: the crafting grid (2x2 and table) now, other stations later | rebuilding an input needs its type; these three cover vanilla's stations without a block entity |
| D58 | (P6) The Gulliver Press is a block without a block entity that presses item entities lying on top of it, one item (shrink) or eight (grow) per 20 ticks while powered; the mode is a block-state property switched by using it; results leave its front. Tools keep their damage value (vanilla max damage at every scale, so the same relative durability); growing averages the damage of the eight | no container means no boundary questions and no menu; hoppers, droppers and players feed it by dropping items, and its output can be collected by a hopper |
| D59 | (P6) The creative tab lists the Press, then every registered item at every enabled lattice except 0, generated when the tab is opened. The tooltip is a common mixin on `ItemStack.getTooltipLines`; the inventory badge is client rendering and left for P1 | covers modded items with no lists; the tooltip needs no client-only hook |
| D60 | (P1) The lattice chunk packet carries vanilla's `ClientboundLevelChunkWithLightPacket` bytes for the lattice chunk, deflated; the other packets use vanilla's encodings (state ids, section var-longs `state << 12 \ | x << 8 \ | z << 4 \ | y`, block-entity update tags by type id, block-event bytes) | the client decodes exactly what vanilla decodes (palettes, heightmaps, block entities, light) with vanilla's code; deflating keeps a 192-section 1/8 chunk far below the 1 MiB custom-payload limit (the self-test's chunk packs to ~200–400 bytes) |
| D61 | (P1) Lattice meshes are drawn with vanilla's terrain pipelines but an own vertex shader that multiplies the section-relative position by 2^k (passed in the ChunkSection UBO's visibility slot) before fog and projection; section positions are relative to the camera's lattice cell (exact ints), the sub-cell remainder goes into the model-view | vanilla's terrain shader has no scale; scaling in the model-view would put fog distances in lattice units (1/8 content would fog out 8x too early); camera-relative ints keep float precision at tile coordinates of ±2^23 and world coordinates of ±3·10^7 |
| D62 | (P1) Section UBOs come from an own `DynamicGpuDataStorageMapped`, not `DynamicGpuData.writeChunkSections` | in indirect (multidraw) mode that call closes vanilla's instanced chunk-section buffer mid-frame |
| D63 | (P1) Seam band chunks are sent to the client (flagged); meshing reads them, never draws them | culling and smooth lighting at a tile seam read the neighbour cells through the region; the owning tile draws the cell |
| D64 | (P1) Range = the player's vanilla chunk square (view distance clamped like `ChunkMap`) mapped onto lattice chunks; client chunk storage radius `ceil(view / 2^k) + 1` (fine: `view · 2^-k + 2^-k + 1`); 24 new chunks per player per tick, nearest first, rescans on world-chunk change or every 10 ticks | "view distance measured in world units" of 15 with exactly vanilla's area; bounded per-tick cost |
| D65 | (P1) Changes are tracked from `LevelChunk.setBlockState` (every write) and flushed at the end of the server tick | octree splits/joins write without client-update flags (D19) but change what is drawn; one flush per tick batches section updates |
| D66 | (P1) Meshing is vanilla's `SectionCompiler` over a `RenderSectionRegion` subclass (composed light at the world cell centre, world biome tints), on the client thread, 16 sections per tick | R2 by construction (vanilla's renderers, models, AO, tints); the region is the only seam; synchronous meshing is simple and safe until the P8 performance pass |
| D67 | (P1) Block entities are extracted by their renderer directly (camera in lattice cells, view distance in world blocks) and submitted with PoseStack translate · scale(2^k) | `BlockEntityRenderDispatcher.tryExtractRenderState` checks distance against the world camera with the block entity's lattice position |
| D68 | (P1) Client lattice levels are keyed by (k, tile) of the current dimension and dropped all together when `Minecraft.level` changes; they never tick (light, block-entity client tickers and meshing run from the client tick) | 14.1; mirrors the server's reset on a dimension change; no stale levels across respawns or servers |
| D69 | (P1) Culling across lattices and the LOD threshold are pure functions (`LatticeCulling`); until markers carry occlusion bits the client draws every face against a marker | culling may only remove faces nobody can see; drawing too much is a cost, drawing too little is a hole |
| D70 | (P5) A coarse fluid's slice is a source only where the coarse cell is a source; below the surface of flowing coarse fluid the slices are full flowing fluid (falling, amount 8). Renewable or not is then the fluid's own `canConvertToSource` in the fine lattice | "flowing fluid never creates a source across a seam" with one presentation rule; lava's non-renewability comes from vanilla itself (and follows the `lavaSourceConversion` gamerule like the rest of the world) |
| D71 | (P5) Exported bodies get size x 2^k only through Gulliver (`halveSize`/`doubleSize`, | k | times); without Gulliver the size stays 1 except in self-tests, which record it with `Bodies.setTestSize` | `Bodies` promises size 1 without Gulliver (16.3); the home tag still records the lattice, so P3 can tell a 1/8 mob from a normal one |
| D72 | (P5) XP below one point (fine lattices) is carried per world until whole points add up | 1/8 ore XP is 1/512 of a point; rounding each orb would lose (or invent) XP |
| D73 | (P5) Taking fluid through a slice always consumes, for every fluid: split the coarse source down, remove the taken cell | one rule conserves lava exactly and is physically right for water too (water refills by its own vanilla rule) |
| D74 | (P5) Markers never explode; a ray through one loses the resistance of the content it presents (cover: the owner's; split: the volume-weighted mean of its children's) | each lattice's pass destroys its own blocks; marker writes by explosions would trigger "the new block wins" repairs and delete whole subtrees or big blocks; the mean keeps a split cell with one 1/8 obsidian from shielding like bedrock |
| D75 | (P5) Living entities are exported as copies (as a dimension change copies them, UUID kept); other entities are moved as the same object | AI goals and navigation hold the level they were built in; anvils, dripstone and dispensers keep changing the entity they just added, which must still be the exported one |
| D76 | (P5) Explosion passes run after vanilla's own, world first when the origin is a lattice; reach 2P + 2 world blocks; passes below power 0.1 skipped, passes above 128 capped at 128 (vanilla's own TNT cap) | fine passes then see what the coarse pass left (a stone wall the world blast broke no longer shields); vanilla rays travel at most about 1.7P; an 8x TNT's 1/8 pass would be P 256, millions of view lookups in one tick |
| D77 | (P5) A split cell in a real push is taken out of vanilla's structure when it resolves (inside `moveBlocks` only, keyed to that piston), its content read and cleared from the octree, and placed again one cell further after vanilla moved the rest (supports first, bottom up); popping fine blocks drop at their scale | vanilla's moving blocks can't carry a subtree, and a marker overwritten by a moving piston would be "repaired" by deleting its subtree; clearing first lets vanilla move into the vacated cell, placing last finds the destination vacated; the fine content teleports instead of sliding until P1 can show moving fine blocks |
| D78 | (P5) Lattice levels answer `canSpreadFireAround` with the world's answer at the mapped position | 26.3 spreads fire only within `fireSpreadRadiusAroundPlayer` of a player, and lattice levels never hold players, so fire in a lattice never spread or burned out its neighbours |
| D80 | (P4) Actions frame the player in the *block's* (or for placing the *item's*) lattice level, with `ScaleFrame.enterIn`, not in the lattice its size selects. Already framed in another level: the action is refused (fallback) | 9.2/9.3/9.5 say "frame-shifted into that lattice": vanilla reads the player's position, eye, facing and in-water/on-ground state in that level's coordinates; a body is framed in at most one level at a time |
| D81 | (P4) The ratio law is applied by exchanging factors after vanilla: `progress = raw / miningFactor(p, state, 0) * miningFactor(p, state, k)`, where raw already carries P6's lattice-0 hook from `Player.getDestroySpeed` | no change to P6's hook; for tools both factors are powers of two, so the exchange is exact (checked: 8x and 2x to 1e-5) |
| D82 | (P4) Chipping only for blocks of lattice <= 0 (the octree's `split` exists only there); big blocks (k > 0) are mined whole at the ratio law. The piece's progress is vanilla for the coarse block's state at the piece's lattice (s_tool / s_piece) | there is no big-block splitting (D15: no big air, no big split); mining a big block as a body finer than it is "indivisible coarser block" in 9.2's terms |
| D83 | (P4) Sweeping's progress is that of the slowest piece (each with its own ratio law), the tool wears once per swing, every piece drops through vanilla's `playerDestroy` in its own lattice | 9.2: "at the speed of the hardest piece x the ratio law, dropping everything"; wearing per piece would destroy a tool in one swing at a 1/8 village |
| D84 | (P4) Breaking reimplements `ServerPlayerGameMode.destroyBlock` loader-neutrally (vanilla's order, no loader events) instead of swapping the game mode's level | the game mode's `level` is private and NeoForge's patched version fires events with world assumptions; the vanilla sequence is short and identical in effect |
| D85 | (P4) Placing: the clicked cell in the item's lattice is the cell containing the hit point moved 2^min(k_i, k_hit) / 1024 behind the hit face; ownership is enforced by the lattice level's guard (D20) on vanilla's write rather than by a `LatticeWorld.place` call ahead of `BlockItem` | vanilla keeps every placement decision (replace, survive, unobstructed, block entity data); the guard already implements section 4's rules for every write (splits coarse air for fine writes, refuses occupied or covered volume), and calling the octree first would place without vanilla's checks or twice |
| D86 | (P4) Use is refused outside 1/8 <= q <= 8; when the block passes (or is out of the window) a held block item places in its own lattice, never in the hit block's | 12.2's table; going through `ServerPlayerGameMode.useItemOn` in the hit lattice would place a normal stone item as a 1/8 stone |
| D87 | (P4) Reach: eye to hit point <= (block interaction range + 1) x test size; with Gulliver the attribute is used as is. Menu distance (9.5) the same way: eye to the lattice block's world box < range + buffer x body size (vanilla buffer 4) | 9.1: Gulliver's reach scaling already gives frame units in world units; +1 is vanilla's server-side slack. Menus tick outside any frame, so the check maps the block to the world instead of framing the player |
| D88 | (P4) One serverbound packet `LatticeAction` for start/stop/abort mining and use; held-down mining is tracked on the server by game time x per-tick progress against vanilla's 0.7 | one channel, vanilla's own acceptance rule; the client can't make progress faster than the server allows |
| D89 | (P4) `LatticeBlockHitResult.getBlockPos()` is the lattice-k position, not a world position; the world point is `getLocation()` | consumers that understand lattices read `cell()`; others still get a face and a point, and the lattice position can't be mistaken for a world block by code that checks `instanceof` first |
| D90 | (P7) A framed mob's path is searched with vanilla's `PathFinder` and the mob's own node evaluator while the mob is in its frame, over a `PathNavigationRegion` subclass that reads the lattice's view | the evaluator measures the mob by its bounding box, block position and step height, which the frame already sets to frame values; reusing the mob's evaluator keeps every mob's own rules (doors, water, fences, malus) |
| D91 | (P7) Paths keep their nodes in frame coordinates and are followed in world units by pointing the move control at each node's world position | at 1/8 a node's world position is fractional, which vanilla's integer `Node` cannot hold; the move control, rotation and speed then stay vanilla and in world units like the rest of mob AI (7.6) |
| D92 | (P7) The frame search length is the world length x 2^-k, capped at 48 frame blocks (visited nodes 16 per block) | a 1/8 zombie's 16-block follow range is 128 frame blocks, a search region of 270^3 blocks and 2048 nodes each tick; 48 frame blocks (6 world blocks at 1/8) is a room and its doorways |
| D93 | (P7) Path types read the real block behind a marker (`Surfaces.surface`), collisions read the view's slices; lattice levels have no path type cache | a cover's own state is "pathfindable" to vanilla (its collision against an empty getter is empty), so a 1/8 mob on normal stone saw no floor and got a one-node path; the collision test must see the real slice (a cover of a slab is a fine slab, not a full block); the cache is keyed by lattice position only, and the view also changes when the world changes, which never invalidates it |
| D94 | (P7) Vanilla navigation is redirected at its one search method (`createPath` with the target set) and its `tick`; the frame path is returned as the navigation's own `Path`, and its node index follows the `Follower` | every caller (goals, `moveTo` overloads, recomputation) goes through that method, and goals keep seeing a normal `Path` that is done when the walk is done; nothing changes for size-1 mobs (the check is `Bodies.size`) |
| D100 | (P8-pages) Pages are counted from the lattice's bottom (absMin), not aligned to absolute y 0 like tiles: count = ⌈total / 4032⌉, H = the smallest multiple of 32 ≥ total / count, the last page ends at absMax | a dimension's vertical range is fixed, unlike the horizontal one, so the fewest equal pages give the fewest seams: Overworld −4 has 2 pages and −5 has 4 (aligned 2048-high pages would give 4 and 7); 4032 = 4064 − two bands |
| D101 | (P8-pages) Page level y = absolute y − absMin − n·H − H/2, so every page's own cells are level y [−H/2, H/2) with the bands just outside; H is a multiple of 32 | the same layout on every page, like D34's tile x; with H/2 a multiple of 16 each band is exactly one section, so "is this a page band" is a section test as "is this a tile band" is a chunk test. The offset is the page's D16 `yOffset`, saved with the level |
| D102 | (P8-pages) Exactly the lattices that don't fit one level are paged, in any dimension; their levels are `.../<k>/<tx>_<tz>/p<n>`; all others keep their ids and layout | Nether and End at −4 are 4096 tall (> 4064), so they page too (2 × 2048; −5: 3 × 2752); ids of existing tiles stay valid |
| D103 | (P8-pages) A page's logical height is the part of its level below the parent's logical top, clamped to [0, height] | the same rule as the unpaged layout (the parent's logical height in lattice units), per page |
| D104 | (P8-pages) `LatticeGeometry.compute` keeps returning null for paged lattices until the runtime wiring lands | enabling −4/−5 before the wiring would create levels taller than a level can be; with null they stay unavailable exactly as today |
| D105 | (P8-pages) `compute` stays null for paged lattices for good; `LatticeWorld` keeps a `LatticePages` per paged k beside `geometries[k]`, and each page level gets its own geometry from `forPage` | every caller that asks `geometry(k)` today means "the one level of k"; null keeps them away from paged lattices instead of handing them page 0's layout |
| D106 | (P8-pages) Page levels live in a separate per-tile array (`pageTiles`), not in the unpaged tile map; the (x, z) lookups (`tile`, `tileAt`, `levelOrCreate`) answer null for paged k and the new (…, page) and (x, y, z) overloads delegate to them for unpaged k | the default lattices (−3..+3) run exactly the old code path, and a caller that hasn't been made y-aware can't pick a wrong page silently |
| D107 | (P8-pages) Band logic is one rule over three axes: `isBand`, `nearEdge` and `reaches` take y, `mirrorToNeighbours` and `initBands` visit the 26 neighbours (dy only on paged levels), `copyChunk` copies only the source's own sections and only the cells the target reaches | a tile corner and a page seam are the same situation as a tile edge (D34), so the existing mirror and initial copy cover them; filtering by `reaches` keeps unpaged copies identical (a band chunk is always fully reached) |
| D108 | (P8-pages) `TicketMirror` is unchanged: it iterates `latticeLevels()`, which holds every page, and tickets by x/z | pages are separate levels over the same world chunks, so each page needs exactly the tickets of its column (plan step 6 holds without code) |
| D109 | (P8-pages) `scripts/selftest.sh` writes the run's `config/gulliver_blocks.json` every run, defaults unless `GB_SELFTEST_MIN_LATTICE` is set; `SelfTestPages` runs only with minLattice −5 | GBConfig rewrites the file at start, so a −5 run would otherwise leak into the next default run; the default runs stay −3..+3 and unchanged in check count |
| D110 | (P3 gaps) A non-living body's lattice is its matter: an item entity's is its stack's scale, any other's its `home` tag; it gets real dimensions (x 2^k, over Gulliver's own size where Gulliver sizes it) and a frame without Gulliver and without the 1.4 API. Living bodies keep D48 | 8.1/8.2 make exported things bodies of size 2^k; without this a 1/8 sand that falls becomes a normal sand and a 1/8 drop is a 0.25-wide body that can't enter a 1/8 hole. Their size is Gulliver Blocks' own doing, not a size Gulliver gave: D48's double scaling is about Gulliver's movement rules for bodies it resized |
| D111 | (P3 gaps) Item entities, falling blocks, boats and minecarts run their whole `tick()` in the frame (HEAD/RETURN injections per class), not single methods | their ticks are movement: gravity, drag and bounce constants, fluid floating, push-out of blocks, rail and boat physics, the landing. Per-class injections don't collide with other mods the way a redirect in `ServerLevel.tickNonPassenger` would |
| D112 | (P3 gaps) Inside those ticks, entity-to-entity work steps outside: boat boarding and pushing, the minecart's `pushAndPickupEntities`; a vehicle's fall is deferred to its passengers in world blocks. A falling block's own `causeFallDamage` (anvils) stays in the frame | 7.3: pushing and interaction are world units; the Entity Window finds the right bodies (box in frame units) but the push math mixes positions. The anvil's damage also decides in the same tick whether the anvil breaks instead of landing, so it can't be deferred (its distance is frame blocks: open item) |
| D113 | (P3 gaps) A player's packet move runs in the frame as a whole (`handlePlayerPositionChange` wrapped at its two call sites), with every check in frame units; teleports back step outside, chunk tracking is deferred, statistics are scaled back. The target and the start are aliased so that the round trip is exact. A player that is not in its level's entity sections has no chunk tracking | the checks are absolute numbers (100, 0.0625, 0.03125, 0.55) and the server's own `move` must collide with the lattice's blocks: both only mean the same thing in the frame. A world coordinate can't hold every bit of a frame coordinate in a fine tile (D41), and the server must end exactly where the client says it is, or the next packet's delta is off by an ulp. The guard keeps `ChunkMap.move` from dereferencing a player it never registered (the self-test's players; vanilla only checks `isRemoved`) |
| D114 | (P3 gaps) A framed body's portal step runs outside the frame, with the portal recorded at its world block; lattice-k portals leading to lattice k (8.6) are not built | inside the frame `handlePortal` asks the lattice level for the destination (its dimension key is neither Overworld nor Nether) and teleports from frame coordinates. Normal portals must keep working for bodies of any size; a 1/8 portal then leads to a normal portal, which is wrong only in scale |
| D115 | (P3 gaps) Framed players defer damage in `ServerPlayer.hurtServer` and `Player.hurtServer`, falls in `Player.causeFallDamage` (HEAD), not only in `LivingEntity` | D47's replay calls the virtual method again: the difficulty scaling and the fall statistic above `LivingEntity` would run twice, once with frame numbers |
| D116 | (P3 gaps) `LatticeLevel.hasChunk` is true while a body is framed there | `Entity.touchingUnloadedChunk` skips `doCheckFallDamage` (a player's ground state and fall) where the lattice has no chunk loaded, which is everywhere a tiny body walks on plain terrain; the view answers for those chunks |
| D120 | (P4 rest) Loader events for lattice actions are fired in the player's world at the world block the action touches (a fine cell's world block; for a big block the world block at the hit point, then the 8 corners of its volume), with the player unframed and the real block's state. NeoForge's break event is posted directly instead of through `CommonHooks.fireBlockBreak` | protection and claim mods key regions by dimension and world position; a lattice level's key and coordinates mean nothing to them and would read as "unclaimed". The common hook repeats vanilla pre-checks that run in the lattice anyway and would send the lattice state to the client as a world block |
| D121 | (P4 rest) The order of a right click on a lattice block is: loader use event, Lattice Wand, the block's use (12.2 permitting, not when sneaking with items), then placing a held block item. Placing has no second event at a world position: the use event covers it | vanilla's order with the wand first (a wand click on a chest must not open it); Fabric has no place event at all and NeoForge's `EntityPlaceEvent` is fired by vanilla's `ItemStack.useOn` in the level it runs in |
| D122 | (P4 rest) Push rule: doors, trapdoors and fence gates need q <= 2 and have no lower limit; they don't need the use window. Beds need the body's lattice. The rules also hold for blocks of the world, on vanilla's use path, by passing the block | 12.2's table and its own example ("a 1/8 can't swing a normal door", q = 8, inside the use window); pushing needs no finesse, so a giant may; a refused block must not swallow the click (the item in hand is still used) |
| D123 | (P4 rest) Held-down mining is driven by the server: the client reports what it holds the button on (`START_MINING`) and when it lets go (`ABORT_MINING`); the server accumulates vanilla's per-tick progress, shows the crack and breaks at 1. `STOP_MINING` stays for clients that predict (0.7 rule) | the client can't evaluate chipping, sweeping and the ratio law without the octree and the frame; a client that only names its target can't mine faster than allowed and needs no prediction to be correct. Cost: the break arrives one round trip later |
| D124 | **(removed with chipping and the Chisel, D271)** (P4 rest) A chisel makes the body act at the chisel's cut lattice: a divisible block coarser than the cut loses one piece of the cut size, everything else is taken whole, nothing is swept. Speed is the ratio law as it stands (a normal chisel on a 1/8 piece: 8x) | 9.4 "the tiny building tool": precision whatever the body's size; no new speed rule |
| D125 | **(removed with chipping and the Chisel, D271)** (P4 rest) The cut size lives on the chisel stack and right click steps it; a block is never left "split but whole" | 9.4's "split, split, split, then knock pieces out" contradicts section 4: a split with eight equal children is joinable and coalescing joins it at the end of the tick (the verifier reports it as an error). Splitting as part of the removal is D18. Same result for the player: choose the size, knock pieces out |
| D126 | (P4 rest) The wand moves a block one lattice step as an object (state and block entity data, silently); "join a split cell" is growing; two-part blocks are refused. The overlay switch shows the octant a shrink would use, not a full grid | the block must arrive as it was (no drops, no "broken" side effects); joining equal pieces is automatic (coalescing), so the only join left to do by hand is an object growing; a block and its other half can't change scale separately. A full grid needs own line drawing, which nobody can look at yet |
| D127 | (P4 rest) A respawn point in a lattice is vanilla's `RespawnConfig` with the lattice level's dimension key and the level position; it is mapped to the world when the transition is computed. The lattice a body sleeps in is remembered per body in memory, not saved | 9.5 "(dimension, k, pos)" is exactly the lattice level's key plus a position, and vanilla already saves, validates and consumes it; a sleeper after a restart wakes up (vanilla's check fails), which is harmless |
| D128 | (P4 rest) The client replaces `Minecraft.hitResult` only for hits on lattice blocks; hits on the world stay vanilla's and are turned into lattice actions per click, only when the action differs from vanilla's (chip, sweep, chisel, wand). The outline goes through vanilla's `BlockOutlineRenderState` with a world-unit shape | a normal player in a world without scaled content keeps every vanilla code path and prediction; the outline is drawn by vanilla's own code (R2 by construction) and needs no renderer of ours |
| D129 | (P4 rest) Using a lattice block is predicted on the client by the block's own use on the client lattice level; mining is not predicted | vanilla's prediction with vanilla's code (doors swing at once; a pass lets the item be used in the air); see D123 for mining |
| D130 | (P7 rest) For spawning in lattice k, the nearest player is the world's and distances to it are world distances in lattice blocks: vanilla's 24 (minimum) and 128 (range, despawn check at spawn) mean 3 and 16 world blocks at 1/8, 48 and 256 at 2x. In addition nothing is spawned farther than the category's despawn distance in world blocks | scale equivalence: a 1/8 meadow is "far enough away" at 24 of its own blocks; in world blocks a model village on a table would never grow anything while its owner is near. Despawning stays in world units (AI distances, 7.6: Gulliver's side), so the world limit keeps coarse lattices from spawning mobs that vanish in the same tick (at 2x the window is 48..128 world blocks, at 4x 96..128, at 8x none) |
| D131 | (P7 rest) A lattice only grows mobs on its own blocks: the spawn position or the block below it is a real block of that lattice (not a cover of coarser content, not a split) | otherwise every 1/8 chunk with one 1/8 torch would grow 1/8 animals on the normal grass around it; "a 1/8 meadow grows 1/8 sheep" is about the meadow |
| D132 | (P7 rest) Caps per world, lattice and category: mobs with home k against `ceil(cap x spawnable chunks / 289)`, strictly (packs are cut); mobs with a home don't count against the world's cap. A spawnable chunk is a loaded lattice chunk with data within 128 lattice blocks of a player | 7.6's rule, with vanilla's own formula at the lattice's scale (17 x 17 chunks of 1/8 blocks hold what 17 x 17 normal chunks hold). Rounding up lets a small build have one mob per category instead of none until it spans 29 chunks; cutting packs keeps "one" one |
| D133 | (P7 rest) The pass is the mod's own loop around vanilla's `spawnCategoryForPosition`, at the end of the server tick; the start height is random between the chunk's lowest non-empty section and its surface; no local (per-player) cap and no spawn-potential budget | vanilla's chunk loop is tied to player chunk tracking, which a lattice level doesn't have; the rules themselves stay vanilla's. Vanilla draws the height from the level's bottom, which for a lattice level is thousands of empty rows below any content |
| D134 | (P7 rest) A framed mob's move control decides jumps in frame units: the offsets to the wanted position (and the "arrived" threshold) are divided by 2^k, the width is the frame width, and "the block I stand in is in my way" reads the lattice's view at the mob's frame position | the two tests are about the mob's own blocks: one frame block up is more than its step, and a world split cell around a 1/8 room is not one block in the way (a 1/8 pig hopped all the way through it) |
| D135 | (P7 rest) The POI bridge runs block-and-POI brain behaviours in the mob's frame with the lattice level as their level, instead of translating POIs into world coordinates | a world block position can't name a 1/8 bed (512 of them fit one world block), and vanilla's distances (48 to search, 2 to sleep, 1.73 to work) are block counts that belong at the mob's scale; in the frame vanilla's code is right as it is, and the lattice's own POI manager, tickets and saving are used unchanged. The split by behaviour keeps entity behaviours (trading, gossip, panic) in world units, where the other entities are |
| D136 | (P7 rest) Memories made in a frame keep frame coordinates: `GlobalPos` with the lattice level's dimension, walk/look targets tagged with their lattice level and converted when read outside; `MoveToTargetSink` runs in the frame when the walk target is tagged | exact and self-describing (it survives saving; vanilla's own dimension checks keep world behaviours from using such a memory as a world position); "close enough" for a walk to a 1/8 bed must be counted in 1/8 blocks |
| D137 | (P7 rest) A framed mob's sleeping position is a frame position; start/stop sleeping and the bed check run in the frame | the bed is a block of the lattice level; vanilla sets the bed occupied, places the sleeper and finds the stand-up position with block reads at that position |
| D138 | (P7 rest) The golem of a framed villager's village is spawned in the villager's frame | the roadmap's exit criterion (1/8 golems for 1/8 villages); vanilla's search (around the villager, on solid ground) then runs at the villagers' scale and export gives the size. The villager count around (10 world blocks) stays in world units like other entity queries |
| D139 | (P7 rest) `LatticeLevel.addFreshEntityWithPassengers` exports the tree once | vanilla's default adds the entity and each passenger separately; the exporter already takes the passengers along, so a jockey's rider would be exported twice (read from the code; no jockey was forced in a test) |
| D140 | (P3 rest) Projectiles run their whole tick in the frame; entity boxes are mapped into the frame for the hit test; `onHitEntity` runs outside in world units (damage by world speed); pearls, potions and dragon fireballs land outside as a whole | block hits must use the lattice's blocks and positions, entity damage needs the world level and world units (7.3, 8.4). Mapping boxes in keeps the hit point exact where the projectile flies. A pearl teleports its owner and a splash measures distances to entities: frame numbers there would be wrong or dangerous (a teleport into a lattice level). Mixin note: a bare method name selects only the first overload; the redirect names all three by descriptor |
| D141 | (P3 rest) Primed TNT explodes outside its frame with its stored world power; a TNT minecart's speed and power are converted when it is set off outside its frame; a fall replayed in world units (D47) doesn't set it off again | P5 exports TNT with power x 2^k (D71): scaling again in the frame would double it. The cart's power is computed at the explosion from its own speed, so the units must be made right there. Whether the fall sets it off was decided in the frame (3 of its own blocks) |
| D142 | (P3 rest) An explosion started in a lattice level while a body is framed there becomes a world explosion (power x 2^k, body outside); the Entity Window is closed in P5's lattice passes. `handleMoveVehicle` runs in the vehicle's frame as a whole (HEAD inject that re-enters the method), the rider stays unframed and is seated in the world | with the window open a lattice explosion would hit world entities by frame distances and the world pass would hit them again. For vehicles the same reasons as D113; the method has no inner call to wrap, and framing the rider would put frame coordinates into a body other code sees |
| D143 | (P3 rest) Lattice-k nether portals lead to lattice k (8.6): the destination is computed in the world step from the portal block recorded in the frame; new portals stand wholly in free space (bottom row on the ground) and are placed through the octree; no site means a normal portal. End portals and gateways are unchanged | vanilla's `createPortal` reads heightmaps and digs its bottom row into the ground; a lattice level has no heightmap of the world's terrain and can't write into coarser blocks. The fallback keeps every portal usable |
| D144 | (P3 rest) A framed falling block's `causeFallDamage` gets the world fall distance (also for the anvil's chance to chip) | damage is a body rule (7.4, D47); a 1/8 anvil falling 8 of its blocks fell one world block |
| D145 | (P3 rest) Detection queries of pressure plates, detector rails, tripwires and buttons see, in a lattice level, the bodies whose frame is that lattice, framed or not; all other lattice queries outside a frame stay empty (D46) | the re-check must find the body that pressed; opening the window for everything would let pistons move world bodies by lattice amounts (D46). Filtering by the body's lattice keeps the count the same at the press and at the re-check |
| D150 | (R3 matter) Fine light engines see coarser blocks through a read-only view (chunk sections via `getChunkForLighting`, a per-level link to coarser tiles) instead of materialized covers; only solid blocks count, and sky sources still ignore coarser occluders (their shade stays the world engine's, composed by min) | no thousands of cover writes per build; no fine-scale darkening under normal roofs, trees or water; light thread only reads what vanilla's engine reads off-thread |
| D151 | (R3 matter) A non-block item used on a block acts in the finer of the item's and the block's lattice, player framed there; 12.2 is checked against that lattice | a coarser tool works a finer block; a finer item only reaches the slice, where Appendix B's rows (bone meal x v, fire x a) already apply |
| D152 | (R3 matter) Buckets and water-placed block items (own ray) act in their own lattice, reach in frame blocks | 10.4: a container moves matter of its own scale |
| D153 | (R3 matter) Taking from a big (k > 0) source first turns it into its 8^k normal sources | the octree never splits big blocks; volume is conserved |
| D154 | (R3 matter) Lava at a seam lights fire in its own lattice (beside a slice lava ignites; at a split cell with the ignitable share of its volume); a fire holds beside burnable content of another scale; the owner is then taken by the fire row | one escalation rule (the fire row) decides the burn; lava's own random source, so vanilla's sequence is unchanged |
| D155 | (R3 matter) A slime or honey block drags a split cell only when a fine block inside touches the shared face and is not the other glue; the cell then moves whole | 12.5 glue with the rigid-group rule; decided from `isPushable`'s connection direction, no extra resolver hooks |
| D156 | (R3 items) A bundle's boundary is the block-entity rule: strip in, stamp out, keyed by the bundle stack while vanilla's bundle handlers run | a pressed bundle (1 into 8 smaller, components kept) then holds the same matter |
| D157 | (R3 items) The ammo window filters `Player.getProjectile`; creative gets an arrow of the launcher's scale | one hook on both loaders |
| D158 | (R3 items) Stations without recipes clear their result when inputs differ in scale (anvil included) | 11.1's same-scale rule; their results already keep the first input's scale |
| D160 | (Client bring-up) The harness creates its world itself on quick play (void overworld, vanilla nether/end), `scripts/golden.sh` writes fixed client options and recreates the world unless `keep` | unattended; flat nether/end would show vanilla's experimental-world screen on every load |
| D161 | (Client bring-up) Where the client has no lattice light for a column, the composed light is the world's alone | an unlit column reads 0, which made faces at chunk borders black |
| D162 | (Client bring-up) The reference scene is static and stands at the same level cells (1600, 20, 1600) in every lattice level, on a chunk corner | position-seeded model variants and anything else keyed by block position are equal; the chunk-border light path is always exercised |
| D163 | (Client bring-up) New clientbound `Light` packet (vanilla's light-update data, deflated): on every light change of a lattice level, and for the eight columns around each sent chunk (again 10 ticks later); the server re-pulls block light across the border whenever a chunk is sent | the chunk packet carries the light of the moment it was sent; light crosses into chunks that have no data, are not tracked and are never saved |
| D164 | (Client bring-up) The section compiler never meshes a marker's fluid (world and lattice levels); neighbours still see it. The harness compares the pool region separately | a marker presents fluid for physics, the owner lattice draws it once |
| D165 | (Client bring-up) Inside an opaque lattice block the composed light is the lattice's own (0) | vanilla's smooth lighting reads those cells |
| D166 | (Client bring-up) Left as designed (D38): sky light is min(lattice, world), so in the shade of 2x+ blocks it is darker than the scale-equal picture (18 of 432 probed values at 2x, 35 at 8x). The light check reports it and does not fail on it | it is what makes big blocks' shade agree with the world blocks beside them; changing it is a design question |
| D167 | (Client bring-up) The harness times its pictures by animated-texture steps | vanilla advances animated textures once per rendered frame that ticked, not once per tick |
| D170 | (P8 ship) 1.x block entities are taken out of the chunk's saved data in `SerializableChunkData.read` and converted by the end of that tick; the 1.x blocks and block entity types are not registered | vanilla drops a block entity it doesn't know, with a warning, as soon as it loads or saves the chunk, so the read is the one place the data is still there; conversion needs the server thread and the lattice levels; unregistered blocks never reach a client or a registry sync |
| D171 | (P8 ship) "Once per chunk, versioned" (18) is: the conversion consumes its input, and placing is idempotent (a block already where it belongs counts as done, a fluid unit only goes into an empty cell). No version stamp is saved | the 1.x block entities are gone from the chunk when it is saved again (the chunk is marked unsaved), so there is nothing to run twice; if the server dies before that save, the second run finds its own blocks and changes nothing (self-tested). A stamp would be saved data without a reader |
| D172 | (P8 ship) Migration places with `LatticeWorld.placeQuiet`: clients are told, neighbours and shapes are not updated (`onPlace` still runs, so fluids schedule their tick) | the content was valid where it was saved, and its surroundings may sit in a host or chunk that is converted later: a 1/8 torch would pop off before the 1/8 block it hangs on exists |
| D173 | (P8 ship) Content off the lattice grid moves onto it: a micro entry to the nearest free aligned position in its host (ties: lower y, z, x), a big block to the cell sharing the most volume with it, then the other cells it touches. What fits nowhere, or whose lattice is disabled, is dropped there as a scaled item with its block entity data and unlimited lifetime | 1.x allowed any 1/8 offset and any world block as a corner, lattice cells are aligned (4); the shift is at most half the block's edge; both halves of a 1.x two-part block (door, bed) have the same offset from the grid and move alike; an item on the ground loses nothing |
| D174 | (P8 ship) 1.x's two items and its item component stay registered under the old ids and are converted in `ItemStack`'s `(Holder, int, DataComponentPatch)` constructor: the item by a static `@ModifyVariable` before the stack exists, the component at `RETURN` | every decode path (containers, item entities, player and ender inventories, modded storage) builds stacks there, so no saved format has to be walked; an unknown item id or component would fail the stack's codec and delete it. The component has no network codec: a 1.x stack never exists long enough to be sent |
| D175 | (P8 ship) Micro fluid units become lattice −3 liquid blocks with vanilla's level (source 0; flow 8 − amount; falling +8; a full non-source unit is a falling column); a 1.x scaled fluid "block" item becomes that fluid's bucket at that scale; saved block states are read as `{Name, Properties}` and as 26.3's form | 18 "micro fluid voxels become sources/flows of lattice −3"; 1.x's units used vanilla's amounts, so the mapping is `FlowingFluid.getLegacyLevel`; a fluid block has no item, the bucket is what holds it (P5's fine buckets); 1.x ran on 26.1/26.2 and vanilla's data fixers never see a mod's own fields |
| D176 | (P8 ship) Band rows of a page don't tick: `tickBlock` and `tickFluid` cancelled in `ServerLevel`, random ticks cancelled in `BlockStateBase` and `FluidState`, block entity tickers through `LatticeLevel.shouldTickBlocksAt(BlockPos)`; counters in `LatticeTicks` for the self-test | a band row is a section inside a ticking chunk, so the chunk test that keeps tile bands quiet can't see it; the owning page already ticks the cell and its result is mirrored (5.3, D107). Cancelling at the tick, not at scheduling, also covers ticks scheduled by `onPlace` of a mirrored copy |
| D177 | (P8 ship) `GBConfig` holds exactly the settings that have an effect today, each once in `GBConfig.OPTIONS`. Section 19's `maxSplitCellsPerChunk`, the bandwidth cap in KB/s and `latticeRenderDistance` are not in the file yet; the network cap exists in the unit the tracker works in (`latticeChunksPerTick`); `splitsPerTick` stays the per-tick total it was | a setting that does nothing is worse than none, in the file and on the screen; those three need a mechanism in the octree, the network layer and the renderer (other phases' code). One list keeps the clamp, the screen and the tests from drifting apart |
| D178 | (P8 ship) The random-tick budget is per lattice per dimension (all tiles and pages of a lattice share it), measured around `ServerLevel.tickChunk`; when it is used up the remaining chunks of that lattice skip `tickChunk` for this tick. An edited lattice range is written to the file but applies at the next start | 19: "per-lattice tick-time budget, random ticks deferred, never block/fluid ticks"; `tickChunk` is exactly the random ticks of a lattice chunk (weather is the world's). Lattice levels, their geometry and the creative tab exist per range, so a live change would leave levels without a lattice |
| D179 | (P8 ship) Languages: en_us and Gulliver's 14; the mod's name is never translated. The settings screen is vanilla widgets in common code, reached through Mod Menu on Fabric (optional, compile-only) and the mod list on NeoForge. The output of the `/gulliver_blocks` debug commands stays English literals | the design names 15 languages without listing them, Gulliver ships these; the owner named the mod "Lilliput Unbound" (2026-12-08); the debug commands print the octree core's free-form reasons and are read on server consoles, where no language file is loaded and a key would print raw |
| D180 | (R4 range) `Exporter.rehome` reads the body's size inside the lattice before it stamps the stack and adds the home tag, and `resize` multiplies that by 2^k | a non-living body is the same object before and after the export; once it carries the tag (or a scaled stack) `Bodies.size` already answers 2^k, and the size came out as 2^(2k). Right by accident at the default range (clamped to −3), wrong with −4/−5 enabled |
| D181 | (R4 range) A body is framed in the page of a paged lattice that holds its feet; below or above the pages it is framed in the bottom or top page (`ScaleFrame.frameLevel`) | the (x, z) lookup answers null for paged lattices (D106), so bodies of 1/16 and 1/32 matter moved unframed in the world and a falling 1/32 sand landed as a world block. A page's bands hold the neighbouring page's 16 border rows, so a body near a seam sees across it, and the next frame picks the page it has moved into. Outside the pages there is only air, as outside any level's height |
| D182 | (R4 range) `SelfTestRange` (index 9) is one part for both ends of the range: the coarse half runs with `maxLattice >= 4`, the fine half with `minLattice <= -4`; it starts at place tick 300 | the default runs keep their check counts; the part force-loads and generates far chunks (a lattice-5 body's region lies at world x 720,000), and queued at tick 0 that chunk loading delayed the chunks P5 expects loaded at tick 1 (4 P5 export checks failed in the one run that tried it). For the same reason each pair of bodies is spawned only once the chunks of both bodies tick entities (up to 40 ticks after tick 340): in one run the 1/16 sand's chunk was not ticking yet when its size-1 partner started |
| D183 | (R4 range) `SelfTestP3Portals` takes an arrival's position in the tick the body first appears on the other side and switches its AI off | the arriving body is a new entity with a pig's goals and no test size; ten ticks later it may have strolled out of a 1/8 portal block. The portal code was right; the check was reading a later position |
| D184 | (R4 range) No change at 16x/32x to what a world block inside a big block does: unforced it is refused, forced (or by `/setblock`) the big block goes whole and the new block stands alone | D15/D82: big blocks are never split or chipped, at any coarse lattice; the self-test now checks exactly this at 16x and 32x (32768 covers become air) |
| D185 | (R4 range) Explosion expectations at 16x/32x follow 8.5 unchanged: the lattice pass has power P / 2^k, so TNT (4) cannot break a 16x or 32x block and a blast needs about 2^k to take a weak one | conserved scale: a 32x block is 32768 blocks of matter. The pass for TNT at 32x still runs (0.125 ≥ the 0.1 floor) and destroys nothing |
| D186 | (R4 range) Body scenarios at 16x/32x in this package: a falling mob and falling sand (one floor block each). Walking, swimming and the other P3 scenarios are not repeated there | a 12 x 4 floor of 32x blocks is 1.5 million covers per scenario; the frame code has no size-dependent branch between +2 and +5, and the two scenarios cover entering the frame, gravity, landing, deferred falls and a block written by a framed body |
| D187 | (R4 range) `SelfTestP8Ship` accepts `maxLattice >= 3` for the run's config | it checks that the file was read; the range is the script's choice |
| D188 | (R4 integration) The store text promises 1/8× to 8×, with 16× and 32× as an experimental option; 1/16× and 1/32× are not advertised, and the Chisel line says "down to 1/8" | the store text may only claim what is built and verified: 16×/32× are verified on the server (R4 range) but not drawn or handled in a client run; 1/16 and 1/32 have no working client yet (pages of one tile share a client key, `Hands` uses the unpaged lookup) |
| D190 | (R4 life) The P7 self-test ends the villager's pre-claim stroll in the tick it claims its bed (walk target erased, navigation stopped), and its night ends when the villager has slept 5 ticks and has its meeting point, at the latest at place tick 330; the morning checks run 30 ticks after | the flake's cause: a homeless villager at night draws a stroll of up to 15 blocks (vanilla's rest package) and vanilla walks it to bed only when it has no walk target; on the 16 x 16 test floor the stroll took up to 190 ticks. The test is about claiming, walking to and sleeping in a lattice bed, not about that stroll. Event-driven because any fixed tick is either a bet or wasted day |
| D191 | (R4 life) A mob whose home is lattice k despawns by vanilla's distances in lattice blocks (world distance / 2^k); the spawner's own "would vanish at once" limit uses the same scale. Mobs without a home tag keep world distances whatever their size | the counterpart of D130: a mob spawned 24–128 lattice blocks from a player must not be judged by 128 world blocks (a 1/8 mob would stay until its player is 128 blocks away, 8x its spawn range; a 2x mob spawned at 200 world blocks would vanish in the same tick). Home, not body size: the home tag is what says "this mob belongs to that lattice" and is saved; a Gulliver-resized world mob is Gulliver's to judge (7.6). Supersedes D130's "in addition nothing is spawned farther than the category's despawn distance in world blocks" |
| D192 | (R4 life) A farmer's farmland sensor and its harvest, bone meal and field stroll behaviours run in its frame (the POI bridge's rule, D135) | they are about blocks: the farmland of a 1/8 farmer is 1/8 farmland, which a world position cannot name; in the frame vanilla's scan (4 blocks), reach (1 block) and block changes are right as they are |
| D193 | (R4 life) Farmland is trampled by a body of its own lattice by vanilla's rule (fall distance and body volume in frame units); bodies of another scale don't trample it | the fall is handled where the body moves: a framed body lands on the lattice's farmland block, a body of another scale lands on the cover or split marker, which has no trample rule. For a smaller body this equals vanilla's size threshold (a normal zombie is 0.09 block volumes at 2x, under 0.512); a much larger body flattening fine farmland would be an effect across scales, which belongs with the other cross-scale effects (explosions, D75), not here |
| D194 | (R4 life) Of vanilla's custom spawners, the one bound to a place runs per lattice (cats: a lattice village with claimed beds); the ones bound to a player stay the world's and are not run per lattice: phantoms (above a player who hasn't slept), pillager patrols (24–48 blocks around a random player, on the world's surface), the wandering trader (at the player or a meeting point near it) | a lattice is content at a place; phantoms, patrols and the trader come to a player, whose scale is Gulliver's business, and the world already sends them. Running them once per lattice would multiply them by the number of lattices around a player |
| D195 | (R4 life) A lattice cat spawns on top of the lattice's own blocks in the chosen column, not at the player's y | vanilla takes the player's y because player and village share a scale; a player's y names one row out of 2^-k for a fine lattice, so a 1/8 village would practically never get a cat. D131's rule (a lattice grows mobs on its own blocks) gives the row |
| D196 | (R4 life) Zombie sieges per lattice are not built this round | same class as cats (bound to a village, D194) and the same recipe would work (vanilla's `VillageSiege` state per lattice level, the player test answered by the world, spawn spots on the lattice's own blocks), but it needs a dark lattice surface at night to test and there was no time left to verify it; nothing unverified is merged |
| D197 | (R4 life) Raids at a lattice village are out of scope for the lattice as it stands | a vanilla `Raid` lives in one `ServerLevel` and assumes its players, raiders and village share that level: the boss bar and heroes come from `level.getPlayers`, raiders find their raid through `level.getRaidAt(blockPosition())` and are saved by raid id in that level, and their goals walk to the raid centre as a world position. Lattice levels hold no players and no entities (D46, D78). A raid at a 1/8 village needs its own design: the raid kept in the world with a mapped centre, the village tests answered by the lattice, raiders exported at lattice size with framed raid goals |
| D198 | (R4 life) Bees are not bridged this round | a bee's hive and flower logic is ten goal classes inside `Bee` plus methods called from `aiStep` (`isHiveValid`, which forgets the hive every 20 ticks when the world has no hive at that position), raw `moveControl.setWantedPosition` targets, flying navigation and entering the hive (the bee is discarded inside the block entity's call). Each needs its own frame handling and a flying test over hundreds of ticks; that does not fit this session. What already works by export: a bee released by a hive of lattice k appears in the world at the lattice's size (not covered by a test) |
| D199 | (R4 life) POIs across a tile seam are not built this round; a framed mob keeps using only the POI manager of the tile it stands in | read from the code, not tested: band copies of a neighbour tile's beds are written with `setBlock`, so they are POIs of this tile's manager too and a villager can find and claim the copy, but the claim is not shared with the owning tile (two villagers on the two sides can claim the same bed) and the memory names the first tile's dimension, so vanilla's dimension checks stop the villager using it once it has crossed. The fix needs claim forwarding between a POI and its band copies and re-basing a mob's position memories when its frame's tile changes. The seam is at world x/z = ±2,097,152·n at 1/8 (4.2 M at 1/4, 8.4 M at 1/2), so the gap is real but far out. POIs next to or across a coarser cell are not a seam: one tile's POI manager holds them, and paths already cross covers (P7's room and village) |
| D200 | (R4 client) `Aim.beats`: when nothing is hit yet (best distance infinite), any hit at a finite distance wins, whatever its lattice | the relative tie tolerance of an infinite distance is infinite, so every first hit "tied" with nothing and coarse lattices lost the tie; a tie rule only makes sense between two hits |
| D201 | (R4 client) The harness takes all pictures of a lattice in one visit, as stages (plain, crumbling, transparency, oit, animation, night); each stage's reference is the same stage at lattice 0 in the same run; each stage must also differ from the picture without it (0.1 % of the pixels) | one chunk load and one light settle per scene; nothing stored that goes stale with a texture or shader change; a missing effect cannot pass by being missing at lattice 0 too |
| D202 | (R4 client) Pictures of coarse lattices (k > 0) are judged after taking out distance fog: a least-squares line per channel (b = (1 − f)·a + f·F), f capped at 8 %; fine lattices are judged plain; the plain numbers are still logged | fog in world distances is intended (D61) and is not a uniform shift: it moves dark pixels most, which put the 8x crumbling picture over the limit; a capped linear fit cannot hide a missing or misplaced block (unit test) |
| D203 | (R4 client) Golden runs hold the lightmap's block-light flicker at zero | vanilla changes block-light brightness by a random amount every tick; two night pictures would differ by chance |
| D204 | (R4 client) The night picture shows the scene's own lantern only; no world light source beside a lattice scene | a world light beside a scaled scene is not scale-equal to anything at lattice 0 (15 blocks of reach are 120 cells at 1/8); composed light is covered by the light-value check |
| D205 | (R4 client) Block-entity animation is checked by state on the way (lid openness 6 ticks after the event, ±0.25 against lattice 0) and by a picture of the finished animation; no picture mid-animation, no bell or enchanting-table picture | a frame mid-animation depends on the partial tick of the frame; the lid's end state and its progress are deterministic |
| D206 | (R4 client) A lattice block entity's renderer gets the breaking progress of its block with the pose translate(block − camera) · scale(2^k) | vanilla gives chests' cracks through the renderer's extraction, not through the block-model overlay; the pose is the same one the renderer draws with |
| D207 | (R4 client) "Improved transparency" is switched through the option at run time and has its own picture per lattice | the OIT stages are a separate draw path of the lattice renderer (own passes and pipelines) |
| D208 | (R4 client) `scripts/golden.sh`: default time limit 600 s (was 420), more result lines printed | a run is now about 3 minutes after start-up |
| D209 | (R4 client) The two optional P1 items (early lattice-3 chunk send, border light on the server thread) are left for the next round | time; neither blocks the play-test |
| D210 | (R4 things) A bundle's fullness is vanilla's at the bundle's own scale (64 ⅛ diamonds fill a ⅛ bundle); items of any other scale are refused, there is no volume fraction for smaller items in a bigger bundle | 12.3: a container holds exactly its own scale and stack sizes stay vanilla; crossing scales is the Press's job, and a pressed bundle keeps its contents (D156) |
| D211 | (R4 things) A shulker box item keeps its contents in vanilla's `container` component without scale components; the box's scale is theirs, as a block (the lattice it stands in), as an item (its stamp) and when it spills (D156's hook). Nothing new is stored. The tooltip lists the contents as vanilla does, followed by the box's scale line, which applies to them | 10.4; one rule for block and item form means placing and breaking copy the component unchanged, and the Press conserves matter |
| D212 | (R4 things) Slot classes that override `Slot.mayPlace` without calling it get the boundary rule one by one through `Boundary.slotTakes` (view of a lattice block entity: its lattice's scale; block entity in the world: scale 0; any other container: no rule): `ShulkerBoxSlot` and the brewing stand's three slots now, the furnace fuel slot already | there is no common call site below `mayPlace`; a loose container (client menus, the beacon's payment slot) has no lattice to check against |
| D213 | (R4 things) Grindstone experience is vanilla's × 8^(k − j) for an item of lattice k at a grindstone in lattice j, rounded stochastically, hooked in the result slot's `getExperienceAmount` (an anonymous class, `GrindstoneMenu$4` on both loaders) | XP is volume (8.1, D72); the orb's export out of lattice j multiplies by 8^j, so the product is 8^k; without it the Press multiplies experience |
| D214 | (R4 things) The part's checks that look for entities run from tick 20, and bundle clicks go through a `ChestMenu` on a loose container set as the player's open menu | entities added to chunks forced in the same tick can't be queried yet; `InventoryMenu.slotsChanged` sends a packet and needs a connection |
| D215 | (R4 things) The real bow shot checks which arrows are used up, not the flying arrow's scale | the projectile entity's own scale (10.2 "its own scale = the ammo's scale") is not built yet and belongs to frames |
| D220 | (R4 compat) `maxSplitCellsPerChunk` counts split **world** cells (lattice-0 split markers) per world chunk, default 4096, range 256..98304. It is enforced where a world cell would become split: `LatticeOctree.place` (refusal `SPLIT_CAP`, nothing changed) and the vanilla-write guard. Cells that are split already take content without limit; removing content that joins a cell back frees the budget; the 1.x migration is exempt | the count is in the world chunk's own sections, so it needs no lattice level loaded and survives restarts without saved data; each split world cell bounds the fine content under it (at most 8^-minLattice cells), which is the memory row of 19; refusing at the split keeps the octree valid (no half-made chains); migration must never drop content that exists (D173) |
| D221 | (R4 compat) The bandwidth cap is `latticeBandwidthKB` (KB/s per player, default 256): a byte allowance per viewer, refilled per tick up to one second's worth, charged with the encoded chunk data after sending; the order is nearest first over all lattices. `latticeChunksPerTick` stays as a second limit. Updates to chunks a player already has are never held back | 19: "per-player lattice bandwidth cap, farthest sections first deferred"; sorting per lattice level would let a far chunk of one lattice go before a near chunk of another; charging after sending means a chunk bigger than the allowance is never stuck; holding back block updates would show a stale world |
| D222 | (R4 compat) `latticeRenderDistance` is one number in world chunks (2..32, default 32) for all lattices below 0, measured horizontally to the section's nearest point; lattices above 0 are always drawn | 19 says "per lattice"; one slider that fine lattices share is what a player can use, and a per-lattice table can still be added to the file. Big blocks stand on invisible covers, so not drawing them would open holes; at the default the setting limits nothing, as before |
| D223 | (R4 compat) The allow/deny list filters `MinecraftServer.getAllLevels()` by the calling class (class name prefix; no dot = package). Built in: JourneyMap and Xaero's map mods. The two lists are in the config file only, not on the screen. Minecraft, the loaders and this mod are never filtered | 17: "known problem mods get a tiny compat patch that skips them (an allow/deny list in the config)". One hook covers every such mod without compiling against any; a class prefix needs no loader-specific lookup from class to mod and also works for a library inside a mod; a wrong entry for the game itself would stop lattice levels from ticking and saving, so it is impossible |
| D224 | (R4 compat) Claims need no module: the loader events of D120 are the contract, checked against the real Open Parties and Claims in an optional self-test run (`-Pcompat=opac`), through OPAC's API by reflection | a compile dependency for a test would put a claims mod into every build; OPAC's handlers were read from its jar and are exactly the events P4 fires |
| D225 | (R4 compat) Compat mods come from Modrinth's Maven only, pinned by version id, behind `-Pcompat`; nothing is added to a run without it. Only mods with a plugin class in `gulliverblocks.compat` are compile-only dependencies | one repository with an exclusive content filter; a version id can't be re-pointed the way a version number can; the default build and self-test must not depend on any of them at run time |
| D226 | (R4 compat) EMI and Create modules wait: neither has a 26.3 release (Modrinth, 2026-12-08) | code against a guessed API can't be compiled or tested; the catalog takes one line each when they ship |
| D227 | (R4 compat) Jade is handed the lattice block through its ray-trace callback, with Jade's server data off for lattice blocks; WTHIT, JEI and REI plugins are not written | Jade does its own ray cast, so without the callback it names the wrong block: that is a bug with Jade installed, not a missing feature, and the callback API fits in 20 lines; the server would look the lattice position up in the player's world, so server data stays off until lattice positions are sent. The other three need a window to be judged at all (a selector widget, item display) and were left out when the round was cut short |
| D228 | (R4 compat) Sodium and Iris get no code this round; what was read from Sodium 0.9.4's jar is recorded for the client work (below) | the fix touches the renderer's frame hook and can only be judged in a game window, which this package may not open |
| D229 | (R4 integration) The lattice frame begins right before `LevelRenderer.addMainPass` (with the camera's view rotation, vanilla's terrain matrix), not at the head of `prepareChunkRenders`; the lattice draw in vanilla's solid and translucent passes binds `Sampler0` (block atlas with vanilla's chunk-layer sampler) and `Sampler2` (lightmap) itself | Sodium 0.9.4 replaces the `prepareChunkRenders` call and its terrain draw leaves other bindings on the pass: with Sodium the lattice terrain was not drawn, then drawn black. Golden with Sodium after the fix: lattices −3, −1, 1, 3 match (0.31–0.47 %); only the pool region differs (Sodium shades the world's water with its own fluid renderer, lattice water uses vanilla's). Without Sodium the bindings are the ones vanilla just set (golden unchanged) |
| D230 | (R4 Gulliver) Gulliver ships `gulliver.api.ScaleFrame` as the P3 contract wrote it; one provider, last call wins, `setProvider(null)` removes it. | Gulliver Blocks' `GulliverFrames` installs by reflection and needs exactly these names. |
| D231 | (R4 Gulliver) Gulliver Blocks' provider answers `2^k` for a body whose size is Gulliver's, and `2^k * external / size` for a body Gulliver Blocks sized itself (self-test sizes, matter): Gulliver's residual is then always `Bodies.size / 2^k`. | With Gulliver loaded, a self-test pig of test size 2^k has Gulliver size 1; answering 2^k made Gulliver move it at residual 2^-k inside its frame. |
| D232 | (R4 Gulliver) In Gulliver the residual size is read only while a provider is installed; without one each kinematic helper returns the entity's own value. | Without Gulliver Blocks, Gulliver must behave exactly as 1.6.0. |
| D233 | (R4 Gulliver) No attribute rewriting: Gulliver has no size-proportional kinematic attribute modifiers, all its kinematic size rules are computed at call time. | Least invasive correct way; nothing to recompute on frame entry and exit. |
| D234 | (R4 Gulliver) The classification above. Rule of thumb: a velocity, speed, height or distance Gulliver feeds into the body's own movement inside its tick is kinematic; what a body is, takes, deals or may do is a body rule. | Contract rules 1 and 2. |
| D235 | (R4 Gulliver) Brackets used by movement code ("tiny" climbs soft walls, updraft lifts tinies, soul sand and snow wading) follow the residual size: a 1/8 body in its 1/8 frame is a size-1 body among size-1 blocks there and doesn't climb them. State flags set outside the movement code (gliding, rafting, sticky) keep the real size; the velocities they apply are residual. | Bit-identity with a size-1 body in the frame (7.4); the flags are the body's state. |
| D236 | (R4 Gulliver) Fall damage in Gulliver measures its threshold against the real size's step height (`Kinematics.realStepHeight`), whatever frame is active. | The threshold is a body rule; `maxUpStep()` itself is kinematic now. |
| D237 | (R4 Gulliver) Lung size stays a body rule: a Gulliver tiny has `300 x size` air, so `SelfTestGulliver` doesn't compare air supplies of the pair. | Contract rule 2 (breath); the difference is Gulliver's, not the frame's. |
| D238 | (R4 Gulliver) The Gulliver jar is an optional dev-runtime dependency of the two 26.3 builds (`-PgulliverJar=/abs/path.jar`; `GB_SELFTEST_GULLIVER_JAR` for `scripts/selftest.sh`), off by default. No compile dependency: Gulliver Blocks keeps talking to Gulliver by reflection. | Normal builds and self-tests are unchanged; Gulliver stays optional. |
| D239 | (R4 Gulliver) `SelfTestGulliver` (index 13) runs only when Gulliver is loaded and adds no checks otherwise. | The default self-test stays 800 + 58. |
| D240 | (play-test 1) Players resized by Gulliver are not framed (`ScaleFrame.select`) until the client predicts frames; mobs, non-living bodies and test-sized self-test players still are | the owner's first play-test with the ScaleFrame API: the server framed a 1/8 and an 8x player, the client didn't, so client and server disagreed about every step (jitter, getting stuck, "standing on air" in the server log, no swimming in scaled water). Unframed players move by Gulliver's full-size rules and collide through the scale-aware world queries on both sides, as before the API |
| D241 | (owner, 2026-12-08) The survival goal is a **"start tiny" experience**: a player spawns as a 1/8 Lilliputian in a world of giants (grass a jungle, a zombie a boss, a puddle a lake), chips resources off giant blocks, crafts tools and armor that fit, smelts in a 1/8 furnace, builds a tiny base, farms and redstone, and progresses by growing (Gulliver) or by mastering tiny life. Every round from 5 on serves this goal: first the client must feel right at 1/8 (collision, targeting, mining, drops, held items, swimming), then the game parts (a tiny spawn, the first hour from punching giant wood to 1/8 tools, how growing fits in) | the owner confirmed this direction after play-test 1; the lattice model already runs every scale as real vanilla, so a tiny furnace, farm or machine just works, and chipping, same-scale crafting and the handling-ratio laws (Appendix C) are built on the server |
| D242 | (R5 client) Markers present their shapes on the client too: `Seams.ShapeSource` (set by `client/ClientSeams`) computes a split cell's union of children and a cover's slice of its owner from the client's world and client lattice levels with the server's own geometry (`Seams.addChild`, `Seams.slice`); split shapes are cached per cell and dropped on every client lattice block change. The client pick ignores vanilla's hit on a marker (the content is picked in its own level) | play-test 1's jitter: `Seams.site` answered only for server levels, so every marker had an empty collision/outline/support shape on the client; the client walked into content the server collides with and was teleported back ("moved wrongly"). The player scenario reproduces it (52–60 corrections in three stations without the client shapes) and shows 0 with them, on both loaders. A cover would otherwise win the pick's tie against the big block it slices |
| D243 | **(removed with chipping and the Chisel, D271)** (R5 client) A chip cracks the piece it takes: the crack is sent for the piece's cell in its lattice level, the client draws a crack on an air or cover cell with its owner's model at the cell's size; lattice cracks also reach players within 32 blocks of the spot | a tiny chipping one 1/8 piece saw the whole giant block crack; the piece's lattice chunk is usually one the client was never sent |
| D244 | (R5 client) With Gulliver installed, Lilliput's mining ratio law (9.2) replaces Gulliver's "speed × size": `MixinPlayerDestroySpeed` runs first on Fabric (priority 900, the first value set ends the method), and on NeoForge a BreakSpeed listener at `LOWEST` divides Gulliver's factor out before the law applies | for bare hands both are the same factor, so exactly one may apply; NeoForge applied both (a 1/8 player chipped 8× and mined world blocks 64× slower than vanilla: 123 ticks for a 1/8 dirt piece vs 16 on Fabric), Fabric applied whichever mixin ran first. The law also knows item and block scales |
| D245 | (R5 client) Sweeping (9.2) starts below the handling window: a body sweeps blocks finer than 1/16 of its size (`k ≤ k_e − 5`, `Aim.SWEEP_GAP`); within the window blocks are mined one by one at the ratio law's speed | the owner's play-test reports 2 and 4 ("whole-block outline", "disappears instantly") were the old rule (`k ≤ k_e − 3`): a normal player mining one 1/8 block swept the whole world cell. Items are usable down to 1/16 of the body (10.2), and a builder at normal size needs single 1/8 blocks; giants still sweep (an 8× giant sweeps 1/4 and finer content, a 4× body 1/8) |
| D246 | (R5 design) Starting tiny is Gulliver's starter picker (Tiny 1/8 by default); Lilliput adds no start screen and no kit; spawn is vanilla's (24.1) | the picker already exists and is the one place a player chooses a size; the first minutes should be vanilla's at 1/8 |
| D247 | (R5 design) A body that takes a block whole, kills a mob or harvests from a mob whose scale is above its handling window (q > 4) gets the results at its own scale, count unchanged (24.2) | otherwise a tiny can't carry the seeds of grass it cut or the meat of a cow it killed (r = 8 can't be held); volume conversion (512 per step) would flood a tiny; the Press stays the way to convert matter |
| D248 | (R5 design) Growing is Gulliver's; Lilliput's laws make each growth step a re-tooling (frames follow, tools keep working within the window, armor must be remade or pressed) (24.3) | the owner's "progress by growing", with nothing new to learn |
| D249 | (R5 design) The start-tiny game is checked by a client scenario that plays the first hour at 1/8 against the same at size 1 (24.4) | play-test 1 showed that only a player-driven scenario finds what players find |
| D250 | (R5 frames) The client frames the local player with the server's `ScaleFrame` code: the level swap goes to the `ClientLatticeLevel` of the player's lattice and tile (`FrameSpace`), the active body is tracked per thread. Only the local player is framed on the client. | Sharing the code is the only way both sides convert the same fields with the same rounding (D41). Remote bodies are not simulated by the client. Singleplayer runs both sides in one JVM, so the "current body" can't be one static. |
| D251 | (R5 frames) Missing client data never blocks or unframes: a lattice without any client chunk gets an empty client level, and the view answers from what the client holds (world chunks, lattice chunks that have come). Nothing is held back beyond vanilla's own "wait until the level is loaded". Reads past a tile edge resolve to the owning tile. | The server sends lattice chunks only where data is stored, so "no chunk" normally means "nothing but the view there", which the client can compute. A lattice chunk still in transit is the same case as a vanilla block update in transit: the server's check corrects it. Holding the player would feel worse than vanilla. Falling back to unframed movement on one side only is exactly the D240 bug. |
| D252 | (R5 frames) Handshake `frame_hello` / `frame_rules` with a rules version (`FrameHandshake.VERSION`, 1). Server frames a Gulliver player only for a client that said Hello with the same version; client frames only after Rules with the same version. | A client without the prediction (older build, channel missing) must keep the D240 behaviour instead of rubber-banding. The version is bumped whenever selection, regions or the view change, so mixed builds fall back to unframed on both sides. |
| D253 | (R5 frames) Frame selection clamps to the world's enabled lattices (the server's, sent in Rules), not to the local config: `select` rounds log2(size) itself instead of `Bodies.latticeFor`. | In multiplayer the client's own config file may differ from the server's; both sides must pick the same k. On the server the result is unchanged. |
| D254 | (R5 frames) A real player is never framed in a paged lattice: its frame lattice is clamped to the finest enabled lattice that fits one level in the dimension (`ScaleFrame.playerMinLattice`: -3 in the Overworld); the rest of its size is Gulliver's residual. Test-size bodies and mobs are unaffected. | The client has no page levels (`LatticeKey` has no page) and the default range is -3..3. A 1/16 player then moves as a residual-1/2 body in the 1/8 frame on both sides, instead of framed on one side only. |
| D255 | (R5 frames) Surface properties through markers (D45) are answered on the client from client data (`Surfaces.client`). | The client computes the player's trajectory; without it a tiny player didn't slide on ice or slow down on soul sand, framed or not. |
| D256 | (R5 frames) The whole `LocalPlayer.aiStep` runs in the frame (the `LivingEntity` regions nest inside). | Its client-only part holds absolute numbers too: push out of blocks (0.1), sinking with sneak (0.04), flying up/down, crouch and sprint checks against blocks. The server has no counterpart (it doesn't simulate the player), so nothing can disagree. |
| D257 | (R5 frames) For the body framed in a level, `EntityFluidInteraction.hasFluidAndLoaded` is true: the fluid scan always runs and reads the view. Both sides. | See "Fluids in the view". Without it "normal water is an ocean to a tiny" was false on both sides. |
| D258 | (R5 frames) A real player in a coarse frame (k > 0) is charged its fall at the frame distance; small players (and every mob and test body) keep the world distance of D47. | Found by the client check: an 8x player died of its own jumps ("hit the ground too hard" after three hops), because 1.25 frame blocks are 10 world blocks and the deferred fall was charged at 10. A jump must never hurt. For tinies the world distance is the kinder one and stays (a 1/8 player falling 8 of its blocks falls 1 world block). Mobs are left alone because P3's and R4 Gulliver's self-tests pin their rule (the 2x faller takes vanilla's damage for 6 world blocks); whether giants should be fragile at all is the owner's taste, see "Open". |
| D259 | (R5 frames) Camera: the water overlay and underwater vision follow the frame (they read the player's eyes-in-fluid flag, set in the framed base tick). Fog and the camera's own fluid test still read the world level at the camera. | The first falls out; the second needs the camera's block read mapped into the frame level (left open). |
| D260 | (R5 items) Item draw size is one factor per `ItemStackRenderState`, set in `ItemModelResolver.updateForTopItem` from (stack scale, context, owner) and applied at `submit` about vanilla's anchor; GUI 1; bodies `item/body`; drops scaled as a whole in `ItemEntityRenderer` (model, hover, bob, copies, shadow); everything else 2^k | one injection point sees every item fill with its owner (held, dropped, framed, displayed, worn), so mobs, armor stands, offhands, item frames and display entities need no code of their own; scaling the drop as a whole keeps the bob and hover in proportion to the item entity's box (D110) |
| D261 | (R5 items) Gulliver's classic held-item factor is divided back out (first person at fill time, third person per arm from the render state), read by reflection | held items must be at their true size (10.1), Gulliver's factor assumes normal items and would double-scale; Gulliver has no item-scale hook yet (16.1's `gulliver.api.ItemScale` isn't built), and Gulliver Blocks must not change Gulliver's config |
| D262 | (R5 items) Badge: lower-left, count row, aqua for finer / gold for coarser, full-size glyph for ½ ¼ ⅛ 2 4 8, half size for 1/16 1/32 16 32; client switch `scaleBadges` (default on) | colour separates "8" (badge) from "8" (count) and ⅛ from 8; the experimental marks are 2–4 glyphs and would collide with a count at full size |
| D263 | (R5 items) A scaled bundle's tooltip shows its contents stamped with the bundle's scale (display copy, selected item kept) | contents carry no scale (D29); the player must see what scale they are |
| D264 | (R5 items) Play-test 1 report 3 is the missing scale, not a texture fault; no item, model or light change | the reproduction drops the right stamped item with its own model in full light; the only difference from the expected look was its size (D260 fixes it) |
| D265 | (R5 items) `scripts/itemcheck.sh` / `-Pitemcheck` / `client/ItemCheck`: an unattended client check of item drawing with pass/fail numbers and pictures, Gulliver on the classpath by default | the golden harness photographs blocks only; held and dropped items need a player, a hotbar and a resized body, and the numbers (applied scales, picture heights, an identical hand) make it decide by itself |
| D270 | (owner, play-test 2) Players resized by Gulliver move by Gulliver's own movement rules by default (tiny and giant speed, jumps, falls, climbing, gliding); config `framePlayers` (off) gives the exact frame of R5 frames (vanilla physics at the player's scale). Mobs and things stay framed. Collision with scaled blocks is exact either way (D242) | the owner played R5 frames and found movement "really weird": inside a frame Gulliver's rules see a residual size of 1, so the tiny/giant movement character Gulliver is played for was gone (and a framed tiny falls with 1/8 gravity). Unframed, the player scenario measured zero corrections too (D242). Cost: a tiny in a 1/8 pond is in the world cells' aggregate water, not swimming in it exactly |
| D271 | (owner, play-test 2) No carving: the Chisel items and chipping are removed. A body takes every block within or above its handling window whole (ratio-law speed) and carries a 1/8 item away when the drop is too big (D247); content finer than 1/16 of it is swept (D245) | the owner: "as soon as you break a normal size block as tiny, it turns that block into a bunch of tiny versions of that block. seems a bit weird ... take chisels and stuff out of this mod" |
| D272 | (play-test 2) Lattice blocks sound and show like vanilla when mined and broken: the hit sound and a crack particle every 4 ticks of held mining (client, like vanilla's `continueDestroyBlock`), the break burst at the block's size (`ClientLatticeLevel.addDestroyBlockEffect`); lattice sounds are as loud and high as the block's size relative to the listener's (Gulliver) size | the owner: no sound when mining and breaking, no particles. Lilliput intercepts vanilla's client mining for lattice blocks, so vanilla's effects never ran; the break sound came at block-scale volume (1/8 for a 1/8 block); break particles were never built |
| D273 | (play-test 2) A scaled bucket or lily pad isn't predicted on the client: the server uses it in its own lattice (matter/ItemUse), the client sends the packet and swings | the owner: scaled water appeared normal-sized for a split second (vanilla's client prediction placed a normal water block) |
| D274 | (R5 fluid frames) A small Gulliver player that keeps its own movement (D270) runs `Entity.updateFluidInteraction`, and nothing else, in the Scale Frame of its size ("fluid frame"). The frame restores every world value it converted and brings back only what the update changes. | The fluid state has to come from the exact fine fluid (the owner can't swim in a tiny pond), the movement has to stay Gulliver's (D270). The update is the one place 26.3 measures fluids for a body; a full `enter`/`exit` there would also rewrite the supporting block and move the body through `setPos` in the middle of the base tick. |
| D275 | (R5 fluid frames) Fluid frames are for bodies smaller than 1 only. Giants read the world's fluids. | The world already shows a giant exact fluid: finer fluid *is* the world's (or finer still), and coarser fluid (8x water) is presented to the world in exact slices (`Seams.sliceProps`). Only fluid finer than the level a body reads in is an aggregate. A coarse frame would give a giant an aggregate of the world's water, which is less exact, and the coarse view's cost (D251) every tick. |
| D276 | (R5 fluid frames) The measured heights are converted to world units in the trackers when the fluid frame ends, not where they are read. | NeoForge reads heights through its own FluidType getters, which a hook on `getFluidHeight(TagKey)` (the full frames' way) doesn't see; the trackers are what every getter of both loaders reads. Wrong units only show at thresholds that aren't 0 (a 1/2 player's 0.4 jump threshold), so it would have passed the 1/8 tests. |
| D277 | (R5 fluid frames) Rules carries the mode (full or fluid); handshake version 2. The server answers a Hello only when the versions match, and frames (either way) only then; a version-1 Rules still parses (mode full) and is ignored by its version. Fluid frames are always on when framePlayers is off; there is no option of their own. | Gate as D252: a side that frames fluids alone would disagree with the other about being in water every tick. An older client couldn't parse the longer Rules, so it gets none and stays as under D240/D270 on both sides. No option: there is no play style in which a tiny should not be able to swim in tiny water. |
| D278 | (R5 fluid frames) Fluid frames don't need Gulliver's ScaleFrame API (`GulliverFrames.installed()` isn't asked). | No rule of Gulliver's runs inside `updateFluidInteraction`; the body's box and dimensions are written as fields. With an older Gulliver a tiny still swims. (Run only with the 1.6.0+scaleframe build.) |
| D279 | (R5 fluid frames) Everything after the measurement stays in world units and Gulliver's: jumping in liquid (+0.04 a tick), travel in water, the hop out at an edge, swim speed, and `Player.travel`'s sprint-swim surface test. | D270. The visible consequence: at the surface a tiny bobs higher than a vanilla player does relative to its size (pond station: up to y 100.627 over a surface at 100.486), in the pond exactly as it already did in normal water (station "swim up in normal water": 102.30). Whether tiny swimming should feel gentler is Gulliver's movement rule, not this mod's. |
| D280 | (play-test 3) A lattice container's openers are looked for in the world around its world position (`ContainerOpenersCounter.getEntitiesWithContainerOpen`) | vanilla's 5-tick recheck searched the lattice level, which never holds players: a scaled chest's lid closed while its menu was open and stayed open after (owner) |
| D281 | (play-test 3) The client never attacks a marker (no vanilla mining or creative prediction on a split or cover block) | the owner saw a "redstone" breaking effect at close range: a marker broken on the client |
| D282 | (play-test 3) A scaled item used on a block of the world isn't predicted with vanilla's normal-size result; the client swings and plays a block item's place sound at its size; lattice placements play the place sound on the placer's client too | vanilla's prediction refused a normal-size block overlapping a tiny player (no swing, no sound) or flashed a normal block; the server excludes the placer from the place sound (owner: "the first scaled block in an area has no placing animation or sound") |
| D283 | (owner, play-test 3) The Lattice Wand brings a block to the user's own size with a plain use (one step smaller when it already is), sneak + use grows one step | "the lattice wand should automatically adjust to your player size" |
| D284 | (owner, play-test 4) The Lattice Wand is always its holder's size: drawn at the holder's size and counted as r = 1 by the item laws; its recipe is one dirt | the owner meant the held wand (not the blocks it moves) should scale with the player; a normal-size wand was huge and out of a tiny's handling window |
| D285 | (owner, play-test 4) Held items are drawn by Gulliver's square-root law on the handling ratio: sqrt(item size / body size), first person within 0.35..2.83 (replaces D260's linear law for held items; drops stay at their true size) | "items in your hand aren't scaled like they were in Gulliver alone": for a normal item this is exactly Gulliver's classic look, and an item of the body's own size looks normal |
| D286 | (play-test 4) The climbable check (ladders, vines, scaffolding) looks through split markers at the body's feet down to its own lattice | unframed players (D270) stand in world cells; "scaled ladders don't work" |
| D287 | (play-test 4) Client lattice levels run vanilla's random block animations around the camera; particles of lattice blocks are drawn at the lattice's scale | furnace crackle, flames, smoke, torch flames were missing on scaled blocks |
| D288 | (play-test 4) Server lattice sounds are sent to each listener relative to its size (volume x r, pitch x r^-1/2, r = 2^k / listener size) | "scaled chests don't make the proper sound": a tiny heard its own-size blocks at 1/8 volume, high-pitched |
| D290 | (R5 hands timing) A block change in a lattice chunk that an in-range viewer lacks makes that viewer's range evaluation run in the same tick | "the first scaled block appears with a delay": the tracker looked for new chunks only every 10 ticks; 7 to 2 ticks |
| D291 | (R5 hands timing) The pick ignores a hit on a marker of a lattice level, as on a world marker (D242) | a 1/8 block and the 1/2 and 1/4 split markers around it were hit at the same point and rounding decided: up-close clicks missed (5 of 7 opened), mining reset while moving (owner, play-tests 3 and 4) |
| D292 | (R5 hands timing) A scaled item entity's gravity on the client is vanilla's x 2^k | the client moves items itself; a 1/8 drop popped at its own speed fell at once instead of rising like a vanilla drop |
| D293 | (R5 hands timing) An entity added while a player is framed is paired with that player at the end of the tracker's tick | the framed breaker's lattice position kept vanilla's first pairing from seeing it: drops showed 5 to 9 ticks late |
| D300 | **(replaced by D303)** (owner, play-test 4) The Lattice Wand has four tiers with charges (25.1) | "charges and upgrades": cheap start (one dirt), progress with the survival tool tiers, never destroyed |
| D301 | (owner, play-test 4) A body holds items up to max(normal, its own size); Gulliver's "bigger item" rules (paper glider) read the item's scale (25.2) | tinies holding normal items is Gulliver's game; 2x+ items in a tiny hand looked broken; paper glides when bigger than you |
| D302 | (owner, play-test 4) The Gulliver Press gets its own model and stamping animation (25.3) | the owner asked for a proper look |
| D303 | (owner, play-test 4) One Lattice Wand: a builder's wand (load blocks as volume, place them at the dial's size) and Gulliver resizing of yourself and mobs with charges that grow with the bond to its player (25.1); replaces the tiers (D300) and resizing placed blocks (D126, D283) | the owner's idea after the tier proposal: placing at any size from loaded material is the survival-friendly use, conserving volume like the Press; one wand that grows with you instead of crafted tiers |
| D304 | (owner, play-test 4) The wand's own look: nested-cube lattice tip showing the loaded block and the dial, measuring-rod shaft, bond band (25.1) | the owner asked for a better look; it shows what the wand holds and does |
| D305 | (owner, play-test 5) A creature Gulliver carries, or a body carrying one, isn't framed | Gulliver finds carrier and carried in the body's own level; inside a frame that is the lattice level and the carry broke on the next tick; Gulliver places the carried creature every tick, so it needs no frame |
| D306 | (owner, play-test 5) The wand: its own data changes never re-equip it or reset breaking (loader item hooks); the charge bar shows only while recharging; sneak + use resizes the holder straight to the dial's size wherever it looks, 4 charges per step (2 for a mob), as far as the charges reach, from Gulliver's destination size | the per-second bond update bobbed the hand and made blocks unbreakable with the wand; the owner expected one use to reach the dial |
| D307 | (owner, play-test 5) Carried drops (D247) follow D301: a body smaller than normal keeps items up to normal and gets bigger ones as normal ones; normal and bigger bodies keep 10.2 | "a tiny breaking a normal dirt got a 1/8 dirt, wtf": with Gulliver alone it is a normal dirt |
| D308 | (owner, play-test 4/5) Paper glides only while it is bigger than its holder: Gulliver reads each stack's size through `gulliver.api.ItemScale` (Gulliver 157e76c), which Lilliput Unbound provides | the owner's rule; Gulliver alone is unchanged (every item size 1) |
| D309 | (owner, play-test 5) The Press's own look, built as block states (no block-entity renderer): arch, ram stamping down for 4 ticks per conversion, mode lamp lit while powered (25.3) | the owner asked to keep it quick and cheap; a state swap gives the stamp without a renderer |
| D310–D364 | Play-test 6 round (2026-12-11, `docs/status/PLAYTEST-6.md`, `R6-*.md`): owner decisions on holding (8x) and armor, then items, effects, redstone, entities, projectiles, block families and the wand's new look | owner play-test 6 and the audit |
| D310 | One holding law for every size: a body holds, uses and carries items up to 8x its own size; between its size and 8x an item works at ratio 1, smaller items keep their ratio (use from 1/16), bigger ones can't be held. Replaces D301's "up to normal" and 10.2/12.1's r ≤ 4 window; D52's two-handed rule, the x0.7 slowness and the eating-time clamp go (no held item has r > 1) | owner, play-test 6: "a 1/8 player can hold size 1 items/blocks, nothing more than that; take that as a general rule for everything" |
| D311 | An item more than 8x its holder is inert: no use, useOn, placing (world and lattice), eating/drinking, shield, draw or throw, bucket (also on a cauldron), entity interaction, totem, weapon item (fist attack and cooldown), tool power (hand mining speed and drops), not drawn | owner: "an item bigger than that is inert"; one `canHold` answers every hook |
| D312 | Gulliver asks the same law through `gulliver.api.ItemScale.Holding` (installed reflectively; skipped when Gulliver lacks it); every provider proxy answers Object's methods and never null for a primitive | Gulliver's passive tiny tools (paper, raft, umbrella, ropes) ignored D301; a null Boolean would crash Gulliver |
| D313 | Armor and gliders fit only the body's own lattice by the plain ratio (no ratio-1 exception); saddles, horse and wolf armor keep within one lattice, also by the plain ratio; equipping by use checks the fit | owner: "armor only at your own size"; D301's effective ratio let a 1/8 player wear normal armor, defeating crafted 1/8 armor (24, D241) |
| D314 | With a too-big item a block is used as with an empty hand (`TRY_WITH_EMPTY_HAND`) and an entity interaction passes (the other hand gets its turn) | inert must not mean "can't open a door while holding it"; one hook on `BlockStateBase.useItemOn` covers vanilla's and the lattice path |
| D315 | Feedback: a red shade and red badge on the slot, a tooltip line, rate-limited action-bar lines (selected/tried, pickup every 3 s, menu take every 1 s, dropped, doesn't fit) | owner: a visible cue instead of a silently invisible item; no spam on contact |
| D316 | A too-big item can't be carried: no pickup (players, mobs), no taking it out of any menu slot (one choke point: `doClick`'s `Slot.mayPickup`; own inventory slots free), and every player tick what can't be carried falls at its feet (armor that doesn't fit first, dropped too if too big) | owner addition: "can't be carried at all, not only not held"; a per-tick scan also catches /give and menu leftovers |
| D317 | Creative and spectator players are exempt from D316: the item stays carried, inert as before | owner addition |
| D318 | Carried drops (D247, D307) come out at the biggest lattice the body holds when they are more than 8x its size, count unchanged | D307's "bigger ones as normal ones" generalised by D310 |
| D319 | The Lattice Wand stays its holder's size under the law (always held, ratio 1) | D284 |
| D320 | A block-entity container's range check (`Container.stillValidBlockEntity`) is evaluated in the player's frame units for blocks of lattice levels, by an injection into the interface's static method (not per caller), so modded containers that use the helper work too. | ender chests, crafters, lecterns, chiseled bookshelves and shelves all go through it, and per-class hooks would miss mods. |
| D321 | The editor of a lattice sign is opened by a Lilliput payload on the client lattice level's sign, and the server remembers which lattice sign each player edits; the client's vanilla text update is routed by that memory. The sign's editor is looked up in the lattice's world on both sides. | vanilla's two packets carry a bare position the client and server resolve in the world; a remembered session is exact and keeps vanilla's own `updateSignText` checks (editor id, wax). |
| D322 | Lattice levels send block-entity-only updates through `LatticeChunkTracker` like block changes. | vanilla sends them via the chunk holder, which never has lattice viewers. |
| D323 | A left click on a lattice block runs vanilla's on-hit enchantments and `BlockState.attack` in the block's lattice with the player framed (server), and `attack` on the client lattice level (client), before the mining progress, as `ServerPlayerGameMode`/`MultiPlayerGameMode` do. Creative skips it, as vanilla. |  |
| D324 | While a player's action runs that its client does not predict (an item used on a lattice block, scaled buckets), "except the actor" in vanilla's effect calls includes the actor. | the client of a lattice item use predicts nothing (D282, D273), so the server is the only source and the user hears it exactly once. Predicted block uses keep vanilla's exclusion. |
| D325 | Particles a lattice level sends go to the world's players by a payload carrying vanilla's particle packet at world units plus the lattice, drawn at 2^k size; range 32 (512 forced) world blocks times max(1, 2^k). |  |
| D326 | Vanilla's positional broadcasts see a framed player in its frame's world at its world position; lattice dimensions have no listeners of their own. Fast path: vanilla runs untouched when nothing is framed. Lattice levels forward entity sounds and global level events themselves. |  |
| D327 | Sounds that vanilla plays after a lattice level exported the entity they belong to play at the block (TNT fuse); a lattice jukebox's song plays at the mapped position with D288's volume and pitch. |  |
| D328 | Game events cross both ways at full vanilla radius: lattice → world at the mapped position (immediately, or after the frame for a framed body's own), world → every lattice level holding the position, in lattice units, never back into the lattice an event came from. |  |
| D329 | A body on scaled content steps, sprints and lands with the sound and particles of the real block behind the marker (`Surfaces.surface`); a spawner's poof of a lattice-made mob shows on its world copy. |  |
| D330 | Power through a block of another scale reaches what is behind it the way vanilla does at one scale: a source tells the neighbours of the block it powers (`updateNeighborsAt`); where that block is a marker, the real block it stands for has its own neighbours told, in its own lattice. A cover's owner tells all six of its neighbours (as a powered block does); markers' structural updates (a marker block as the source, the octree's own write of that cell) are not forwarded | one general rule at the point every source already uses (lever, button, torch, repeater, comparator, observer, dust, plates, rails, modded sources) instead of per-block code; the signal values themselves were already right (`Seams.signal`), only the notification was missing. Excluding structural updates keeps cover/aggregate rewrites (64 covers per face) from fanning out into the world |
| D331 | A split cell as the powered block: the redstone conductors on the face touching the source tell their neighbours. The face is the diode's side where vanilla names it (`updateNeighborsAtExceptFromFacing`), else every side holding a signal source; with none (a source just removed) the sides holding air or a block of the source's kind; failing that all six. Non-conductors on the face were already told directly (the split cell's own `neighborChanged`) | only conductors relay power, and only those touching the source are powered by it; the removal fallback keeps "turns off" working (a broken lever darkens the 1/8 lamp one layer deeper) at the price of possibly telling an air face too |
| D332 | Dust connects to a marker only where the touching face offers a connection: a block there whose own `shouldRedstoneWireConnectTo` says yes for that direction (lever, torch, repeater along its axis, observer's back, comparator, redstone block...), or dust lying on the same floor (the bottom layer of the cell: dust is a floor layer, so 1/8 dust up a wall of 1/8 blocks doesn't touch normal dust). No step-up/step-down connections across scales (vanilla asks those without a direction) | "each lattice sees its neighbours as what they physically are" (6): a normal stone offers nothing to 1/8 dust; the same per-block rules as at one scale decide, so shapes and power agree |
| D333 | Dust feeds dust across a seam, both ways; the receiving dust takes the touching dust's power minus 1, exactly as from a dust neighbour of its own lattice (the strongest across the face counts) | objective grounds: power levels are scale-free (6.4: a normal redstone block gives 1/8 dust 15 and vice versa), and decay is distance in the receiving dust's own blocks, which vanilla charges locally (a dust is its strongest neighbour minus 1). Charging that one step keeps each lattice's range (15 of its own blocks) and makes every path through a seam strictly decreasing, so a loop through a seam drains when its source goes (checked). No decay at the seam would keep such loops lit forever; a fractional step (1/8 of a level) can't be represented in integer power |
| D334 | Markers have no analog output of their own. A comparator facing a marker keeps its redstone input unless the touching face holds something with an analog output; then a cover answers its owner's analog output and a split cell the strongest cell on the face (a container's analog output, any other cell's redstone signal toward the comparator); through one conductor as vanilla (item frames there kept) | vanilla's per-state `hasAnalogOutputSignal` can't depend on position, so the marker can't say "only where a container is"; the comparator, which knows the face, asks instead. "The strongest wins" is 6.4's rule for split cells |
| D335 | A container changing tells comparators of other lattices that read it, directly or through one conductor, on both sides of the seam (a 1/8 chest and a normal comparator; a normal chest and a 1/8 comparator) | vanilla's `updateNeighbourForOutputSignal` stops at markers (neither comparators nor conductors) |
| D336 | `Seams.analog` reads the face toward the asker (vanilla's analog direction points from the container to the comparator) | it read the far half of a split cell |
| D340 | An item that makes an entity acts in its own lattice: boats and spawn eggs through their framed `use`, carts, armor stands, eggs, crystals, frames, paintings, leads through `useOn` in the item's lattice; vanilla's placement rule holds in that frame (a cart needs a rail of its scale, a 1/8 crystal 1/8 obsidian); a spawn egg on a spawner acts at the spawner's lattice | the entity is the item's matter: `min(item, block)` turned a normal cart into a 1/8 cart (matter x1/512) and a 1/8 boat into a normal boat |
| D341 | What a scaled thing leaves is matter of its home lattice: its own item, its contents (container vehicles keep items unstamped, 12.3), and a lattice-size mob's loot-table produce (instead of Gulliver's count change) | conserved matter (DESIGN 11.4, 16.2, store text); vehicle drops multiplied matter by 512 |
| D342 | A scaled hanging thing's block position is a lattice position; its box is vanilla's in lattice units x 2^k; its survival is checked in its lattice level; markers support hanging things as the blocks they stand for; a scaled end crystal explodes at 6 x 2^k | it was re-anchored to the world block and popped off within 100 ticks; Fabric's `isSolid` never held for markers |
| D343 | The client learns a scaled thing's home lattice with its pairing packets and boxes and draws it at that size; a scaled hanging thing ignores position packets on the client (it doesn't move; the add packet names its lattice block) | tags live on the server only; packets in one bundle, so no frame at the wrong size |
| D344 | Maps (and anything asking `getMapColor`) see a marker as the block it stands for | scaled builds were invisible on maps |
| D345 | A projectile is born at the scale of the item it is made from (ammo, thrown item, trident, rod, rocket) and becomes matter of that lattice (home tag) at `Projectile.spawnProjectile`, before the shot; its launch speed is vanilla's in its own frame (power x 2^k). A mob's ammo follows its weapon's ammo window, the arrow it makes up is at the weapon's scale; a mob without a weapon shoots at its body's lattice. The client learns the lattice by a payload at pairing | 10.2 "its own scale = the ammo's scale"; one rule with the export (D110) reuses the whole frame machinery (D140); `spawnProjectile` is the one call every vanilla launcher (players, dispensers, mobs) passes with the item; speed in frame units is what makes the arc exactly the vanilla arc at scale. Entity tags aren't synced |
| D346 | Effects at scale: splash reach 4 (2) and fall-off, cloud radius 3, shrink 0.5, minimum radius and height 0.5, wind burst radius, firework burst radius 5, all x 2^k; hatching and XP through the frame and export; the pearl's teleport point mapped | the landing of potions and pearls runs in the world (D140), so the distances are world units and must be scaled; everything that lands in the frame already is |
| D347 | Damage: vanilla's number for the flight in the projectile's own frame (an arrow's frame speed), times Gulliver's size rule with the projectile in the attacker's place, sqrt(projectile size / target size) within 1/8..8. With Gulliver and a living shooter, Gulliver applies sqrt(shooter / target) and Lilliput the correction sqrt(projectile / shooter). Not for explosions (their power carries the size, 8.5) except a firework's burst. Replaces D140's damage by world speed | 8.4 ("vanilla x Gulliver's size rules for the arrow's size"); P3's open note: by world speed and then Gulliver's shooter rule a 1/8 arrow was scaled twice (1/8 x 1/sqrt 8). A projectile without a scale keeps Gulliver's rule unchanged |
| D348 | Fishing: the hook is born at the rod's scale, flies and bobs framed (not while stuck in a creature), its line is 32 blocks in its units, its catch is at its scale (items stamped, XP by volume), the pull on a hooked creature stays vanilla's (proportional to the distance, so it is the same law at every scale) times Gulliver's angler/creature rule | the frame gives bobbing on water of any scale and bites from scaled water for free; the hooked state and the owner checks are world things |
| D349 | Llama spit at the llama's body lattice, framed. Shulker bullets and eyes of ender keep their world flight (open): a bullet steers by world block steps towards its target, an eye flies towards a stronghold position; an eye of ender is drawn at its item's scale and drops its item as it was | cheap where the flight is plain physics; the two steering flights would need their targets mapped into the frame |
| D350 | **Soil across scales.** Where vanilla asks *what* the block below (or beside) a block is (survival, placement, growth, fire kind, bubble columns, smoke, instruments, spawn ground), a cover reads as its owner and a split cell reads as X when its whole top face is X (else it stays the marker); "what stands above" (farmland kept by crops) reads a split cell's bottom face, the first block that answers yes. Only identity questions are redirected, at their call sites; shapes stay the slices' and aggregates'. Neighbours across a seam are what they physically are at the asker's scale: 1/8 sugar cane needs water beside its own 1/8 soil cell (the edge of the normal sand by the normal water), a 1/8 cactus breaks next to a normal stone. Coarse → fine shape updates are forwarded to the face cells of a split cell (6.3). | DESIGN 13 promised "a 1/8 wheat grows on the top slice of a normal farmland"; the start-tiny farming loop (24.2 item 3) needs it. Answering the owner state generally (every `getBlockState` of a cover) would break support shapes (a slab's top slice is sturdy, the slab state at fine scale isn't); per-call-site redirects of identity reads keep both right. Water adjacency at the plant's own scale is 6's principle ("each lattice sees its neighbours as what they physically are at its own scale"). Without the shape port a 1/8 crop floats over broken soil. |
| D351 | **Spawners, trial spawners and vaults watch the world's players** at the mapped position; every range is in the block's own lattice blocks (a 1/8 spawner's 16 blocks are 2 world blocks; a 1/8 trial spawner's 14 are 1.75); vanilla's creative/spectator rules and line of sight (the world's ray) apply. Bodies a lattice made live in the world under the same UUID: a lattice level's UUID lookups fall back to its world. | The block's world is its own lattice (6.6/6.7: everything of a lattice-k block is lattice-k sized), so its reach is too; a tiny spawner waking for players 16 world blocks away would be 8x too eager. Without the UUID fallback a trial spawner forgets its mobs at once (they are in no lattice level) and runs its waves without a fight. |
| D352 | **Blocks that look for bodies see the world's bodies** at the mapped box, in their own lattice units, with a size rule: fields (beacon and conduit effects, a conduit's attack, a bell's alarm and raider glow, a spawner's mob count) reach bodies of every size (DESIGN 13: "applies to bodies of any size"); a hopper takes only item entities of exactly its own scale (12.3: a container holds items of its own scale; a normal item would silently become 1/8 inside it). Damage a lattice block deals to a world body is dealt in the body's world. | One scope around vanilla's own query keeps vanilla's logic (ranges, effects, amplifiers, timings) and only changes what the window sees. Ranges in lattice units follow from the block's scale (a 1/8 beacon of level 1 reaches 20 1/8-blocks = 2.5 world blocks). The hurt rule: vanilla passes the block's level to `hurtServer`; in a lattice that sends the hurt event and death drops into a level without players at the wrong coordinates. |
| D353 | **Dispensers act on bodies within the use window** of 12.2 (1/8 ≤ block size / body size ≤ 8). Armor, saddles and body armor a lattice dispenser puts on are matter of its lattice (stamped) and go only onto bodies they fit (D313, through vanilla's own `canEquipWithDispenser` on the stamped piece); shears shear the body in its own world (its wool is its own scale). | A 1/8 dispenser's inventory is unstamped (D29); handing the piece out as is made 1/8 armor normal. The use window is the same one a body's hands use on blocks of another scale. |
| D360 | The wand's look is its own item model type (`gulliver_blocks:lattice_wand`) drawn on the client from the wand's data: the shaft as plain JSON models chosen by the charge state, the floating block, glow and sparkle by a special renderer layer. Registered by NeoForge's event and, on Fabric, through an accessor. Replaces D304's `custom_model_data` flag and colour. | The floating block depends on the holder (the dial is relative to its size) and on the display context (static in the GUI, upright in the world), which a plain `minecraft:special` renderer doesn't see (it gets only the stack). Nothing cosmetic is written by the server any more. |
| D361 | A classic black wand with a white tip and white end cap, stick-sized, as a real 3D rod: a square 1x1-pixel rod, one long element per piece turned -45° about z, sides in four shades; vanilla handheld display transforms except first person, where the wand is raised and leaning in so its tip sits right of the crosshair at mid height. | The owner wants it 3D: straight smooth edges from every angle (the first pixel-cube staircase read as a sprite); separate elements let the tip glow; with vanilla's first-person pose the tip (and the block above it) is off the right edge of the screen. |
| D362 | The loaded block floats above the tip with its real model and textures, upright, slowly turning and bobbing; 4.5 model pixels at the holder's size, ×1.2 per power of two of the dial relative to the holder, between 2 and 8. | Shows what the wand will place and how big, relative to you; any loadable block, modded too. Picture rounds: 5 px ×1.3 up to 10 put an 8x block over a quarter of the screen; now 8x is about a fifth of the width, right of the crosshair, and every step from 1/8 to 8x is distinct. |
| D363 | In the GUI the icon is static: a shorter wand and the block as a small block icon in the top right corner (4 px, ×1.1 per step, 3.2–4.6), lit like a block icon (the floating layer is the item's first layer). | A readable hotbar icon within the slot; static, so the GUI item atlas caches it (it changes only with the block, dial or charge state). |
| D364 | States: charged, the white tip glows (emissive) with a soft glow; recharging (D306), a grey tip without glow; empty, a faint twinkling sparkle instead of a block; placing, a short pulse (the block swells, the glow flares). | The D306 states at a glance, in daylight and in the dark; the pulse is cheap (the client sees the volume go down). |
| D365–D380 | Round 7 (2026-12-11, `R7-blocks.md`, `R7-redstone.md`, `R7-entities.md`): the round-6 open items | owner: "can you do those still open?" |
| D365 | **Right-click insertion keeps scale.** A block whose use moves the held item's matter into it (jukebox, lectern, chiseled bookshelf, decorated pot, campfire, shelf, flower pot, composter, respawn anchor, cauldrons, beehive bottles, vault keys, candles on cakes) takes only items of its own lattice; any other item is refused and the block is used as with an empty hand. Tools keep acting through the item's own `useOn`. | 12.3: items only move between containers of their own scale; crossing scales is the Press's job. Without it a normal disc became a 1/8 disc inside a 1/8 jukebox. The empty-hand answer is D314's, so a refused item behaves like any item the block doesn't take (a jukebox still gives its disc back, a lectern still opens). One hook covers vanilla's path and the lattice path. |
| D366 | **What a lattice block hands back is matter of its lattice.** During a framed block use the accepted held stack is stripped for the call and stamped again if still the player's; whatever the player's inventory receives unstamped is stamped with the block's lattice; drops are stamped by the export; a lectern menu remembers the lattice it was opened in. | Block entities keep items without the component (D29): keeping the stamp inside would make hand-inserted and hopper-fed items differ (a decorated pot wouldn't stack them) and leave stamped items where the lattice defines the scale. Stamping at the inventory's entry points covers every vanilla hand-back (`ItemUtils.createFilledResult`, `addItem`, a shelf's swap) without a hook per block. |
| D367 | **A cake slice feeds by the portion law**: vanilla's food times `dose(effective ratio)` (10.3, D310). A normal body gets 1/512 of a slice from a 1/8 cake, a 1/8 body a whole slice from a 1/8 or a normal cake. | The same law as eaten items (`Portions`). A slice is always taken whole: with the effective ratio at most 1, a bite's `1/D` is at least a whole slice. |
| D368 | **Contact effects across scales by a size rule**: harm (fire, soul fire, campfires, magma, wither roses) when the block is at least 1/8 of the body; spines (cactus, sweet berry bushes) when the body is less than 4 times the block; hold (cobwebs, powder snow) when the block is at least half the body; farmland is trampled by vanilla's own test in the farmland's blocks. Markers forward `entityInside`, the cells under the sole `stepOn`/`fallOn`; once per body, block, event and tick. | R6-blocks designed spines with the /8 harm rule. Changed for an objective reason: Gulliver #41 makes a body 4 times a normal cactus prick-proof; with /8, a normal body would feel a 1/4 cactus while a 4x giant doesn't feel a normal one, the same ratio. Ratio 4 keeps both mods consistent (a 2x giant on a normal cactus and a normal body on a 1/2 cactus are both pricked). The sole-cell forward is needed because vanilla's `getOnPosLegacy` is 0.2 below the feet: under a 1/8 magma layer it is the normal floor. |
| D369 | **Placing into replaceable cells across scales, and the aiming blocks.** A finer block may take a cell of a replaceable coarser block (short grass, flowers, one snow layer; not its own block, none with fluid or a block entity), a big block may stand over replaceable world blocks; the replaced block goes without drops, as vanilla, and only for an actual placement. A lodestone compass stores the world dimension and world cell; lattice lightning rods draw lightning within 128 of their own blocks and are struck in the world cell holding them. A container vehicle takes item entities of exactly its home scale. | Vanilla's replace semantics at every scale (DESIGN 9.3). Removing replaceable owners for every vanilla write would let a 1/8 trickle of water wash away normal grass; the approval ties it to placement contexts. A lattice dimension and lattice position mean nothing to the player's client (the needle spun). The rod's range follows D351 (ranges in the block's own lattice blocks), which also keeps the POI search at vanilla's 17x17 chunks per lattice. Vehicles live in the world, where an unstamped item entity is a normal one. |
| D370 | **A diode's side inputs read the real blocks of another scale touching that side**, by vanilla's `getControlInputSignal` rules: a repeater is locked only by a diode whose output faces it (its direct signal); a comparator takes a redstone block as 15, dust as its power, any other source by its direct signal toward it. A split cell answers the strongest cell on the touching face, a cover its owner. Diodes and dust are floor layers: they count only on the same floor as the asker (the bottom layer of a split cell; a cover in the bottom layer of its owner), as D332 does for dust connections. The stronger of vanilla's answer and this one wins | One general hook at the method both repeaters and comparators use, and the same per-block rules as at one scale ("each lattice sees its neighbours as what they physically are", DESIGN 6). A repeater is 2/16 thick: a 1/8 repeater lying on a 1/8 block (layer 1 or higher) is above a normal repeater's top and doesn't touch its side, so the floor rule follows from the shapes; a redstone block or another source counts on any layer of the face, as signals do (6.4, "the strongest wins") |
| D371 | **The shape port, fine to coarse.** When a finer block changes beside a cover, the cover's owner gets vanilla's `updateShape` toward it — only where the cover is on the owner's surface toward that block, with the owner's own neighbour there (the split cell) as the neighbour state. For every block, not only redstone ones; marker neighbours (structural writes) are not forwarded; nesting with the coarse-to-fine port is bounded (2 levels each) | Completes DESIGN 6.3's port (D350 built the other direction). The end-of-tick aggregate refresh already sends exactly this update to every neighbour of a changed split cell, so forwarding it at once changes no outcome, only the timing: observers, repeater locks and dust connections react in the same tick as at one scale. An observer can't pulse twice from it: the refresh comes while its pulse is still scheduled or on. Support-shape reactions (a normal torch on a split cell losing its 1/8 support) still settle at the refresh, because the split cell's cached shape is renewed after the write's own updates |
| D372 | **A split cell tells only the face a change came from.** The source side comes from vanilla's queued `updateNeighborsAt` (which knows its source and direction), else from an experimental-redstone orientation (its front is the direction the update travels), else from the sides holding a block of the changed kind (a diode or observer telling the block in front of it directly); when none of these names a side, the whole surface is told, as before | Vanilla tells only the six blocks touching a changed block, and of a split cell only the cells on that face touch it. Telling the whole surface fired quasi-connected (BUD-powered) 1/8 pistons, droppers and dispensers on far faces, and every aggregate refresh of a neighbouring split cell did the same. Keeping the whole-surface fallback where the side is unknown never loses an update vanilla would give |
| D373 | **Power through a split cell remembers where its sources were.** The faces told (D331, no diode side named) are those holding a signal source now plus those that held one when the split cell was last told and don't now; only when nothing is remembered (a restart) the old fallback (air faces and faces holding the source's kind) applies. The memory is per level, bounded (4096 split cells) and not saved | A removed source is found on the face it was on, without telling the conductors of every air face (which BUD-fired update-sensitive 1/8 blocks beside them); and removing one of two sources on different faces now darkens what the removed one powered |
| D374 | **Experimental redstone passes power through markers** like the default evaluator: after the experimental evaluator's direct neighbour updates, each wire it changed runs D330 for the markers below it and beside it where it connects, with the face toward the wire | Its direct calls skip `updateNeighborsAt`, where D330 hooks; one TAIL hook over the evaluator's own changed-wires set reaches the same blocks. D333 (dust to dust) already applied to both evaluators |
| D375 | A living body exported from lattice k leaves with its equipment and carried inventory stamped k (unstamped stacks only, in place) | items inside a lattice carry no scale (D29); its gear is matter of that lattice like the body. A 1/8 skeleton held a normal bow and so shot normal arrows (R6 projectiles' open item) |
| D376 | The holding law (D310) holds for mobs: an item more than 8 times a mob is inert in its hands (no weapon item, attack attribute without the item's modifiers, not seen by `isHolding`, no ranged goal, a refused shot), as D311 for players | owner: "take that as a general rule for everything"; the attribute copy removes exactly the item's part (a mob's strength effect stays) |
| D377 | A leash is the lead it was made of: the leashed mob keeps the lead's lattice in a saved tag (from the leashing player's lead; else from a scaled holder when it breaks), the dropped lead carries it | a leash holds no item, so a 1/8 lead came back normal (matter x512) |
| D378 | Small scale fixes: a scaled spawn egg sees coarser water as the source block its fluid is; a scaled stand drops at its own position (vanilla's offsets in its units); a pearl's endermite is of its lattice, its damage 5 x min(1, sqrt(pearl / owner)); a scaled projectile's knockback and Punch by clamp(projectile / target, 1/8, 8); a loyal trident's pull x 2^k | each is vanilla's rule in the thing's own frame; the pearl's damage follows D347's law for smaller pearls and never exceeds vanilla for bigger ones (a tiny's falls count world distance, D47; a normal pearl's teleport is a normal-size trip) |
| D379 | Effects of a scaled source are drawn at its size: the server marks a scaled explosion's packet and a scaled splash's level events with the lattice (and the exact position), and a cloud's lattice at pairing; the client scales offsets from the effect's anchor, speeds, gravity and size of every particle the effect makes, and what those particles make in turn; block particles of an explosion run in a tracker of its size | the radius was already scaled (D142, D346), the particles weren't; one client mechanism covers vanilla's emitters (explosion seed, firework starter, sparks) without knowing each particle type |
| D380 | The client moves a vehicle its player steers in the vehicle's frame, with the server's frame code, when the vehicle has a lattice (home lattice, or a living mount's size) and the server said Rules of our version; no new handshake bit (D380 is provisional: the next number after this package's D375–D379, renumber at integration if taken) | the server already checks steered vehicles in their frames (D142); the client moved them with world physics, so every tick disagreed (the owner's boats). One frame code on both sides, as for the local player (D250) |
| D381–D399 | Round 8 (2026-12-11, `R8-redstone.md`, `R8-blocks.md`, `R8-entities.md`, `R8-effects.md`): the rounds 6–7 open items | owner: "why not do the still open ones as well?" |
| D381 | **Dust steps up and down across scales by vanilla's rules, with the step measured in the units of the dust that draws the wall.** Step up (the asker climbs the placeable block beside it, nothing conducting above the asker): dust of another scale lying on that block, touching the asker's side — a split cell above the block holding dust in its bottom layer on the face toward the asker, or a cover there in the bottom layer of a dust owner whose face it is. Step down (past a non-conducting neighbour): dust of another scale lying one of *its own* blocks below the asker's floor and climbing to it — a split cell below holding dust in its top layer on the face toward the asker, or a cover there in the top layer of a dust owner. UP/SIDE as vanilla (UP where the climbed block's side is sturdy). Conductors are the real blocks (a cover answers for its owner). Power follows vanilla's diagonal reads with one step of decay (D333) | In vanilla the lower dust draws the climb up the wall; across scales the climbing dust can only climb one of its own blocks, so normal dust steps *up* onto 1/8 dust lying on a normal block (it draws the full-block wall) and steps *down* to 1/8 dust lying 1/8 below its floor (the 1/8 dust draws the 1/8 wall); the 1/8 dust sees the same pairs from its side (it steps down to the top of the normal dust's climb, and up onto normal dust 1/8 above it). The relation is symmetric, both sides draw the same connection, and power runs both ways exactly where it is drawn. A normal dust "stepping" a full block down to 1/8 dust on the floor would leave a full-block wall nobody draws |
| D382 | **A change inside a split cell reaches the blocks beside it at once, and split shapes are dropped before the write.** Every fine write that does shape updates sends the blocks beside each split cell holding it vanilla's `updateShape` toward it (sides the cell's face touches are reached through the covers, D371); the split cell's cached shapes are dropped before `super.setBlock` instead of after | The end-of-tick aggregate refresh already sends exactly this update, so outcomes don't change, only timing: a normal observer fires for a change deep inside a split cell in the same tick as for a normal block (an observer sees any change of the block it faces, including inner ones, as at one scale: a furnace lighting, a crop growing), and a normal torch or rail on a split cell pops in the same tick its 1/8 support goes. Structural writes (`UPDATE_KNOWN_SHAPE`: splits, joins, the 1.x replay) are skipped, so a coalescing split cell doesn't drop what stands on it. An observer can't pulse twice (the refresh comes while its pulse is scheduled) |
| D383 | **A diode's or observer's front update names its side for the tick.** Vanilla's `updateNeighborsInFront` (also on removal) remembers, for a split cell in front, the side toward the teller; the split cell's next direct `neighborChanged` in that game tick takes it | The direct call carries no source, and a removed diode is gone when the update arrives (often queued behind the removal); the teller's own call knows both. Stamped with the game time and consumed once, an entry can't misdirect a later unrelated update; where none applies D372's fallbacks stay |
| D384 | **The experimental evaluator is self-tested by running it directly**, not by enabling the feature flag | The flag is part of the world's data, fixed when the world is created; turning it on for the self-test world would put every redstone part on the experimental evaluator (a different test, not this one's). Calling the evaluator's public `updatePowerStrength` on one normal dust exercises the same code path (its direct neighbour updates and D374's TAIL hook) |
| D385 | **More contact blocks across scales.** A landing is decided by the real block under the body's sole (its centre first) when that cell is a marker: slime, honey, hay, beds and any block's own `fallOn` (surface rule: any size, D45), a stalagmite tip by the spines rule (body < 4 × block), turtle eggs by a **crush rule** (body ≥ block / 2); stepping lights redstone ore and sets off sculk sensors and shriekers at any size (touch), cracks turtle eggs by the crush rule; slime slows and bounces bodies as a surface (D45, both sides); honey holds a sliding body by the hold rule; lava cauldrons harm by the harm rule. The forward tests the block's entity-inside shape. | Vanilla asks the block 0.2 below the feet, which under a 1/8 layer is the normal floor: a normal body on 1/8 slime took full fall damage and didn't bounce while D45 already gave it slime's jump factor. Surface properties (friction, speed, jump, bounce, cushion) are one family and keep D45's any-size rule, so what the client predicts (bounce) and what the server deals (damage) agree. Crush mirrors hold (a body crushes what is at most twice its size; vanilla lets chickens crack eggs, so no volume test). A stalagmite is a spike: the spines rule. A touch is a touch. The inside shape is vanilla's own test (`checkInsideBlocks`); the whole cell let a body brushing a 1/8 cauldron's rim burn. |
| D386 | **NeoForge's trample hooks run for forwarded trampling**: griefing by NeoForge's rule, `canTrample` only where an entity class overrides it, then the trample event. | Vanilla's `Entity.canTrample` measures the body in its own units (a chicken never tramples), but D368 measures it in the farmland's blocks; calling it unconditionally would undo D368 for small mobs on finer farmland. An override expresses a mod's intent (never trample) and is honoured; the event lets mods cancel as for vanilla trampling. |
| D387 | **Lightning at a lattice rod acts in the rod's lattice**: paged lattices (1/16, 1/32) are searched page by page; the bolt's fire and copper cleaning happen at the rod in its level. | A rod of a paged lattice is as much a rod as a 1/8 one. Vanilla's fire and cleaning are around the struck block; the struck block is the lattice rod, so their cells are its lattice's (D351's rule, ranges in the block's own lattice blocks). A normal fire lit in the world above a 1/8 rod would be 8 times too big. |
| D388 | **Scaled spines follow Lilliput's relative rule, also for Gulliver giants**; Gulliver's absolute prick-proof size stays for spines of the body's own level. | #41 asks the body's absolute size; for a 2x cactus and a 4x giant (ratio 2) that contradicts D368 and the reason D368 uses ratio 4 (both mods consistent). Lilliput already decided before calling the cactus, so Gulliver's check stands aside only during that call. A `@Pseudo` mixin keeps Gulliver unchanged (R7's design needed a new `gulliver.api` method and a Gulliver release). |
| D389 | **A placement ask is of the context's clicked position, else of the one neighbour presenting the asked state.** | Vanilla's two own asks both use `getClickedPos()` (the field initializer makes it the clicked cell during the constructor). The other askers (doors, beds, tall plants, skulls, scaffolding) ask a neighbour; an ambiguous neighbour is refused, the conservative answer (the block isn't placed rather than a wrong cell replaced). |
| D390 | The server cuts a steered scaled boat's move to its frame's top speed (paddle 0.04 + current 0.014 against friction max(0.9, ground), or its server speed, + 0.02; bucket 1 frame block, +0.05 a move) and sends vanilla's correction; only boats with a home lattice | vanilla never compares the path with the boat's physics (only 10 blocks a tick and collisions), so a client without D380 moved a 1/8 boat ~2.6x (on water) to 8x too far and every move passed. A top-speed cap (not an acceleration envelope) keeps P3 rest's scripted boat (0.25 a tick from rest) and every D380 client (at most 0.4 on water) untouched; cutting instead of refusing lets an old client still move at the boat's real speed |
| D391 | A sized shulker's bullet is born at its body lattice and flies framed, its target read in frame units where it steers; a scaled eye of ender flies vanilla's flight with every length x 2^k | both steering flights were world flights (D349); the bullet needs the lattice's blocks (its steps avoid blocks), the eye touches nothing, so scaling its numbers is its frame flight without a frame's costs (no lattice-level drop and export of its item) |
| D392 | The holding law for mobs covers using (startUsingItem) and a fox's and a panda's eating (picking up: D316); a skeleton re-chooses its weapon goal when its bow's verdict changes | D376 gated weapons only; "an item bigger than that is inert" (owner, D311) is about every use |
| D393 | A boat leashed with a scaled lead keeps the lead's lattice and drops it at that scale | boats are `Leashable`; D377 only hooked `Mob.setLeashData` |
| D395 | Screens of lattice command, structure, jigsaw, test and test instance blocks: the client opens them on the client lattice level's block entity (its own prediction); the server remembers per player the lattice game-master block it used (from `BlockStateBase.useWithoutItem`, because structure, test and test instance blocks open nothing on the server) and runs the screen's packets that name that position through vanilla's handler with the player framed in the block's lattice level. Using a game-master block of the world ends the session; a remembered block that is gone consumes the packet (never the world block at the lattice position's numbers). A command block's data goes as lattice block-entity data and refreshes the open screen. | as D321 for signs, vanilla's packets carry a bare position; re-running vanilla's own handler framed keeps every vanilla rule (permissions, mode switches, saving, structure load/scan, jigsaw generation) without copying it. |
| D396 | A command block of a lattice level runs its command in the world at the mapped position (command source: the world level, the mapped centre of the block, the block's facing). | DESIGN 13; a lattice dimension has no players, so `@p`/`@a` found nobody, and coordinates in lattice units meant nothing to the player. |
| D397 | The place sound of a block placed through a lattice hit (and of a scaled block on a world block) is the server's only: the placement runs as an unpredicted action (D324), the client plays nothing. | a sound the client predicted played on refused placements too (phantom sound); the server's sound is heard one round trip later, exactly once, at the placed block's size for each listener. The player scenario counts the server's place sounds. |
| D398 | (designed, not built) Pitch beyond vanilla's clamp for lattice sounds: a lattice-forwarded sound whose D288 pitch lies outside vanilla's 0.5–2.0 goes to modded clients as a Lilliput payload wrapping vanilla's sound packet (`ClientboundSoundPacket`/`ClientboundSoundEntityPacket` stream codecs, like D325's particles); the client handles it with vanilla's handler while a flag is set, and a `SoundEngine.calculatePitch` hook clamps instances started under that flag (and the client lattice level's own sounds and jukebox songs, `ClientLatticeLevel.playLocalSound/playSeededSound/jukeboxSong`) to 1/8–8 instead, remembered in a weak identity set so entity-bound and delayed sounds keep it. Everything else keeps vanilla's clamp. | a 1/8 note block heard at size 1 is pitched ×2.83 (notes 1.41–5.66) and an 8x one ×0.354 (0.18–0.71); vanilla clamps both to one octave, losing the tune. 1/8–8 keeps every note of 1/8 to 8x lattices in tune from size 1 and stays inside OpenAL Soft's pitch limit. A flag on all packets is wrong: vanilla itself asks for pitches above 2 (item pickup up to 3.4) and relies on the clamp. Connectionless self-test players keep getting the vanilla packet through `LatticeEffects.probe` (part 20 counts those), plus a separate probe for the payload. |
| D399 | (designed, not built) Brushing at scale: server, a `BrushItem` mixin. `useOn` running framed in a lattice level (ItemUse.useOn) remembers that level for the player; `onUseTick` of a player with such a session (and not framed already) runs vanilla's `onUseTick` framed in that level under `LatticeEffects.unpredicted` (the client plays nothing, so the brush sound reaches the user); `calculateHitResult` of a framed player casts in frame units (range × 2^-k × test size, as `ItemUse.reach`); `useOn` on a world block forgets the session. Then `BrushableBlockEntity.brush` advances on the lattice block, the dusted states, the completion event (3008, forwarded by the tracker) and the drop (exported at scale) are vanilla's. Client: while the crosshair is a `LatticeBlockHitResult`, `BrushItem.onUseTick` of the local player skips vanilla's world ray (which hit the marker or missed and released the use) and, every tenth tick (`i % 10 == 5`), draws the dust particles on the client lattice level at the hit (`spawnDustParticles` invoker; `ClientLatticeLevel.addParticle` maps them at size). |  |
| D400 | (owner, after round 8) Unloading the wand gives items at the size dial's size, at most the biggest size the holder can carry (8x, D310/D318), creative exempt | the dial is the size you work at, for placing and for taking blocks out alike; never hand a body what it can't carry |
| D401 | (owner) The wand's place sound is played in the placed block's lattice level with vanilla's place volume and pitch, so each listener hears it scaled for its size as a hand placement (D288) | the wand played it in the world scaled for a normal listener: a 1/8 player placing a 1/8 block heard a squeak instead of a normal place sound |
| D402 | (round 9) **A light read that meets a torn palette is repeated** (`seam/TornReads`, a redirect in `MixinLightEngineView`): up to 256 times after a full fence, then air | The self-tests' `MissingPaletteEntryException` on the light thread was vanilla's own `LightEngine.getState` reading a `ProtoChunk` while another thread wrote it: the light engine reads chunks from INITIALIZE_LIGHT's parent on, while a neighbour's FEATURES still writes one chunk out, and on the Mac's weakly ordered ARM CPU the reader can see the new palette index before the palette's size. The task died, the chunk never reached its light status, and the forcing tick waited forever. No Lilliput caller writes unfinished chunks (all section access is on full `LevelChunk`s; P5's light batches already use `getChunkNow`); forcing many chunks of normal terrain in one tick only makes the vanilla race likely. Only the cell being written reads the new index, and its write queues its own light check, so even the fallback is corrected by the next update |
| D403 | (play-test 7) **Pressure plates across scales by weight**: a plate of lattice k is pressed by a body of any scale whose box touches it and whose size is at least 0.3 × 2^k (Gulliver's tiny size, relative to the plate); markers forward `entityInside` to the plate (`Contact.Effect.PRESS`), and the plate's count (press and re-check alike, `EntityWindow.detectPlate`) is every touching body heavy enough for it, its own lattice's included (a 1/64 body is framed in the finest lattice, 1/8, and would otherwise press 1/8 plates) | Owner: "scaled pressure plates don't work properly". A plate in a lattice counted only bodies whose frame is its lattice (D145) and was never forwarded from markers, so a normal or Gulliver-sized player on a 1/8 or 2x plate never pressed it. Gulliver already says tinies under 0.3 are too light for a normal plate (`MixinPressurePlateTinyIgnore`); the same threshold relative to the plate keeps that exactly at k = 0 and lets giants press tiny plates. Detector rails, tripwires and buttons keep D145 for now |
| D404 | (play-test 7) **A mob's melee reach is measured in its own size**: both ranges of `Mob.isWithinMeleeAttackRange` (vanilla's 0.83 blocks or the weapon's attack range) are multiplied by the body's size (`Bodies.size`) | Owner: "scaled mobs have a wrong scaled attack range". Vanilla widens any mob's box by a fixed distance in blocks and neither mod scaled it (DESIGN 7.6 assumed Gulliver did), so a 1/8 zombie hit from eleven times its width and an 8x one barely past its box. Players' reach is Gulliver's (interaction range attribute) and stays so. If Gulliver later scales mob reach itself, this redirect must stand aside |
| D405 | (play-test 7) **A scaled bow draws and flies at its own scale**: Gulliver's bow, crossbow and trident draw times go by the holder's size next to the weapon (`GulliverEnvoy.sizeNextTo`, Gulliver's ItemScale API; Gulliver alone unchanged), and the client gives a projectile of lattice k vanilla's gravity times 2^k (`MixinProjectileGravityR9`), as the server's frame does | Owner: a 1/8 player's 1/8 arrow "wasn't seen" and its path "seemed so weird". The player-scenario station showed the server's arrow flying 0.26 blocks: Gulliver made a 1/8 body's draw 8x slower (full power after 160 ticks) although the bow was its own size, so 20 ticks gave 15 % power, and the frame then made that 1/8 speed. The owner's rule for the tiny tools (relative to the item, play-test 6) covers weapons. On the client the arrow then fell with world gravity, eight times too steep, below the view until the server's next position update (every 20 ticks for arrows). Bigger weapons draw slower in the same way (a normal body cranks a 2x crossbow as a 1/2 body cranks a normal one): D310's ratio 1 for items between the body and 8x governs Lilliput's item effects, the draw time is Gulliver's size-tool rule, which the owner made relative to the item |
| D406 | (play-test 7) **Arrows stuck in a body keep their own size**: the server remembers each stuck arrow's lattice in the order it stuck (`projectile/StuckArrows`, while `AbstractArrow.onHitEntity` raises vanilla's count) and tells the players who see the body (`ProjectilePayloads.Stuck`, also at pairing); the client draws the i-th stuck arrow at its size next to the body, with Gulliver's cap of 2 (#35) kept (`MixinStuckInBodyLayerR9`). Vanilla's count stays the truth (the list is padded with normal arrows or cut to it); when vanilla takes one away the newest goes, the one the client stops drawing | Owner: "are scaled arrows stuck in the player displayed as scaled arrows?" — no: vanilla syncs only a count, so a 1/8 arrow in a normal player was drawn as a normal one. Removing the newest keeps every arrow still drawn at its place and size (vanilla draws arrow i at the i-th position of a sequence seeded by the entity id). Mobs draw no stuck arrows in vanilla |
| D407 | (owner, play-test 7) **Stack sizes stay vanilla at every scale** (12.3) | The owner asked about bigger stacks for smaller items (1/2: 128) and the same 64 above size 1; vanilla caps every stack at 99 (the max stack size component, slots, menus, the network), and past 99 means replacing the inventory system other mods rely on; the owner: "if it's not possible to go above 99, ignore the stack idea" |
| D408 | (owner, play-test 7: "yes storage only") **Storage holds its own scale or smaller; machines and hoppers stay exact.** Chests (incl. trapped and copper), barrels and shulker boxes of lattice k take, through their menus, stacks of scale <= k; nothing bigger. Inside, a smaller stack keeps its stamp (a normal one in a bigger lattice an explicit 0), so a stamp present on a stack always names its real scale and an unstamped one is its block entity's own (`Boundary.in(k, ·)`, `out`, `realScale`, `menuTakes`, `isStorage`). Hoppers, droppers and pipes move only stacks whose real scale is both ends' lattice; furnaces and other machines take only their own scale. Recipes strip and re-stamp a smaller input, so a smaller item never becomes matter of the container's scale | Supersedes D29's "exactly their own scale" for storage. Own-scale stacks stay unstamped inside, so saves and every machine are unchanged; absolute stamps (not relative) keep already-stamped stacks idempotent at every `out`. Automation stays exact so that a hopper can't carry a 1/8 item into a normal furnace. Bundles keep D210 (their fullness is a fraction of the stack size); a shulker box pressed to another scale may hold items bigger than itself (open) |
| D409 | (R10 ports) **Dust asks a marker by its face on every version.** 26.3 asks `shouldRedstoneWireConnectTo(state, level, pos, direction)`, which the marker overrides (D332). Before 26.3 NeoForge asks the state's `canRedstoneConnectTo`, i.e. the block's `canConnectRedstone` (same arguments, overridden the same way); vanilla on Fabric asks a static `RedStoneWireBlock.shouldConnectTo(state, direction)` without the level, which can't see the face: `MixinWireStepR8R` redirects that one call in `getConnectingSide` (the target method's arguments give the level and the neighbour) to `LatticeMarkerBlock.wireConnects`, other blocks get vanilla's answer (`SeamRedstone.wireConnectsVanilla`, a copy of the protected static) | The same D332 behaviour on each loader through its own hook; the redirect touches only the side-connection call, the step-up/down calls with a null direction keep vanilla's answer (a marker answers false to those on every version) |
| D410 | (R10 ports) **A framed player's move packet before 26.3 runs whole in the frame.** 26.3's `handleMovePlayer` hands the position change to `handlePlayerPositionChange`, which MixinServerGamePacketListenerFrame wraps (D113). Before 26.3 that is the tail of `handleMovePlayer` itself: `MixinServerGamePacketListenerFrameLegacy` runs the packet once more inside the player's Scale Frame (a `PosRot` packet with the target and the listener's first/last good positions in frame units, converted back after) exactly when 26.3 would call the position change: values valid, the game not won, the client loaded, no teleport awaited, not riding. Chunk tracking after the frame, teleports back outside it and world-unit statistics as in 26.3 | The same numbers reach the same vanilla checks as in 26.3; what runs before the position change (validity, the awaited teleport, rotation-only updates) gives the same result in or out of the frame. A re-entry flag keeps the inner call vanilla's |
| D411 | (R10 ports) **Lattice terrain before 26.3: a pass of its own after each terrain group, the scale in the section's model-view.** 26.2 and older have neither 26.3's terrain transform UBO nor its OIT stages, and `ChunkSectionsToRender.renderGroup` opens and closes its own pass. `MixinChunkSectionsToRenderLattice` draws the group's lattice layers at the end of `renderGroup` in a new pass on the group's target with vanilla's sampler, lightmap and default uniforms; each section's `ChunkSection` UBO (which carries a model-view there) gets view rotation · sub-cell camera offset · scale(2^k) and visibility 1, written before the pass opens (26.1 maps no buffer inside one). The 26.2 `lattice_terrain.vsh` multiplies the lattice-cell position by the model-view and reads the scale back as the length of its first column for world fog distances; vanilla's fragment shader is used unchanged (it fades by ChunkVisibility, so 1). Shader files now go through the preprocessor (`//#if` in .vsh/.fsh/.glsl, the 26.3 output byte-identical) | 26.3's code stays exactly as it is; an extra pass per group per frame is cheap next to the meshes. Putting the scale in ChunkVisibility as in 26.3 would fog every lattice section, because the 26.2 fragment shader mixes fog by it; a second fragment shader would have to follow vanilla's per version. Sodium on 26.2 (which replaces vanilla's terrain drawing) is not handled yet |
| D412 | (R10 ports) **One source tree, written against 26.3; older versions by remap, version blocks and whole-file mixins.** Pure renames (classes, packages such as 26.3's `com.mojang.renderpearl.api.*` ← `com.mojang.blaze3d.*`, record accessors ← getters, `PushReaction` constants) are lines of `versions/<mc>/remap.txt`; API changes are `//#if MC >= 26.3 … //#else //$$ …` blocks with 26.3's code first and unchanged; a mixin whose target method doesn't exist before 26.3 is a whole file per side (`…Legacy`). `versions/26.1.2/remap.txt` repeats 26.2's renames and then maps 26.2's names to 26.1's (rules apply in order); what has no 26.1 name gets a small helper in `gulliverblocks.version` (`Dyed`: colour families; `Hud`), each a whole file for the old versions only. Shader files go through the preprocessor too. Each version follows its own vanilla where vanilla differs (26.2's lava stops spreading fire at a block that blocks motion, not at 26.3's tag; beds always succeed; a painting drops its item type). The static mixin checker also checks that an INVOKE/FIELD point is called in the target method's bytecode and notes listed method alternatives missing from the jar (both found 26.2 failures only a server start showed) | Keeps 26.3 the single source of truth (its preprocessed output is unchanged) while each port compiles from the same files; the checker catches at build time what otherwise takes one server start per mixin |
| D413 | (R10 ports) **NeoForge before 26.3 is told when lattice levels join the level map.** Its `MinecraftServer.tickChildren` ticks a cached array of the levels that is renewed only after `markWorldsDirty()`; 26.3 iterates the map itself. `LatticeLevels.flush` (which puts pending lattice levels into the map, between level ticks) calls it on NeoForge before 26.3 | Without it every lattice level created after the first tick never ticked (no block or fluid ticks, block entities, scheduled re-checks: 40 failing self-test checks on 26.2 NeoForge); NeoForge's own dimension code does the same after changing the map |
| D414 | (R10 ports) **Before 26.2 a lattice section is meshed against vanilla's own render region, tagged with its lattice.** 26.1's `RenderSectionRegion` constructor and `SectionCopy` are package-private, so `LatticeRenderRegion` can't subclass it there: it builds the region with vanilla's `RenderRegionCache` and tags it (`LatticeRegionAccess`); `MixinRenderSectionRegionLattice` answers a tagged region's light (composed with the world's, D38; the method is added, vanilla's region inherits it) and tints (the world's at the cell) with the same rules as the 26.2+ subclass; other regions keep vanilla's answers. Before 26.2 the frame begins at `prepareChunkRenders` (26.1 prepares chunk draws while extracting the level) and block entities are submitted to the `SubmitNodeStorage` | No access widener or transformer for client classes on either loader; one code path per loader version, the 26.3 subclass untouched |
| D415 | (R10 ports) **26.1's hooks for bounce and projectile knockback.** 26.1 has no `restituteMovementAfterCollisions` (only the landing block's `updateEntityMovementAfterFallOn`) and its `LivingEntity.knockback(power, x, z)` gets no damage source: the bounce redirects that call in `Entity.move` to the sole's block (D385), the knockback redirects the hit's own call in `hurtServer` with the hit's source (D378). The 26.1 Fabric build widens `Mob.goalSelector` (26.2 has a getter; NeoForge makes it public) for the self-tests | Same rules as 26.2/26.3 through the version's own call sites; the access widener is the only one and only for test code |
| D416 | (R11 ports) **The fluid frame before 26.1 frames each of vanilla's own fluid steps.** 26.1 gathers a body's fluid update in `Entity.updateFluidInteraction` (MixinEntityFluidFrame, D274/D276); 1.21.x splits it: `baseTick` calls `updateInWaterStateAndDoFluidPushing` (heights, the current's push, the in-water flag, splash, fall reset) and then `updateFluidOnEyes`, and `LivingEntity.checkFallDamage` calls `updateInWaterStateAndDoWaterCurrentPushing` again for a body that just fell into water. Each of the three runs in the fluid frame (`MixinEntityFluidFrameLegacy`, `MixinLivingEntityFluidFrameLegacy`; never nested, `enterFluid` doesn't count depth for a body already framed); the measured heights (`fluidHeight`, on NeoForge also `forgeFluidTypeHeight`) leave in world units (`frame/FluidFrameLegacy`). 26.1's `hasFluidAndLoaded` shortcut (MixinEntityFluidInteractionFrame) has no 1.21.x counterpart; its loaded test is `touchingUnloadedChunk`, which a body in its fluid frame passes (a lattice level holds no chunk where nothing of the lattice is stored, the view still answers its fluids) | The same scan, push and flags as 26.1's, step by step at the same call sites, so 1.21.x bodies swim at their size as on 26.x; the shortcut only skips a scan that finds nothing, so answering "loaded" in the frame changes no result |
| D417 | (R11 ports) **Lattice terrain on 1.21.11 is D411's pass.** 1.21.11's terrain is 26.1's (the `ChunkSection` UBO with a model-view, `ChunkSectionsToRender.renderGroup` opening its own pass, a package-private `RenderSectionRegion`), so D411 and D414 carry over unchanged, plus: a tripwire layer and group of its own (vanilla's pipeline: cutout 0.1, translucent blending), blending set on the pipeline (no colour target states), the frame begun at `prepareChunkRenders` (called in the main pass right before the opaque group), the culling frustum from `addMainPass` (the camera's render state has none), the lightmap lookup inline in the lattice shader (1.21.11 has no `sample_lightmap.glsl`), crumbling as custom geometry of vanilla's destroy type with vanilla's decal generator over the block's quads in its scaled pose (1.21.11 has no breaking-model submit), the crosshair pick on `GameRenderer.pick` (26.1: `Minecraft.pick`), the wand's floating block through `submitBlock` | The golden images pass on 1.21.11 with every stage (terrain, crumbling, transparency, "improved transparency", animation, night, light, targeting, outlines: 41 checks); one renderer path per terrain generation, 26.x untouched |
| D418 | (R11 ports) **1.21.x builds on Mojang names; Fabric's jar is remapped to intermediary by Loom.** Fabric uses `fabric-loom-remap` with `loom.officialMojangMappings()` (Gulliver's setup): the sources and mixin targets keep Mojang names, tiny-remapper rewrites the mixin annotations in the jar (no refmap), the 1.21.x access widener is in `named`; NeoForge 1.21.x runs on Mojang names (moddev). Reflection on Minecraft names is avoided (FrameBehaviors compares runtime class names on both sides); the player scenario's boat-status field is the one dev-only exception. Remap rules may contain spaces (`\s`, either side) for argument-list renames; the compat catalog pins "<mc>/<loader>" builds (Jade 21.1.x for 1.21.11, 20.x for 1.21.10) and leaves 26.x-only mods off older targets. The static mixin checker now requires an injector's method in every target of a multi-target mixin (Mixin applies each target on its own: the first 1.21.11 server start failed on `LiquidBlock.tick`, which the old "any target" rule accepted). **A plain mixin method that overrides a default of the target's supertypes is renamed in the jar only when the mixin class declares that supertype itself** (tiny-remapper follows the mixin class's own hierarchy): `MixinServerLevelLight` and the pre-26.2 `MixinRenderSectionRegionLattice` implement `BlockAndTintGetter` before 26.1; the dev runs (Mojang names) can't see this, a production server self-test (`prodServer`, the remapped jar on a real Fabric server) did (a 1/8 torch lit nothing in the world: 1184 + 1), and `scripts/check_remapped_jar.py` (in quickcheck for every obfuscated Fabric target) lists mixin methods that kept a Mojang name | Same toolchain as Gulliver's 1.21.x builds, so both mods ship the same way; Mojang names keep one source tree readable for all targets; the jar check makes the one remapping gap the dev runs can't show a build failure |
| D419 | (R11 ports) **Lattice terrain on 1.21.10: the section transform UBO.** 1.21.10 draws terrain with per-section `DynamicTransforms` (model-view, colour modulator, model offset, texture matrix, line width), binds each layer's atlas view (`ChunkSectionLayer.textureView()`, which sets the atlas's mipmaps) and has no group sampler; its layers are solid, mipped cutout (0.5), cutout (0.1), translucent (no cutout) and tripwire. The lattice pass writes each section's transform before the pass opens: model-view = view · sub-cell camera offset · scale(2^k), model offset = section origin − camera cell in lattice cells, colour modulator white; the 1.21.10 lattice vertex shader reads `ModelOffset` instead of `ChunkPosition − CameraBlockPos`, the rest as D411 | The same trick as D411 through 1.21.10's own uniform: positions stay small integers in lattice cells, the scale lives in the matrix and fog distances are world distances |
| D420 | (R11 ports) **1.21.10's server-side differences.** Game rules are the old keyed ones (`RULE_DOMOBSPAWNING`, `getBoolean`, `getRule(..).set`); fire ticks wherever `doFireTick` lets it (`version/Fire`; 1.21.11's "near a player" test and the lattice level's override of it don't exist); commands need permission level 2; a command block makes its stack from its own level; a mob's melee box has no reach argument (D404 adds the difference to the reach times its size); arrows hit one entity per step (no sort to redirect, MixinAbstractArrowFrame is 1.21.11+); entities have no last-known position or speed to convert in frames; the arm's item layer gets no stack; `ResourceLocation` and the pre-1.21.11 entity packages by remap | Each follows its own vanilla, as D412 |
| D421 | (R11 ports) **The P3 arrow-into-a-body station stands its pig half a block further before 1.21.11.** 1.21.10's arrow tests each step against the bodies' boxes inflated by a margin that grows with the arrow's age ((ticks − 2) / 20, at most 0.3) and only by entry: a body whose inflated box already holds the step's start is not hit (vanilla's tunnelling; 1.21.11's `getManyEntityHitResult` tests the box itself and a start inside it). The station's fourth step started 0.095 blocks before the pig's box with a 0.1 margin, so both arrows (world and lattice, bit-identical) flew through both pigs on 1.21.10 Fabric and NeoForge (10 failing checks). At x 7.0 instead of 6.5 the step starts outside the inflated box; the expected damage (ceil(speed × 2), 3) is the same. 1.21.11+ keep 6.5 | The station checks that a lattice arrow hits a lattice body as a world arrow hits a world body; that held on 1.21.10 too (both missed alike), the geometry only hit a vanilla edge. Moving the body keeps the station's purpose on every version without touching 26.x's verified geometry |
| D422–D441 | Round 12 (2026-12-12, play-test 8: `R12-water.md`, `R12-redstone.md`, `R12-life.md`, `R12-boats.md`) | owner play-test 8 findings |
| D422 | (R12 water; owner, play-test 8) **The slices of a coarse fluid follow its surface.** The surface is vanilla's own height of the coarse fluid (amount / 9 of its cell, the whole cell with the same fluid above it; a split cell above doesn't count: finer fluid there lies in its own cells). A slice the fluid fills more than half is full (a source where the coarse cell is one, else falling); the slice the surface cuts thinner is a film of flowing fluid whose own height ends exactly at the coarse surface (a normal source's top 1/8 slice is 1/9 full: amount 1); slices above are empty | A full top slice stood 1/8 above the pond's drawn surface (round 5's open item: a tiny floated a body height above normal water) and pulled the 1/8 water's surface there. An exact film for every partial slice was tried first: a flowing slice on a source slice never spreads sideways (vanilla's water hole), so a 1/2 channel beside a pond stayed dry and a normal bucket missed the top half of a 2x source (P5 round 3). "More than half" keeps every slice that holds a real share of the body a source that feeds and can be taken, and is exact where the error would be large (at 1/8 a full top slice errs 7/9 of a block, at 1/2 only 1/9) |
| D423 | (R12 water) **Slices are woken as vanilla wakes a liquid, and flow only into cells their lattice owns.** Every cover of the shell that presents fluid gets its fluid tick when the shell is brought in line around it (new, changed or confirmed); the shell is complete around owned cells (a split's children count even where nothing is stored, a changed owner checks its faces towards split neighbours at every finer lattice). A cover's spread into a cell whose parent isn't split is refused | The shell is exactly "a covered cell beside an owned cell", i.e. a liquid beside space it may flow into: keeping it is the natural trigger, and a tick with nothing to do costs one spread. Coarse air beside a coarse fluid is where the coarse fluid flows by itself; a slice splitting it would make the same water flow twice (in the world and as fine water) |
| D424 | (R12 water) **A fine chunk that starts ticking wakes the covers presenting fluid in it** | Vanilla saves a liquid's pending tick with its chunk; worlds saved before D423 (the owner's test park) have none, and their channels would stay dry until something beside them changed. Only sections holding such covers are read (palette test); a cover with nothing owned beside it ticks once and does nothing |
| D425 | (R12 water follow-up) **What sits on water treats a coarser source's surface film as the source body's top.** A lily pad or frogspawn placed by a finer body on coarser water goes above the film (vanilla places it in the cell above the top source it aims at; on a coarse source that cell is the film, which belongs to the coarse cell), and a film over a source slice supports it like a source | Since D422 a 1/8 lily pad on a normal pond aimed at the top source slice and tried the film's cell (refused: the coarse cell owns it), and the cell above the film has a flowing fluid below it, which vanilla's lily pad and frogspawn refuse. Above the film is where they lay before D422 (a 1/8 pad then sits 1/9 of a block above the pond's drawn surface, as before); placing into the film itself would need the normal source split into 1/8 water |
| D427 | (R12 redstone; owner, play-test 8) **A source's reach is measured in its own scale.** A source powers what vanilla says it powers, in its own blocks: the cell of its own scale it stands on, hangs under, points into (lever, button, plate, rod and sculk sensor the block under them, a torch the block above it, a diode or observer the block in front, dust the block under it and the ones it points into). Where that cell is part of a coarser block, only that part is powered: a consumer beside the coarser block sees it powered by a finer source only where the powered cell lies on the block's face toward the consumer and, for a finer consumer reading one cell of the block, only where the powered cell overlaps that cell. The coarser block's power toward a consumer is the strongest of what powers it whole (sources of its own or a coarser scale) and of those cells. Cross-scale power stays: a 1/8 lever opens a normal door it is right beside (on the floor next to it, or on a normal block's edge by the door) | Owner: "it should need to be right next to it, just like a size 1 lever has to be right next to a size 1 door". Playing at 1/8 it is vanilla's own reach in the body's frame: a lever powers its block, the block powers its six neighbours, so a 1/8 lever reaches one 1/8 block further and no more; D330 let a 1/8 lever on a normal stone reach eight of its own blocks |
| D428 | (R12 redstone) **The reach is applied where a consumer reads a conductor.** The world and every lattice level run SignalGetter's `getSignal` themselves (a mixin adds the override to `ServerLevel`, the same computation as vanilla's default with each loader's conductor test; before 26.1 the mixin declares `SignalGetter`, D418); while a conductor's strong power is collected the asker's side (and, through a cover, the cover's cell) is known, and a split cell's strong signal into the conductor counts only the finer sources whose powered cell (vanilla's `getDirectSignal` toward it) touches the asker. A read that doesn't pass `getSignal` (a direct `getDirectSignalTo`) keeps the whole face | Every consumer of vanilla and of mods reads power through `getSignal` (`hasNeighborSignal`, `hasSignal`, `getBestNeighborSignal`, diode inputs, quasi-connectivity, both dust evaluators), and only that read knows the side it asks from; the split cell's own answer can't. Using vanilla's `getDirectSignal` to find the powered cell covers modded sources without per-block code. The notifications (D330, D331, D372, D373) stay as they are: a consumer told for nothing reads again and finds no power, and none that should switch is missed |
| D429 | (R12 redstone) **What stays.** A source of the conductor's own or a coarser scale powers it whole: a normal lever on a normal stone powers every 1/8 door, lamp or dust touching any face of it. Weak signals (a source, or a finer block it powers, touching the consumer's face) were already local. The contact rules don't change: dust to dust and its steps (D333, D381), diode side inputs and locks (D370), comparators reading containers directly or through one conductor of their own scale (D334, D335), observers watching (D371, D382), plates pressed by weight (D403), contact and sculk (D385), rods struck in their lattice (D387). Target blocks, daylight detectors and redstone blocks give only weak power | each of these already acts only on what touches it, measured in the acting thing's own units; only a finer source's strong power into a coarser block reached further than the source does at its own scale |
| D430 | (R12 redstone) **The stations that assumed the long reach are moved, not dropped.** Part 21's 1/8 lever (on the stone's top, five 1/8 blocks from the door's face) becomes a wall lever on the stone's side at the door's edge, where still only the path through the stone (D330) reaches the door in the same tick; part 21's 1/8 repeater, torch and dust now check that the lamp on the stone's far side stays dark (each powers a 1/8 block that doesn't touch it). The test park shows two 1/8 levers on the block by the door (by the door: opens; far side: doesn't); the showcase's 1/8 lever stands on the stone's edge right beside the door; the store text says a 1/8 lever right beside a normal door opens it and one on the far side of a normal block can't | the D330 notification is still what opens the door in the same tick; the new behaviour has its own stations (part 34) |
| D431 | (R12 showcase world) **The showcase world is built by code on one level ground whose top is a multiple of 8 blocks.** The builder levels a 320 x 240 site to G (G + 1 a multiple of 8, the median of the real ground rounded) and blends an 18-block margin into the natural land; every row's members stand on that ground, x aligned to their scale, so a 2x, 4x or 8x build sits on whole cells and a 1/8 build's floor is the top layer of the ground block. The site is found by the generator's noise (plains-like biomes, small height spread, little water inside, water, a hill and woods within 120 blocks); the seed was picked the same way among seeds 1–30 (`probe`), then checked with screenshots | a big block needs its whole cell; one ground for all seven sizes keeps the rows comparable in one pan; building by code makes the world reproducible after every change of the mod (rebuild, don't patch a save) |
| D434 | (R12 life) Breeding is per lattice, and the distances an animal measures while breeding count in its size (`BreedGoal`'s partner search 8 and mating distance 3, `AnimalMakeLove`'s approach 2, rounded, and mating distance 3; as melee reach, D404). An animal breeds at its loot lattice (D341: the lattice of its size when that is a lattice size, else 0). Animals of different lattices don't mate (`canMate`, every override). What is born while parents breed (vanilla's breeding, a fox's goal, a villagers' birth) is matter of their lattice: a body gets home tag and size as an exported one, an item (a sniffer's egg) the stamp. A spawn egg used on a mob makes its baby at the egg's lattice (the egg is its matter, D340). A frog lays its spawn in its frame. Conversions (curing, slime splits, tadpoles, mooshrooms) keep the lattice (vanilla's tags, Gulliver's size) | A baby of two 1/8 cows is 1/8: it is their kind at their size, and every scale then breeds exactly as vanilla in its own frame. For mixed parents, refusing is vanilla's own answer to partners that don't fit (`canMate` already refuses other species and untamed wolves): a normal and a 1/8 cow are 512 times apart in body, no rule has to pick one parent's scale, nothing is born at a size one parent doesn't have, and a stray 1/8 cow in a normal pen doesn't start making 1/8 calves ("the smaller" would). Gulliver gives every baby its configured spawn size (it inherits nothing, `SpawnSizes`), so Lilliput decides only for lattice sizes; sizes between lattices stay Gulliver's business. In world units two 1/8 cows 16 of their blocks apart found each other and mated across a 1/8 fence |
| D435 | (R12 life) A grazer of another size grazes in its frame (sheep, `EatBlockGoal`): it eats short grass and grass blocks of its own lattice; on coarser grass it is fed (wool regrows, a lamb grows) and the coarser block stays; a bigger grazer whose frame shows only finer grass (split cells) grazes the world's grass under it as vanilla does | A 1/8 sheep's bite is a 512th of a normal grass block: turning the whole block to dirt made bare squares in every pen. Not grazing on coarser grass would starve tiny sheep in the start-tiny world, whose grass is normal; a bite too small to show leaves the block as it is, as a giant's lawn under a tiny sheep would look. A 2x sheep on a normal lawn eats the normal block under it (more than a bite of its own lattice's grass is not available there) |
| D436 | (R12 life) A new item entity's speed is vanilla's x `min(2^k, dropper size)`: vanilla's in the smaller of the item's and the dropper's units. A drop without a body (a world block, a world container, a dispenser) counts as size 1; an export from lattice k flies at its lattice speed x 2^(k_item - k) when smaller. Fixed offsets vanilla gives from a body (a hand 0.3 below the eyes, a sheep's wool 1 up, a copper golem's flower 1.5 up) count in the body's units | A scaled item moves in its frame (D110, D111), so its spawn speed must be vanilla's in its units or it flies 2^-k times too fast (the owner's beef). The item's units cap a small item (a normal chest's 1/8 diamonds pop like diamonds, not like rockets); the dropper's units cap a big one: a 1/8 player tossing a normal item, which it may hold and which "works at ratio 1" (D310), throws it as it throws its own, not 8 times farther than it could. One rule where items enter the world covers every source; per-source fixes would miss modded ones |
| D437 | (R12 life) Villagers of a lattice look for the free bed of a birth in their frame (beds of their lattice within vanilla's 48 of their blocks); their child's home is that bed; the birth itself stays in the world | The bed is a point of interest of the lattice level (the POI bridge, D135–D138, already finds their homes and workplaces there). In the world 1/8 villagers found no bed, so a tiny village never grew |
| D438 | (R12 boats; owner, play-test 8) **A body rides only a vehicle of its own size or bigger** (owner, play-test 8): a non-forced ride needs rider size ≤ 2^½ × vehicle size, sizes by `Bodies.size` (a boat's or cart's is its home lattice's, a living mount's its body size). It applies to every non-forced `startRiding`: players boarding boats, rafts, chest boats, carts and living mounts; boats and carts picking up mobs (a mob led to a boat on a lead is the boat's pickup); mobs mounting mobs. A click on a boat or cart too small for you does what a click on a full one does, on both sides (a chest boat opens its chest), so the client never shows a boarding the server refuses; a mob a boat or cart may not take is pushed like one too wide for it | "Own size" is the body's own lattice, the window armor fits in (D313): sizes are continuous, boats come in lattice sizes, and a strict ratio of 1 would leave a size-1.2 Gulliver body no boat to use. Vanilla's width check stays (a normal spider still doesn't fit a normal boat). Gulliver's own riding rules apply on top (they are looser: a rider up to twice its vehicle) |
| D439 | (R12 boats) Forced rides are the operator's: `/ride`, rides loaded with their chunk, the client seating a passenger the server sent, things exported with their riders. A rider that outgrows its vehicle (Gulliver's growth, the wand) is put off on the server unless its ride was forced | vanilla's `force` means "ignore the vehicle's rules"; Gulliver's TinyMounts exempts forced rides and puts outgrown riders off the same way; without it a grown player sat on in a toy boat |
| D440 | (R12 boats) **A boat touches a body of another size at the smaller one's scale**: the client's unsteered scaled boat queries its push/pickup zone in its own blocks, as the server's framed boat does; a body is pushed only within 0.2 of the smaller size's blocks of the box, by 0.05 of those blocks a tick with vanilla's falloff, each side's share by Gulliver's push rule on Lilliput's sizes. A scaled boat is an exact platform: its position reaches clients exactly (as vanilla's still happy ghast), smaller scaled things at vanilla's move threshold in their own blocks, and a body whose feet are inside its top by at most a thousandth of the body's size stands on that top | play-test 8: a 1/8 boat pushed players from 0.2 world blocks off (more than its width); Gulliver counted it as size 1 (a tiny was thrown three times as hard and could not move it); a tiny was pushed out of reach of a normal boat. Standing: quantized and thresholded positions put a scaled boat's box up to 0.0028 blocks off on the client (a correction loop when landing on it, 20 corrections in 40 ticks), and an exact box that rises by a hair drops a body standing on it (vanilla ignores boxes it is inside) |
| D441 | (R12 boats) A minecart's pickup zone and the speed it needs to pick a body up are measured in its frame; only the pickup and the push run outside it, as a boat's do | run wholly outside its frame (P3), a 1/8 cart needed eight times its top speed: it never picked anything up |
| D442 | (R12 fishline) **A scaled rod's fishing line starts at the tip of the rod as it is drawn.** Vanilla's start is moved by `q`, what Lilliput draws the rod at on top of the look Gulliver (or vanilla) gives it (`ScaledItems.onLook`, D285 with Gulliver's factor undone), about the point the hand holds the rod at: third person the rod's part of vanilla's offset (0.51 forward, 0.40 up from the hand, times the vanilla scale attribute) becomes `q` times that; first person vanilla's screen point moves as far as the drawn tip does (grip 0.56, -0.52, -0.72, tip 0.4671 up and 0.0836 deeper, 70 degree hands' lens). Vanilla's own miss (the line starts 0.07 of a body short of its rod's tip in third person, 29 px of 1708 left of it in first person) is kept, at the rod's size | the rod is drawn `q` times its look about that point (D285, D260's anchor), so moving the start the same way about the same point keeps it on the tip at every size, with the same small miss vanilla has for its own rod; vanilla's numbers are the hand and tip of its own models (the station measured them: hand (0.33..0.38, -0.86..-0.84, 0.27..0.32) below the eye as the arm sways, tip 0.07 beyond vanilla's start) |
| D443 | (R12 fishline) **The line's rod part is the item mod's, the body part Gulliver's; Gulliver is not changed.** Lilliput's shift happens inside vanilla's `getPlayerHandPos` (the arguments of its final `Vec3.add` and of `getPointOnPlane`), Gulliver's #37 line maps the finished point afterwards (third person: its return value, linear about the same hand with its own factor; first person: an added screen shift), so they compose to `size x k x q` and neither applies twice, in any injector order, with Gulliver 1.7.0 (released) or without Gulliver. Gulliver's `FishingLine` stays item-blind | the line follows the rod as drawn, and each mod moves it by what it draws: Gulliver draws the body and a normal item's look (its renderers don't read `ItemScale`), Lilliput draws the item's own size on top (and undoes Gulliver's factor). Had Gulliver's line read the `ItemScale` provider (the suggested split), it would assume a draw law its own renderers don't apply: a mod giving items sizes for gameplay only would get a line detached from Gulliver's rod, and Lilliput's look ignores Gulliver's proportional option (D285), so Gulliver's "proportional" law (`item / size`) would miss Lilliput's rod (`sqrt(item / size)`); and Lilliput would need two paths (Gulliver 1.7.0 without it). If Gulliver ever draws held items by item size itself, the rod part moves to Gulliver and `onLook` must become 1 there |
| D444 | (R12 fishline) **The line is tied on at the top of the bobber as it is drawn** (0.25 x the bobber's size above the hook, D348's bobber size), the rod end unchanged | vanilla ties it 0.25 above the hook, the top of its normal bobber; with D348's scaled bobber a 1/8 bobber's line hung 0.22 above it (nearly two body heights of a 1/8 angler, seen in the station's pictures) and a 2x bobber's line ended at its middle |
| D445 | (R12 port 1.21.1) Before 1.21.2 the block update flags "skip block-entity side effects" (256) and "skip onPlace" (512) don't exist: the server's Level.setBlock leaves its flags in version/SideEffects for the chunk write, which removes a leaving block entity before onRemove and skips onPlace when they are set | mirror copies and structure writes must stay inert (no spills, no onPlace) as on the newer versions; removing the block entity first keeps onRemove's neighbour updates |
| D446 | (R12 port 1.21.1) Before 1.21.5 random ticks need a player in spawning range: lattice levels' ticking chunks tick blocks anyway (ServerChunkCache.tickChunks), never spawn naturally | lattice levels have no players; newer versions tick blocks in every ticking chunk and spawn only near players |
| D447 | (R12 port 1.21.1) Before 1.21.2 a neighbour update names the changed block's position, not an orientation: a split marker takes the side the change came from from it when that block touches it; Lilliput's own updates with no known source name the receiver itself | the position is more exact than 26.x's orientation (null outside experimental redstone); naming the receiver makes the "side unknown" path the same as 26.x's null orientation (vanilla 1.21.1 blocks only pass the position on to their debug packet) |
| D448 | (R12 port 1.21.1) Before 1.21.2 a scaled body's own drops (shearing, eggs, scutes, gifts) are stamped with its lattice in Entity.spawnAtLocation (leads excluded), as the newer versions stamp them in their loot-table call | 1.21.1 has no loot-table call for these drops; spawnAtLocation is where they all pass; stamping is idempotent, so death loot and gear (already stamped) are unchanged |
| D449 | (R12 port 1.21.1) Before 1.21.2 a primed TNT has no explosion power of its own: a mixin gives it one (default 4, saved as "explosion_power" like the newer versions), and the exporter and self-tests reach it through version/TntPower | an exported scaled TNT must blow with its world power (P5); the newer field and its save key are the model |
| D450 | (R12 port 1.21.1) Before 1.21.2 projectiles are born at their item's scale where they are made from it (the arrow constructor with its pickup item, a thrown item's `setItem`, the firework's item constructor, the fishing rod's bobber where it is added, a thrown wind charge before its shot), before they are shot; a drowned's thrown trident takes its held trident's scale; a mob's shot with a weapon too big for it is refused at `addFreshEntity` | 1.21.1 has no `Projectile.spawnProjectile`; these are the points every item-made projectile passes before its velocity is set (the bobber's speed is set when it is made and scaled where it is added, as `spawnProjectile` does), so the shot power is scaled as on the newer versions |
| D451 | (R12 port 1.21.1) Before 1.21.2 a bite (portions, 10.3) is taken around ItemStack.finishUsingItem: food through LivingEntity/Player.eat (effects only for a whole bite, the item consumed only when nothing is left, the food data fed the bite's share), potions by the share of their effects' durations; the returned or stowed bowl, bottle or bucket keeps the consumed item's scale | 1.21.1 has no consumable or use-remainder components; finishUsingItem is where every consumption runs, and these calls are where 1.21.1 applies what the newer components do |
| D452 | (R12 port 1.21.1) Self-test stations of features or rules 1.21.1 doesn't have run the same law on what it has, keeping the count: the shelf insertion steps use a jukebox and a cake; the experimental wire evaluator's steps (R7, R12) run the default wire's own update; the ticket-type registration check checks the (unregistered) type's name; an arrow at rest is read by its in-ground flag (it keeps a velocity); a fall counts up to its landing move (P3's player fall: 2.5 of 4 blocks, P3's anvil: the drops of the ticks before it lands); the bundle station clicks with the right button and drops by use; a shulker box lists its contents as "name xN"; the R6 damage station's normal arrow starts a block before the pig (an arrow whose step starts inside a body's box inflated by 0.3 passes through it, as D421 on 1.21.10) | the self-test count must match 26.3's; the laws (insertion at scale, dust across a split cell, falls counted in world blocks, bundles at scale) are the same and must hold on 1.21.1 too; only vanilla's own mechanics differ |
| D453 | (R12 port 1.21.1) Before 1.21.2 lattice meshes are scaled to world blocks when uploaded (vertex positions x 2^k) into vertex buffers of their own and drawn after vanilla's sections of each terrain layer with vanilla's own shader and render state, each at its world offset from the camera (CHUNK_OFFSET); block entities by their renderers with the lattice pose into vanilla's buffers, crumbling with vanilla's decal; the classic renderer is LatticeRendererClassic, which the remap names for LatticeRenderer | 1.21.1 has no GPU device, render passes or submit nodes; scaling the mesh makes fog, light and every layer's shader setting vanilla's with no shader of our own (the newer versions need a lattice vertex shader because their meshes stay in cells); section offsets relative to the camera keep float precision |
| D454 | (R12 port 1.21.1) Before 1.21.2 a lattice level's level events (sounds, particles, jukebox songs) run in the world's level renderer with the lattice level swapped in as its level for the call | 1.21.1's ClientLevel hands every event to the one level renderer, which plays it in its own level at the event's (lattice) coordinates; the newer versions give each level its own event handler, so the lattice level's overrides map them to the world |
| D455 | (R12 port 1.21.1) Before 1.21.2 the Lattice Wand is drawn by ItemRenderer: its shaft model chosen by context and state (the GUI and recharging models loaded as extra models by each loader), then its floating layer (block, sparkle, glow) drawn in its model space before the item's pose ends, with WandItemModel's look | 1.21.1 has no item model types or special model renderers; ItemRenderer.render is where every item is drawn, with its display transform applied |
| D456 | (R12 port 1.21.1) The 1.21.1 self-test server turns on the bundle experiment and command blocks (`initial-enabled-packs=vanilla,bundle`, `enable-command-block=true` in the server.properties `scripts/selftest.sh` writes for 1.21.1) | 1.21.1's bundles are an experimental feature (a disabled item takes no clicks) and its dedicated server runs command blocks only when the property says so; the laws for both are tested as on 26.3 (bundles and command blocks are on by default there) |
| D457 | (R12 port 1.21.1) Self-test runs on 1.21.1 run two rules of 1.21.2+'s server tick: a server-side NoAI mob gets the effects of the blocks it stands on and in every tick without moving (`stepOn` on the ground, Lilliput's contacts, the blocks inside its box) and keeps the velocity pushes give it (no damping), and the scheduled block and fluid ticks that are due all run in their tick (no budget of 65536); ordinary play keeps 1.21.1's rules | the self-test's still bodies are NoAI mobs that must touch blocks (cacti, magma, cobwebs, plates, cauldrons): on 1.21.2+ they get their block effects without travelling, on 1.21.1 a body gets them only inside a move (letting NoAI mobs travel instead gave them a gravity they don't have on 26.x); the self-test forces dozens of freshly generated areas at once, and 1.21.1's generation left about 500 000 leaf, sand and gravel ticks due within a few ticks, so a comparator or repeater placed then still waited ten ticks later (R7, R12 stations; seen in the log: the comparator's tick still pending with 504 324 ticks queued); main's D460 (stations wait for their consumers' scheduled ticks) came later for the same cause on 26.x and stands beside it |
| D458 | (R12 port 1.21.1) Where vanilla 1.21.1 reads a body or an entry differently, Lilliput follows its reading: a framed body's lattice portal is the last portal block it touched in the tick (1.21.1 updates the portal entry with every block, 1.21.2+ keeps the first); a cauldron's content test across scales gets the body's box in the cauldron's units (`MixinCauldronContentClassic`, set by `Contact.inside`); a saved scaled painting's block position is checked against its saved position | the lattice destination is taken only when the recorded block maps to vanilla's entry: a 2x body touches two blocks of a lattice-1 portal and went through vanilla's portal instead; 1.21.1's cauldrons test the body's coordinates in `entityInside` (no entity-inside shape); 1.21.1 reads a painting's variant before its block position, and the box recalculated in between moved the 1/8 painting off by a factor of 8, so the load dropped its position ("Block-attached entity at invalid position") |
| D459 | (R12 port 1.21.1) Round 12's boats and life on 1.21.1. Boats (D438–D441): a thing whose watchers need its exact position (a scaled boat) is kept in `version/Precise` and sent a teleport, which carries the exact position, at every update (`MixinServerEntityPreciseClassic`); a minecart's boarding and pushes run outside its frame from its own tick (`MixinMinecartPushClassicFrame`, which now measures touch and speed in the frame and pushes a rider too big for the cart). Life (D434–D437): drops count from `spawnAtLocation(stack, height)` (the height in the dropper's units), a hand drop is a player's `Player.drop` (1.21.1 mobs have none; the self-test's hand station drops from player bodies), sheep shear with `shear(SoundSource)`, no copper golems, sheep graze short grass (no tag), and a converted mob or a split slime keeps Lilliput's home tag and the self-test size (`version/Lineage`, `MixinSlimeSplitClassicR12L`) | 1.21.1 has no `requiresPrecisePosition` flag and no `MinecartBehavior`, a teleport packet is its exact-position message and the cart's tick is where pickup and pushes run; it has no `ConversionParams` (its conversions and slime splits keep no tags, 1.21.2+'s keep them all, so the 1/8 slime's children and a cured 1/8 zombie villager came out normal) and no `createItemStackToDrop` |
| D460 | (R12 redstone follow-up) (integration follow-up) **Self-test stations whose world consumers switch by a scheduled tick wait for that tick to have run**, not for a fixed number of ticks: part 34's normal repeater, comparator and redstone torch checks run once none of them has a scheduled tick pending (from 5 ticks after the levers on, at most 200), and part 26's comparators (K1–K3) take their "before" output and are checked the same way | A freshly generated self-test world queues about 271,000 worldgen block ticks (oak, jungle, birch, dark oak leaves, sand, gravel, cave air) in its ~1,500 forced and neighbouring chunks; they can't run until those chunks tick (game ticks 41–49 on 26.2, nothing ran), then vanilla drains at most 65,536 a game tick in order of trigger time and priority. A normal-priority tick scheduled in the place phase's first ticks (comparator, torch) waits behind them several ticks, a repeater's higher-priority tick doesn't: measured on 26.2 NeoForge, the comparator and torch due at game tick 50 still pending at 53 while the repeater ran at 51; part 26's comparator due at 44 ran at 54. The signal each consumer read was 15 throughout; what the stations check (does it switch, to what) is unchanged |
| D463 | (R12 gallery) The debug skin is a client-only system property for the local player's `getSkin()`, 26.3 only, read once on the client thread with vanilla's skin preparation; off (no lookup, no texture) unless the property is set | the dev client is offline (default skin by UUID); one hook covers world, arms and screens because they all read the same `PlayerSkin`; other players and mannequins keep theirs so a test with two players stays honest |
| D464 | (R12 gallery) Store pictures are real game frames only; "every size together" is laid together from frame pairs of the one player taken a few frames apart with the player drawn (third person) and not drawn (first person, HUD hidden), nothing painted or labelled | there is one player; mannequins or armor stands would not be the player; where a pair differs is exactly the player and its shadow, so each body in the picture is the game's own drawing of it |
| D465 | (R12 gallery) The pictures are made by a plan-driven client (GalleryShots) rather than a fixed tour like ShowcaseTour | shots need framing by eye; a plan file can be sent piece by piece to an open game (repl) and the same files retake every picture unattended |
| D470 | (R13 port 1.20.1) Before 1.20.5 Lilliput's item data (scale, portion, wand state, 1.x's scaled block) are keys of the stack's NBT tag named as the components (`gulliver_blocks:scale`), read and written with the components' own codecs by `version/classic/DataComponentType`; removing the last key removes the tag. A bundle's items are stripped and stamped in `BundleItem`'s own methods; an item of another scale isn't even taken out of its slot | 1.20.1 has no components. One type behind the same call shape keeps every caller the newer versions' line; the same ids and codecs make the data readable by eye and by a later converter; a tag left empty would stop the stack from merging with a fresh one |
| D471 | (R13 port 1.20.1) Before 1.20.5 a packet is its record with its id: Forge and NeoForge register the packet table as one optional SimpleChannel (`main`, version checked), Fabric sends each on the channel of its id; both decode off the main thread and handle on it. The scaled-home packet follows vanilla's pairing bundle instead of riding in it | no payload registry exists; these are Gulliver's 1.20.1 channels. A custom packet can't be put into 1.20.1's pairing list (a list of vanilla client packets handled in order), and the client must know the entity first |
| D472 | (R13 port 1.20.1) Before 1.20.5 a block use whose held item Lilliput refuses (another lattice's item into a machine, an item too big to hold) is vanilla's use with the main hand emptied for the call, nothing for the off hand; discs and books, which insert themselves by `useOn`, are refused there and, for lattice blocks, used inside the framed block use so they are stripped like every inserted item | `BlockState.use` has no "with item" half to refuse; an emptied hand is what the newer versions' second half (`useWithoutItem`) sees |
| D473 | (R13 port 1.20.1) Before 1.20.5 a lattice section is meshed by Lilliput's own loop (vanilla's `RebuildTask.compile`: fluids, then the block's render types, vanilla's renderers, one buffer per chunk layer, translucent quads sorted from the camera; markers' fluid left out as D164), and everything drawn outside the terrain layers starts from the pose stack `renderLevel` was given; drawing, scaling and offsets are D453's | 1.20.1's compiler is a private part of its chunk dispatcher, and its view rotation lives in that pose stack, not in the render system's matrix |
| D474 | (R13 port 1.20.1) Where 1.20.1 has no point of its own for a law, it is asked where the same thing happens: a menu's distance in the block entities' calls of `Container.stillValidBlockEntity` (Forge 1.20.1's Mixin 0.8.5 can't inject into an interface), a bite's share in `Player.eat`'s food data call and `LivingEntity.eat`'s `shrink`, a potion's in its effect list, tool wear on what `ItemStack.hurt` adds after the enchantments, a crossbow's charge time for the body that last started using that stack | the laws (9.5, 10.2, 10.3, 9.2) are the same; these are the last points before vanilla applies the value |
| D475 | (R13 port 1.20.1) Before 1.21 a lattice portal answers `findDimensionEntryPoint` when its arrival is in the asked dimension; a respawn point in a lattice level makes the new player in the world, at the mapped place, and the rest of `PlayerList.respawn` runs on the world; a lattice level's dimension type holder carries its parent's registered key | 1.20.1's entity finds its arrival itself, its player list owns the respawn, and its `Level` refuses a dimension type without a key (used only in respawn packets, which lattice levels never send) |
| D476 | (R13 port 1.20.1) Before 1.20.5 a scaled or framed body is asked its eye height with its unscaled dimensions and the answer is scaled (constants included: a player's 1.62, primed TNT's 0.15); a body's dimensions are scaled once, at the living body's (players, armor stands and the three mobs with pose dimensions at their own); a boat's seat height and fore-aft offset scale with its lattice, a rider's own offset with its size (without Gulliver's share, which Gulliver applies) | 1.20.1 keeps eye heights, seats and riding offsets as constants in code; the newer versions scale them with the dimensions |
| D477 | (R13 port 1.20.1) Before 1.20.5 a mob's squared melee reach, (2 x own width)² + the target's width, takes the target's width times the mob's size; spiders, killer rabbits and polar bears (4 + width) have the 4 in their own blocks | adding blocks to square blocks doesn't scale: a 1/8 spider would hit from two blocks away (sixteen of its own). Ravagers, vindicators on ravagers and axolotls keep vanilla's formula (Open) |
| D478 | (R13 port 1.20.1) Self-test stations of features 1.20.1 doesn't have run the same law on what it has, keeping the count (D452's rule): a dropper for the crafter's menu range, a water cauldron for the vault, a lava cauldron for the decorated pot (it holds nothing yet), a leashed chicken for the leashed boat; explosion damage is whole points (the expected range is cut the same way); an arrow's knockback has the arrow as attacker; the test arrow without owner is made and born directly (a bow's and a dispenser's go through their items). Server properties as D456 | the laws must hold on 1.20.1 too; only vanilla's mechanics differ |
| D479 | (R13 port 1.20.1) Before 1.20.5 a player without a connection is paired with no entity, and Forge's block-break hook doesn't tell it anything; a connection without a netty channel has no mod channels | the self-test's players have no connection: the newer versions ask the chunk view (empty then), 1.20.1 only the distance, and Forge sends without asking. No real player is without a connection |
| D480 | (R13 port 1.20.1) Forge 1.20.1 and NeoForge 1.20.1 are one source set (`src/forge`, preprocessor flag `FORGE`); a patch only one of them has is hooked with `require = 0` (NeoForge's rider resync in the vehicle packet) | the fork changed a few methods, not its API; a second set would be a copy |
| D481 | (R13 port 1.20.1) The self-tests' body sizes (`Bodies.TEST`) are in a locked map, asked only after a test gave a size (all versions; the one change to shared code that other targets run). With Gulliver on 1.20.1 a split slime's children get their parent's Gulliver size | world generation makes entities on its own threads, and on 1.20.1 every one of them asks its size while it is made (the eye height): an unlocked `WeakHashMap` read there while the server thread writes can lose or mix up entries. One early run had P3's normal pigs move as 1/8 ones and no later one did; this is the likely cause, not a proven one. Gulliver passes a size on in conversions only, and a slime's split is none before 1.21.2 |
| D490 | (R13 Forge) On Forge 1.21.1 an axe that strips a lattice's log plays vanilla's strip sound (`MixinAxeItemStripSoundForge`); logs of the world are left as Forge has them | Forge 52's `AxeItem` takes the stripped state from the block before vanilla's code that also plays the sound, so stripping is silent; Forge plays it again in the versions from 1.21.10 on that this mod builds for. D324 says the user and a bystander hear it once |
| D491 | (R13 Forge) On Forge 26.1.2 and 26.2 a click on a bundle asks the bundle's count where the bundle or the clicked items are scaled (`MixinBundleItemCountForge`, not required); plain bundles are left as Forge has them | these Forge builds refuse clicks on stacked bundles by the count of the **other** stack, so nothing but a single item goes in and nothing comes out (26.3's Forge asks the bundle again). The laws of 10.4 and 12.3 need a working click |
| D492 | (R13 Forge) `src/forge` is written for Forge 1.21.1 and newer; 1.20.1's loader module (SimpleChannel, EventBus 6, SRG names) is the overlay `versions/1.20.1/forge/src/java`, same file names | the network, registry and entrypoint code have almost no line in common; an overlay is Gulliver's layout too |
| D493 | (R13 Forge) On Forge the home message of a pairing is sent as the channel's own packet, and a lattice's markers answer `canConnectRedstone` on every version | Forge's payload codec casts to its own payload class, so vanilla's packet around our payload can't be encoded; Forge 26.3 still asks `canConnectRedstone`, not 26.3's `shouldRedstoneWireConnectTo` |
| D494 | (R13 Forge) No Jade plugin on Forge from 1.21.1 on | no Jade build for these Forge versions is pinned; the mod runs without it |
| D510 | (R12 gallery) The gallery opens a fresh copy of a saved world by a script option (`GB_GALLERY_WORLD`) instead of a new way to open worlds in the picture client | the client already opens an existing "gallery"; a copy per run means every picture starts from the same untouched world |
| D511 | (R12 gallery) Pictures 3 and 6 are small scenes built next to the showcase's rows with `/gulliver_blocks place` and `setblock`, and picture 5 regroups the lake's boats | at 300 px wide one thing has to fill the frame; in the rows the same things stand too far apart to be read |
| D515 | (R13 life) An animal takes food of its own size or bigger; smaller food is no food to it: nothing happens, nothing is used up (love, growing, taming, healing; also parrots, dolphins, tadpoles, the golden apple of a zombie villager, a mooshroom's flower). "Smaller" = the item's 2^k is below the animal's size and k below the lattice of that size; an animal of a size between lattices (Gulliver's) counts as lattice 0, as its loot does (D341) | The owner's request and the recommendation of `R12-life.md`: a crumb isn't a meal, bigger food is plenty. Both sides know the animal's size and the item's scale, so the client can predict the refusal. A Gulliver animal of size 1.1 or 3, whose produce is normal, goes on eating normal food |
| D516 | (R13 life) Turtles lay eggs of their own lattice, on sand of it or on coarser sand; home distances count in their size. A bigger turtle lays only on cells of its lattice (its egg is its matter), never a normal egg | As D434/D435: their kind at their size, in vanilla's own distances. Normal beaches are where a start-tiny world's turtles live, so coarser sand must do |
| D517 | (R13 life) Goals about blocks run in the mob's frame: `MoveToBlockGoal` and every subclass (modded ones, too), the door goals (breaking and opening), an enderman's two, a silverfish's two; a snow golem's trail. They see blocks of their lattice; a block of another scale is a marker there and is left alone, only the ground is read through markers (a 1/8 crop's normal farmland, a turtle's sand). Two cases look in the world when the frame has nothing: a bigger mob, as D435's bigger grazers (its frame shows normal blocks as split cells), except endermen, silverfish and turtles, which would turn one scale's matter into another's; and goals that only go to a block (cats' beds and chests, striders' lava, turtles' water), which change nothing. A drowned's way to the beach stays in world units (it compares its height with the sea level). What a fox takes into its mouth is stamped with its bush's lattice. A goal whose mob changes size ends | One rule in one place instead of a fix per animal: the goal selector is the one caller of all of them, and inside a frame vanilla's code, its distances and its path search are right as they are (D136). A path asked for by such a goal ends in the named cell, not "within one block" of it (the frame's path follower aims at cell centres and would stop out of vanilla's reach of 1) |
| D518 | (R13 life) A splitting slime's children appear at vanilla's offsets in the slime's units | As D436's fixed offsets |
| D519 | (R13 life) The self-test's place phase starts when the world is quiet: the parts' areas are forced first (`GB/debug/SelfTestWarmUp`), place tick 0 comes once all of them tick their entities and no block or fluid tick in them is overdue; not ready after 1200 ticks is a failure. P5 waits, besides, for its own chunks (a failure after 200 ticks) | D460's cause (worldgen's tick backlog, chunks that don't tick yet) hit every station with a fixed wait; waiting once for the condition all of them assume changes no station and no claim |
| D530 | (R13 rest) A particle of size s keeps s and hands it on; each particle of a lattice is anchored where it is made; speed, gravity, wind and drag stay vanilla's numbers and the move is times s. Only portal, enchanting, vault and ominous spawner particles, which follow a path instead of moving, carry a scaled speed (portal's one-block rise is the portal's block). `MixinParticleEngineScaleR5` and `particleScale` are gone | one mechanism for lattices, projectiles and explosions. Scaling the move instead of the speed keeps constants vanilla adds in a tick (cherry leaves' wind) in proportion, and a child gets its parent's speed once, not squared |
| D531 | (R13 rest) The client runs cobwebs, powder snow, berry bushes and honey of other scales by the same size rules (D368), with vanilla's numbers; harm, freezing and everything else stay the server's | these four only change how a body moves, and that is the client's to decide |
| D532 | (R13 rest) A lattice's sound whose pitch for a listener is outside 0.5–2 goes as `EffectPayloads.Sound` (vanilla's packet inside); sounds made for a lattice are clamped to 1/8–8 instead. The mark is on the sound instance, set when it is made (`GB/client/WidePitch`), not in a weak set as D398 had it | entity-bound and delayed sounds keep it without bookkeeping; every other sound keeps vanilla's clamp, vanilla asks for 3.4 itself and counts on it |
| D533 | (R13 rest) A brush works in the lattice of the block it was started on, whatever its own scale; the wear and the find (of the sand's scale) are vanilla's | a brush moves no matter, so "the finer of item and block" (D151) doesn't fit: a normal brush on 2x sand would have brushed a cover |
| D534 | (R13 rest) Steered living mounts get player-scenario stations, no server speed check | see "Dropped" |
| D466 | (R13 client) **D442–D444 hold on every version**: 1.21.1 shares the newer versions' mixin, 1.20.1 has the same shifts inside `render`. On 1.20.1 Lilliput also does the body's part of the line, which D443 leaves to Gulliver | Gulliver's line (#37) exists from 1.20.5 on; on 1.20.1 it leaves vanilla's start, 6.5 body lengths off the rod of a 1/8 player. If Gulliver ever adds it there, `lineShift`'s 1.20.1 branch must go back to the rod's part alone |
| D467 | (R13 client) **With Gulliver's `client.heldItemScaling = proportional` a held item is drawn at its true size next to the body** (item size / body size, D260's law), first and third person, without limits; `classic`, and no Gulliver, stay D285's square root. The fishing line follows by itself (`onLook`) | one option for both mods: the player who asks Gulliver for true proportions gets them for scaled items too. No limit is needed: an item more than 8 times its holder isn't held (D310) |
| D468 | (R13 client) **A click on a living mount too small for you does nothing, on both sides.** Pigs and striders answer it as a sneaking click; horses, camels, happy ghasts and nautiluses pass at the point where they would seat you, so food, gear and inventories (asked before) keep working | the client answered `SUCCESS` and swung the arm for a ride the server refuses (D438); boats and carts already refuse on both sides. Sneaking can't stand in for the horse family: it opens their inventory |
| D469 | (R13 client) **A body of another size than 1 stands on any boat, and a boat that rises under its feet carries it up** (by up to 0.008 of a block a tick). A size-1 body on a normal boat stays vanilla's | vanilla ignores a box the feet are already inside, so a boat that bobs up by a hair lets the body through; D440's tolerance covered scaled boats only. A tolerance alone isn't enough (tried: it held for one tracking step, then the body fell): the feet have to follow the top |
| D540 | (R13 release, owner) The mod id is `lilliput_unbound` (was `gulliver_blocks`), the first public version is 1.0.0; commands, config file, jar names, system properties and log names follow, the Java packages (`gulliverblocks`) and the 1.x id (`gulliverblocks:`) stay. Notes from before this row use the old id | the mod was never public, so only test worlds break; after a release the id could not change any more |
| D541 | (R13 release) **No injection goes into a vanilla method that Sodium, Embeddium and their kin replace; the place that calls it is hooked.** Before 1.21.2 the lattice layers are drawn right after each `renderSectionLayer`/`renderChunkLayer` call in `LevelRenderer.renderLevel`, and the lattice pass sets up the layer's render state, vanilla's shader and its uniforms itself and puts the shader and textures back. From 1.21.10 to 26.2 they follow each `renderGroup` call in the main pass's lambda (Fabric 1.21.x knows it as `method_62214`), and before 26.2 the frame begins at `addMainPass`, not `prepareChunkRenders`. `scripts/check_mixins.py` fails on an injection into one of those methods (`REPLACED`) | Embeddium 1.0.15 overwrites `renderSectionLayer` on 1.21.1, so the hook at `ShaderInstance.clear()` inside it crashed the game at startup; a hook in a method cancelled at its head would draw nothing without a word. The call exists with and without these mods |
| D542 | (R13 release, owner's play-test) For a vehicle of another scale Lilliput's ride rule (D438) decides instead of Gulliver's "at most twice the vehicle's size" (`MixinGulliverRideR13G`, an optional hook into `gulliver.common.TinyMounts`) | Gulliver takes every boat and cart for size 1, so 4x and 8x players got into no boat at all; works with Gulliver 1.7.0 and 1.7.1 |
| D543 | (R13 release, owner's play-test) Vanilla's climb out of a fluid (room 0.6 of a block higher, lift 0.3) counts in the body's blocks for unframed bodies over size 1, the lift by the square root of the size | an 8x body never came out of an 8x pool; giants fall with the world's gravity, so the height a lift reaches grows with its square |
| D544 | (R13 release, owner's play-test) The mixin checker compares a callback's type with its method's return type; scaled buckets and lily pads answer an `InteractionResultHolder` on the client before 1.21.2 | a wrong type compiles, applies and passes every server test, and crashes the client at the first click (1/8 water bucket on 1.21.1); the player scenario now pours a bucket and puts a lily pad by the use key |

## 21. Testing: the Scale Equivalence Harness

Exactness is a claim, so it is tested by **differential simulation**: the same
scenario is run at scale 1 and at scale 2^k, and the results must match after
dividing lengths by 2^k.

### 21.1 Why it can be exact, not approximate

Frames and lattices scale by powers of two. Multiplying or dividing an IEEE-754
double by 2^k is exact (it only changes the exponent), and `floor(x / 2^k)` in
world units equals `floor(x')` in frame units. So a body's trajectory in frame
k is *bit-identical* to the same body's trajectory at scale 1, divided by 2^k —
as long as vanilla only ever compares positions with positions. The harness
asserts bit equality, not tolerance, and every mismatch is a bug (or a vanilla
use of absolute coordinates, which then gets an entry in Appendix A).

### 21.2 Block scenarios

Each scenario is a structure template plus a tick count. The harness stamps it
at lattice 0 in region A and at lattice k in region B (placing every block
through lattice placement), seeds both levels' block-tick and fluid-tick order
identically, runs N ticks, and compares block states, block-entity data
(position keys normalized) and pending ticks.

Catalogue (each at k = −3..+3): redstone clocks, comparator subtraction and
container reading, observer chains, 2×2 piston door, flying-machine (slime +
observer), TNT cannon timing (power per lattice), water flow distance, infinite
source, waterfall, lava + water products, bubble column, kelp, snow and ice,
leaf decay, copper weathering, farmland hydration, crop growth, furnace and
hopper chain throughput, brewing, composter, beehive production, sculk
detection, bell, note block, beacon pyramid, conduit frame, portal lighting.

Random ticks pick positions per section with a level-wide random, so their
*order* differs between levels. Random-tick scenarios (growth, decay, weather)
are therefore compared statistically: 200 seeded runs, the per-stage
distributions must agree (two-sample test, p > 0.01).

### 21.3 Body scenarios

A scripted body (a test mob driven by recorded inputs: forward, strafe, jump,
sneak, sprint, swim up/down, use ladder, open elytra) runs at size 1 in region A
and at size 2^k in the lattice-k copy in region B. Positions, velocities, pose,
on-ground and in-fluid flags are compared every tick (bit equality). Scenarios:
walk and sprint-jump parkour, step-up onto slabs, sneak edge stop, ladder,
scaffolding up and down, swimming laps, diving and drowning timer, bubble column
ride, soul sand + magma, honey slide, slime bounce, powder snow, cobweb, boat
over water and ice, minecart loop with powered rails, elytra glide, falling
onto hay (fall distance in frame), crawling under a trapdoor.

### 21.4 Seam scenarios

One scenario per row of table 12.4 and per family row of section 13 (e.g. "⅛
torch on a normal slab top", "⅛ fence joining a normal fence post", "normal
lever powering ⅛ wire through a port", "⅛ torch powering normal wire", "normal
stream flooding a ⅛ room", "⅛ waterfall off a normal table splitting air and
coalescing after", "⅛ lava next to a normal lake", "normal TNT next to a ⅛
village", "2× tree growing over normal grass", "giant sweeping a ⅛ house").

### 21.5 Invariants, items, network, client, load

- Ownership property test: 10^5 random split/join/place/remove/explode
  operations on a random octree; invariant checked after each; coalescing
  leaves no joinable split behind.
- Item laws: unit tests for every row of Appendix C; recipe wrapper against
  every vanilla recipe at every scale (mixed scales match nothing).
- Network: encode/decode round trip of every lattice packet equals the source.
- Client: headless client screenshots (Gulliver's self-test client and
  screenshot marker) of reference scenes at each scale compared to vanilla
  references rendered at scale 1 and scaled — R2.
- Save/load: every scenario saved, server restarted, compared.
- Load: 1,000,000 ⅛ blocks in a 64×64 area — tick time, memory, bandwidth
  within section 19's budgets; 100 framed bodies; a ⅛ flood over 32×32 normal
  blocks.
- Compatibility smoke: boots with Sodium, Iris, Create, JEI, EMI, Jade, FTB
  Chunks, Xaero's map; a modded block catalogue (every block of those mods
  placed at ⅛ and 2×, ticked 1,000 ticks, no exceptions).

All of it runs headless in CI like Gulliver's self-tests (`-Dgulliver_blocks.selftest=true`,
one PASS/FAIL line), on every target.

## 22. Roadmap

Each phase ends green on its tests before the next starts. Scope (owner,
2026-10-31): Minecraft 26.3 only, all of P0–P8 finished there before the owner
play-tests, with no intermediate play-test checkpoints; P9's ports wait until
the owner says so. Tests and harness stay exactly as specified. Sizes are
rough line counts.

| Phase | Builds | Exit criteria | Size |
|---|---|---|---|
| **P0 Foundation** ✅ | `LatticeLevel`, generated dimension types, coordinate maps, region index, chunk-ticket mirroring, save/load, `split`/`cover` markers, split/join/place/remove with coalescing, `/gulliver_blocks` debug commands (place at lattice, verify, stats) | ownership property test green; blocks placed by command at −3..+3 survive restart — **met 2026-10-31** | 3k |
| **P0b Range** ✅ | tiles of fine lattices keyed by (dimension, k, tile), seam bands with mirrored border rows and forwarded writes, pages where a fine lattice is taller than a level (5.3, 5.4) | the P0 tests and self-test pass with tiles; a block placed far beyond ±3.75M at 1/8 works; fluid and redstone scenarios across a tile seam match the same scenario inside a tile | 1.5k |
| **P1 See it** | client lattice levels, lattice chunk packets, `LatticeSectionCompiler`, transforms, block-entity renderers, culling across lattices, composed client light, outline and crumbling | golden images equal vanilla scaled (R2) | 4k |
| **P2 Seams** | slices and aggregates (shapes, occlusion, opacity, emission, surface, fluid), ports (neighbour + shape updates, redstone, comparators), light composition from the finer field (6.6), scale-aware world queries (6.8), sound and particle scaling | seam scenarios 21.4 for redstone, shapes, light green | 3.5k |
| **P3 Bodies** | Scale Frame (server and client prediction), Entity Window, fall/damage deferral, Gulliver 1.4 `ScaleFrame` and `ItemScale` APIs | body scenarios 21.3 bit-exact at −3..+3 (R5) | 3k |
| **P4 Hands** | lattice targeting and hit results, breaking (ratio law, chipping, sweeping), placing in frame, using blocks and menus, beds and respawn, Chisel, Lattice Wand | R6 scenarios; chipping a ⅛ tunnel; ⅛ bed respawn | 2.5k |
| **P5 Matter** | fluids across lattices (slice sources, flow-driven splitting, coalescing, conservation of non-renewables), buckets, entity export (drops, XP, mobs, falling blocks, projectiles, vehicles), explosions per lattice, pistons across scales (12.5), portals, escalation table | R4 and R9 scenarios | 4k |
| **P6 Things** | item scale component, rendering and badge, handling window and laws, portions, recipe wrapper, boundary stamping (menus, hoppers, Fabric Transfer API, NeoForge item handlers, drops; energy/fluid by volume through ports), Gulliver Press, creative tab, recipe viewer plugins | R7, R8, Appendix C tests | 3.5k |
| **P7 Life** | spawning per lattice with caps, path finding in frame, POI bridge (lightning rods, beds, workstations for ⅛ villagers) | ⅛ villages that work: ⅛ villagers claim ⅛ beds and workstations, ⅛ iron golems spawn | 1.5k |
| **P8 Ship** | Sodium/Iris/Jade/JEI/EMI/claims/map compat, Create compat, config screen, pages and lattices 1/16 and 1/32 by config (D35), 15 languages, 1.x migration, store page | compat smoke green; 1.x world converts; −4/−5 pass the P0 scenarios | 3.5k |
| **P9 Older versions** (waits for the owner) | ports to 26.2, 26.1, 1.21.x, 1.20.1 through the shared preprocessor | all targets green | 2k |

Total ≈ 32k lines. P0–P3 are the risky core and should be built first and
verified hardest; P4–P8 are wide but straightforward once frames and seams
exist.

**Code layout** (shared with Gulliver's conventions): `src/common` (all logic),
`src/{fabric,neoforge}` (loader glue), `versions/<mc>/<loader>` builds,
`gradle/gulliver.gradle`-style preprocessor, `scripts/selftest.sh`,
`scripts/check_mixins.py`, CI matrix. Packages: `lattice` (levels, maps,
ownership), `seam` (slices, aggregates, ports, light), `frame` (Scale Frame,
Entity Window), `interact` (targeting, breaking, placing, using), `matter`
(fluids across lattices, export, explosions, portals), `item` (component, laws,
portions, recipes, press, chisel), `client` (levels, mesher, renderers, net),
`compat`, `debug` (harness).

## 23. Honest limits

One, by the game's own limits:

1. **Largest block scale is 32×.** A 64× block is taller than the Overworld.

Things that are deliberate behaviour or planned work, not limits:

- **Random-tick order** at a scale is statistically identical to vanilla, not
  tick-for-tick: random ticks are random in vanilla too, and the harness
  compares their distributions (21.2).
- **Weather, time and biome** of scaled content are the real world's at that
  spot, by design (13): a ⅛ garden is in the same rain, night and biome as the
  world around it.
- **Renderer mods** (Sodium, Iris, Distant Horizons) are covered by the compat
  modules of 14.4, built in P8; the vanilla renderer is the reference.

The former limits on range, fine light, fluid sources, pistons, mod machines
and entities with custom movement are designed away: tiles (5.3, 5.4), light
from the finer field (6.6), conserving non-renewable fluids (6.5), pistons
across scales (12.5), boundary stamping (11.2) and scale-aware world queries
(6.8).

## 24. The start-tiny game (D241)

The owner's goal for survival: a player starts as a 1/8 Lilliputian in a world of
giants (a grass block is a cliff eight bodies high, a short grass plant a tree, a
puddle a lake, a normal zombie a boss), chips resources off giant blocks, crafts tools
and armor that fit, smelts in a 1/8 furnace, builds a tiny base, farms and redstone at
1/8, and progresses by growing (Gulliver) or by mastering tiny life. Every rule below
is judged by whether playing at 1/8 feels right and fun. Written 2026-12-10 (round 5),
after the client was made right at 1/8 (D242–D245, frames in R5 frames); built from
round 6 on.

### 24.1 Starting tiny (D246)

- **Gulliver's starter picker is the start** (Gulliver #32: the first join of a world
  offers Tiny 1/8, Normal 1 and Giant 8 by default). Lilliput adds no screen of its
  own. A tiny who picks 1/8 is in frame −3 from the first tick (D240 lifted by the
  client frame prediction), so it walks, jumps and swims exactly like a normal player in
  a world where normal blocks are 8× giants.
- Spawn: vanilla's world spawn and spawn search. A grass block top is a safe enough
  first stand for a tiny (falls off it are within Gulliver's tiny fall rules, 7.4). A
  generated "tiny camp" is not part of the first build: the first minutes should be the
  vanilla first minutes at 1/8, not a kit.
- Without Gulliver there are no tiny players (16.3); the game parts below need Gulliver.

### 24.2 The first hour is vanilla's first hour, at 1/8 (D247, D271)

The loop (11.1 same-scale recipes, 11.2 boundary stamping, D247 carrying, D271 no
carving: a tiny breaks a giant block whole, at 1/8 of vanilla's speed by the ratio law,
and carries one 1/8 item away):

| Vanilla first hour | At 1/8 |
|---|---|
| punch a tree: 3 s per log | break a giant log: about 24 s, one 1/8 log |
| planks, sticks, crafting table (2×2 grid) | the same from 1/8 logs, a 1/8 crafting table |
| wooden pickaxe, then stone | a 1/8 wooden pickaxe breaks giant stone (slowly) into one 1/8 cobblestone |
| furnace, coal, iron | 1/8 furnace from 1/8 cobblestone; 1/8 coal and raw iron from giant ores; smelting in the 1/8 furnace is vanilla's (boundary stamping) |

Open for round 6 (owner's call after play-test 2): whether breaking a giant block whole
at 1/8 of the speed for one 1/8 item is fun, or whether giant blocks should be tougher
(unbreakable by hand) or give more; the first-hour scenario (24.4) measures it.
| shelter for the night | a 1/8 hut; giant mobs can't follow through tiny gaps (vanilla collision and path finding at their own size) |

What the core does not cover yet and the first hour needs:

1. **Harvests too big to carry.** Blocks a tiny takes whole (not divisible: short
   grass, flowers, leaves, crops, sugar cane, berry bushes, mushrooms) drop items of the
   block's own scale, and a normal item is out of a tiny's handling window (r = 8 > 4,
   10.2): the tiny can't even pick up the seeds of the grass it cut. **Rule (D247):**
   when a body takes a block whole whose scale is above its handling window
   (q = block scale / body size > 4), the drops are stamped with the body's lattice
   instead, count unchanged: a tiny carries away what fits its hands, not 512 seeds.
   The same rule for loot of a mob the body killed (a tiny's kill of a normal cow gives
   1/8 beef and leather, not normal ones) and for shearing, milking and other item
   results of a tiny using an item on a giant mob. Bodies within the window keep the
   block's scale (a normal player mining a 1/8 log gets a 1/8 log).
2. **Interacting with giant mobs**: shearing a normal sheep, milking a normal cow,
   breeding: the use window of 12.2 (1/8 ≤ q ≤ 8) is extended to mobs with the drops
   rule above.
3. **Food**: a tiny eats 1/8 food (from chipped melons and pumpkins, 1/8 wheat from
   cut grass seeds grown on 1/8 farmland, 1/8 meat from D247). 10.3's "a tiny bites a
   normal apple" needs holding a normal apple (r = 8): settle with the D247 rule as the
   early path; portions stay for items within the window.

### 24.3 Growing and tiny mastery (D248)

- Growing is Gulliver's (its starter re-pick, commands, its size items). Lilliput's part
  is that growing changes nothing by hand: the frame follows the size (7.2), held items
  follow the laws (a 1/8 pickaxe in a 1/4 hand: r = 1/2, still a tool, half speed and
  four times the wear), armor that no longer fits (outside 2^(±½)) must be made again at
  the new scale or pressed up (the Gulliver Press, 11.4). So each growth step is a small
  re-tooling, the progression the owner described.
- Tiny mastery: a 1/8 village (P7 villagers work at 1/8 when a tiny builds one: beds,
  bells, workstations, farmers, golems are verified), 1/8 redstone and farms at vanilla
  timings. Natural tiny content in the world (generated 1/8 villages, caves, mobs in
  normal terrain) is a later phase with its own design ("a world of tinies"); it is not
  needed for the first hour.

### 24.4 How it is checked (D249)

A client scenario plays the first hour at 1/8 with a real player and vanilla's inputs
(like `scripts/playtest.sh`): break a giant log, craft planks and a crafting table in the
2×2 grid, place it, craft a pickaxe at the 1/8 table, break stone, craft and fill a 1/8
furnace, smelt; cut grass for seeds, till and plant. Pass: every step works, takes
vanilla's time within one tick per action, and nothing produced is out of the tiny's
handling window. The same scenario at size 1 in a normal world is the reference.

### 24.5 Build order (round 6)

1. R5 frames merged and verified (a tiny moves exactly; the 1/8 pond swims).
2. D247 (harvests, loot, shearing and milking at the body's scale) with self-test checks.
3. The first-hour scenario (24.4); fix what it finds.
4. Mob interactions at q up to 8 (24.2 item 2).
5. Design "a world of tinies" (natural 1/8 content) as its own section before building.

## 25. The Lattice Wand, holding and the Press (owner, play-test 4; build in round 6)

### 25.1 One Lattice Wand: a builder's wand that grows with you (D303, replaces D300)

The owner (play-test 4): place blocks with the wand instead of resizing placed ones; one
wand, no tiers; resizing yourself and mobs with charges that recharge, more and faster the
longer the wand is with you.

- **Size dial**: sneak + scroll picks a size, by default the holder's own, then steps up or
  down within the enabled lattices; the action bar shows it ("Placing at 1/8 · 1,536 left").
  Placing, Shrink/Grow Me and mob resizing all use it.
- **Load**: in the inventory, a stack of blocks clicked onto the wand goes in (bundle-like),
  one block type at a time, stored as **volume** in 1/8-block units (normal 512, 1/2 64,
  2x 4,096, 8x 262,144); scaled stacks load by their own volume. Only simple one-cell blocks
  without block entities (stone, planks, wool, glass, dirt...); containers, doors, beds stay items.
- **Place**: use on a block face places one block of the loaded type at the dial's size at the
  clicked spot, taking its volume (one normal block = 8 half or 512 tiny ones; 8 normal = one
  2x). Not enough volume or room: nothing happens and the action bar says why.
- **Unload**: use on the wand in the inventory takes the volume out as items at the size dial's
  size (D400; at most the biggest size the holder can carry, D310/D318; creative exempt); a remainder stays. This is the pocket press.
- Volume is conserved: nothing is created; a tiny breaking a giant block still carries only one
  1/8 item away (D247), so giant terrain is no free supply.
- **Living things, with charges**: sneak + use in the air moves the holder one step toward the
  dial's size through Gulliver (4 charges per step); use on a mob resizes it one step toward the
  dial (2 per step). Only with Gulliver installed.
- **Bond**: the wand bonds to the first player who holds it. While in that player's inventory its
  capacity grows from 16 charges (a fresh wand shrinks you from 1 to 1/8: three steps, 12) by 1 per
  minute carried up to 256 (about four hours), and its recharge from 1 charge per 10 seconds to 1
  per second along the same bond time (owner: the first numbers were far too low). In other hands it uses what it has but doesn't grow or recharge.
  Death keeps the bond. An empty wand never breaks. It is always its holder's size (D284);
  recipe one dirt.
- Gone: resizing placed blocks as objects (D126, D283) and the tiers (D300).
- **Look (D304)**: a 3D item model, no flat sprite. The tip is three nested cubes (the lattice:
  1/8 in 1/2 in normal) turning slowly at different speeds; the innermost shows the loaded block's
  texture (a clear crystal when empty); the cube of the dial's size glows. The shaft is pale wood
  with fine measuring-rod ticks (Gulliver measured by the Lilliputians); a thin glowing band spirals
  up it as the bond grows, shimmering while charges refill. Placing pulses the cubes once; resizing
  yourself or a mob sends a soft swirl of tiny cubes.
  Built (play-test 5): the 3D model without the animations: two nested wire lattices at the tip
  (the outer along the shaft, the inner on its corner), a core in the loaded block's map colour
  (a clear crystal when empty), dim while recharging and bright and glowing when full (custom
  model data: flag 0 full, colour 0 core), pale shaft with measuring ticks, bond band, brass
  collar. Not built: turning cubes, the dial's glowing cube, the placing pulse and resize swirl
  (they need a special item renderer).

### 25.2 What a tiny can hold; paper (D301)

The owner (play-test 4): "when tiny, you shouldn't be able to hold anything above size 1
items/blocks, or it looks broken" and "paper should only work when it is bigger than you,
like a 0.125 player holding size-1 paper as in normal Gulliver". So for bodies smaller than normal
the handling window (10.2, 12.1) becomes: items up to normal size, and an item bigger than the
body but no bigger than normal works as a normal item does with Gulliver alone (ratio 1: no
damage/cooldown/wear bonus, eaten in vanilla's time); 2x/4x/8x items can't be held and aren't drawn
in the hand. Normal and bigger bodies keep the window of 10.2. Built (HandlingLaw.effective). Gulliver's item rules that need a *bigger*
item (the paper glider, lily-pad raft, grapple) take the item's scale: they work when the
item is at least Gulliver's threshold bigger than the body (paper glides a 1/8 player when
it is normal paper, not 1/8 paper); this needs Gulliver to read the item scale
(`gulliver.api.ItemScale`, 16.1). A tool bigger than the body mines and fights with
Gulliver's tiny penalty, as with Gulliver alone. Built for paper (D308, Gulliver 157e76c): it glides while
its scale is bigger than its holder's size; the raft and grapple keep Gulliver's own rules.

### 25.3 The Gulliver Press, its own look (D302)

The Press (iron, a piston, an amethyst shard) converts a stack between neighbouring
scales at constant volume, one item a second, with redstone power; use toggles the mode.
It gets its own model: a small hydraulic press, base plate and a ram that stamps down for
each conversion (block-entity animation), a hiss and thunk, a puff of particles.
Built (play-test 5, D309): a 3D block model without a block entity: iron body with an anvil die
plate on top (the items lie there), an arch over the plate (two columns, a crossbeam) and a ram;
for each conversion the ram stamps down onto the plate for 4 ticks (block state `stamping`), with a
piston hiss, a soft anvil thunk and a puff over the plate. A lamp on the crossbeam shows the mode
(amethyst: shrink, copper: grow) and lights up while powered. The arch is outlined but not solid.

## Appendix A — Scale Frame method list

Runs inside the body's frame (lengths and velocities in lattice units, level =
lattice level view). Names are 26.2 Mojang names.

- `Entity.move` (whole: `collide`, `collideBoundingBox`, step-up,
  `maybeBackOffFromEdge`, `checkFallDamage`, `applyEffectsFromBlocks` /
  `checkInsideBlocks`, `playStepSound`, `tryCheckInsideBlocks`, `stepOn`
  dispatch, `getBlockSpeedFactor`, `getBlockJumpFactor`, `setOnGroundWithMovement`,
  `checkSupportingBlock`)
- `Entity.updateInWaterStateAndDoFluidPushing`, `updateFluidHeightAndDoFluidPushing`,
  `updateSwimming`, `updateFluidOnEyes`, `isInWall`, `isFree`,
  `getOnPos`, `getBlockPosBelowThatAffectsMyMovement`, `isSupportedBy`,
  `canSpawnSprintParticle`/`spawnSprintParticle`
- `LivingEntity.travel` and its branches (`travelInFluid`, `travelInAir`,
  `travelFallFlying`, `handleRelativeFrictionAndCalculateMovement`,
  `getFrictionInfluencedSpeed`), `jumpFromGround`, `jumpInLiquid`,
  `goDownInWater`, `onClimbable`, `handleOnClimbable`, powder-snow freezing
  (`isInPowderSnow`, `wasInPowderSnow`, freeze ticks), `updateFallFlying`
- `Player.updatePlayerPose`, `canPlayerFitWithinBlocksAndEntitiesWhenCrouching`,
  `maybeBackOffFromEdge`, `checkMovementStatistics` (statistics are converted
  back to world distance)
- `Boat.tick` physics (`getStatus`, `floatBoat`, `getWaterLevelAbove`,
  `checkInWater`, `isUnderwater`, `getGroundFriction`), `AbstractMinecart`
  rail movement, `AbstractArrow` block hits, `FallingBlockEntity.tick` landing,
  `ItemEntity` and `ExperienceOrb` fluid floating
- Client: `LocalPlayer.aiStep` movement prediction, `LocalPlayer` suffocation
  push-out (`moveTowardsClosestSpace`), camera fluid/in-wall checks

Deferred to after the frame (recorded inside, applied outside in world units
with Gulliver's body rules): `causeFallDamage`, `hurt` from blocks (cactus,
berry bush, magma, campfire, fire, lava, powder snow freezing, suffocation),
`setRemainingFireTicks`, statistics, advancements, game events (vibrations are
emitted at the world position).

Never inside: AI goal selection and target finding, `PathNavigation` tick
(paths are computed in frame, followed in world units, 7.6), entity pushing,
tracking and network, inventories and menus.

## Appendix B — Escalation table

When code in one lattice writes into a cell owned by another. Δ = how many
lattice steps the owner is coarser (Δ > 0) or finer (Δ < 0); a = 4^(−Δ) (face
area ratio), v = 8^(−Δ) (volume ratio).

| Writer (finer, Δ > 0) | Into a cover of | Result |
|---|---|---|
| fire spread, lava ignition | a flammable owner | owner catches fire at its lattice with chance × a |
| fluid flow | an owner with empty collision that fluids can replace (grass, flowers) | fluid passes through the cover's volume (the cover holds the fine fluid); the owner is not washed away |
| taking fluid (bucket, flow pulling a source) | a coarse non-renewable source | the source is consumed: split into its fine sources, the taken one removed (6.5) |
| fluid flow | anything else | refused (the slice is solid) |
| piston | any | the coarser block is immovable for the finer piston (12.5) |
| piston pushing fine blocks into a cover of coarse air | coarse air | the air splits to make room (12.5) |
| growth, placement, feature generation | any | refused |
| bone meal (finer item on a coarser plant) | a growable owner | applies with chance × v |
| falling block landing | any | lands on the slice (no write) |
| farmland trample, turtle egg trample | the owner | the owner's own `fallOn` with the body's world fall distance and Gulliver's rules |
| explosion | any | handled per lattice (8.5), never by escalation |

| Writer (coarser, Δ < 0) | Into a split cell | Result |
|---|---|---|
| fire spread | a split with flammable children | burn odds = volume-weighted mean of the children's; on success the fine children on that face get fine fire in front of them |
| fluid flow | any | refused (the fine side floods through slices instead, 6.5) |
| piston | any | the split cell moves as a rigid group, counted by filled volume; immovable if anything inside is (12.5) |
| placement, growth | any | refused unless the subtree is all air (then it has already coalesced) |
| mob griefing (endermen, ravagers, silverfish, withers) | any | refused (giant mobs sweep through Gulliver's rules, 9.2) |
| lightning | the column's top owner | strikes the topmost real content at that point, fire placed in its lattice; lightning rods in lattice levels are found through the POI bridge |

## Appendix C — Item law numbers

`r = item scale / user size`. Damage and knockback ×r; cooldown ×r (r ≥ 1) or
×√r (r < 1, at least ¼); wear ×r^(−2); draw time ×r; dose D = r³.

| r | Hold / use | Damage | Attack speed | Wear per use | Draw time | Dose |
|---|---|---|---|---|---|---|
| 1/32 | hold only (a crumb) | — | — | — | — | 1/32768 |
| 1/16 | yes | ×0.0625 | ×4 | ×256 | ×0.0625 | 1/4096 |
| 1/8 | yes | ×0.125 | ×2.83 | ×64 | ×0.125 | 1/512 |
| 1/4 | yes | ×0.25 | ×2 | ×16 | ×0.25 | 1/64 |
| 1/2 | yes | ×0.5 | ×1.41 | ×4 | ×0.5 | 1/8 |
| 1 | yes | vanilla | vanilla | vanilla | vanilla | 1 |
| 2 | both hands | ×2 | ×0.5 | ×0.25 | ×2 | 8 |
| 4 | both hands, move ×0.7 | ×4 | ×0.25 | ×0.0625 | ×4 | 64 |
| 8 and more | cannot hold | — | — | — | — | 512 (sips only from a placed container) |

Gulliver's own size-gap rule (attacker size vs target size) multiplies on top of
the damage and knockback columns, exactly as it does today.
