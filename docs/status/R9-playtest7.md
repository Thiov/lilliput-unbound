# Round 9 — the self-test light race and the owner's play-test 7 findings (2026-12-11)

Decisions D402–D404 (DESIGN.md section 20), self-test part 32 (`debug/SelfTestR9.java`).

## The light race (D402)

`MissingPaletteEntryException` on the light thread (Fabric, ~3 of a dozen runs): the stack is vanilla's own
`BlockLightEngine.checkNode → LightEngine.getState → ProtoChunk.getBlockState`, no Lilliput frame. The engine reads
chunks from INITIALIZE_LIGHT's parent (FEATURES) on, while a neighbour's FEATURES step still writes one chunk out
(`ChunkPyramid`: FEATURES has write radius 1, LIGHT needs only INITIALIZE_LIGHT at radius 1). A write that adds a
palette entry stores the new index and grows `LinearPalette.size`; on the Mac's ARM CPU the reader can see the index
first. The light task dies, the chunk never gets its light status, and the self-test's forcing tick
(`setChunkForced`) waits for it forever (the 11:59 crash report: `SelfTestP3Gaps.build → forceArea`).

Searched for a Lilliput caller that touches unfinished chunks: every direct section access (`LevelCellStore`,
`LatticeWorld.copyChunk`, `LatticeSpawner`) is on full `LevelChunk`s; `LightView.stored` only reads; the light batches
(`LightView.changed`) already take only `getChunkNow` chunks (P5); lattice levels are void flat levels without
features. So the race is vanilla's, made likely by forcing many chunks of normal terrain in one tick.

Fix: `MixinLightEngineView` redirects the engine's block read; a torn read is read again after a full fence
(`seam/TornReads`, up to 256 times, then air). Only the cell being written reads the new index, and its write queues its
own light check. The self-test logs `selftest torn light reads repeated (D402): n` at the end. JUnit: `TornReadsTest`.

## Play-test 7 (owner, 2026-12-11)

| # | Report | Cause | Fix | Station (part 32) |
|---|---|---|---|---|
| 1 | Scaled pressure plates don't work properly | A lattice plate counted only bodies of its own lattice (D145), and markers didn't forward `entityInside` to plates (`Contact.effect` → NONE): a normal or Gulliver-sized player on a 1/8 or 2x plate never pressed it | D403: plates pressed across scales by weight (body ≥ 0.3 × plate size, Gulliver's tiny threshold relative to the plate); forwarded from markers, counted alike at the press and the re-check (`EntityWindow.detectPlate`) | a normal pig presses a 1/8 stone plate and it comes up after the pig leaves; a 1/16 pig presses one, a 1/64 pig doesn't |
| 2 | Scaled mobs have a wrongly scaled attack range | `Mob.isWithinMeleeAttackRange` widens the box by a fixed 0.83 blocks (or the weapon's range); neither mod scaled it | D404: both ranges times the mob's size (`MixinMobReachR9`) | a 1/8 zombie doesn't reach a pig half a block past its box, a normal one does, an 8x one reaches two blocks past it |
| 3 | Scaled bows and projectiles don't work properly | not reproduced yet: need the owner's details (who shoots, which sizes, what goes wrong) | — | — |

## Verification (main, 2026-12-11)

- quickcheck OK on both loaders (incl. `TornReadsTest`, the static mixin checker).
- Baseline (a second checkout with part 32 but none of the fixes): the 1/8 and 8x reach stations and the normal pig
  on the 1/8 plate fail, so the stations see the reports; with the fixes all nine pass.
- Server self-test: **1176 + 73, zero failures, on Fabric and on NeoForge** (part 32 included; P3 rest's plate and
  detector stations unchanged); **1218 + 73 with the Gulliver jar (7c50244) on Fabric**. Torn light reads in these runs: 0 (the race stays rare; it now can't hang a run).

## Open

- Bows and projectiles (report 3): which case? By design (D345) a 1/8 arrow from a 1/8 bow flies a 1/8 arc (an eighth
  of the range), a normal arrow from a tiny player flies the normal arc.
- Detector rails, tripwires and buttons keep D145 (only bodies of their lattice). Plates count every world body (lattice
  mobs are world bodies with a frame state), so a 1/8 mob is weighed on a 1/2 plate too (0.125 < 0.15: too light).
- Not run on a client: a player's own press of a scaled plate (the server decides; the plate's look follows its state).
- D404 scales only melee reach; ranged attack distances (skeletons' 15 blocks) and follow range are Gulliver's.
- Gulliver alone still has the fixed mob reach (its own fix would make Lilliput's redirect stand aside).
