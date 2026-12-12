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
| 4 | (owner's question) Are scaled arrows stuck in a body drawn at their size? | No: vanilla syncs only a count, the client drew every stuck arrow normal-sized | D406: the server keeps each stuck arrow's lattice in order and tells the client, which draws each at its size next to the body | player scenario: a 1/8 arrow, then a normal one, stick in a normal player at 1/8 and 1 of a normal arrow's proportion, in a 1/8 player at 1 and Gulliver's cap 2 |
| 6 | (owner's idea) Scaled chests should hold their own size or smaller, nothing bigger | D29 made containers hold exactly their own scale | D408 (owner: "storage only"): chests, barrels and shulker boxes take smaller stacks through their menus and keep each stack's scale; hoppers, pipes and machines stay exact | part 32: a 1/2 chest takes 1/8 and 1/2 diamonds, refuses normal ones, keeps the 1/8 ones 1/8 through a restart, its hopper doesn't take them, a 1/2 furnace stays exact, a normal dirt comes back plain from a 2x chest, a normal chest takes 1/8 and refuses 2x; P6 and R4T's world chest and shulker box stations updated |
| 3 | Scaled bows and projectiles don't work properly; at 1/8 with a 1/8 bow "I didn't see the projectile" and "the path it took seemed so weird" | Two: Gulliver made a 1/8 body's draw 8x slower (full power after 160 ticks) although the bow was its own size, so 20 ticks gave ~15 % power, and the frame made that 1/8 speed: the server's arrow flew 0.26 blocks and lay at the feet; and the client gave scaled projectiles vanilla's world gravity, eight times too steep, until the server's next position update | D405: Gulliver's bow, crossbow and trident draw by the holder's size next to the weapon (`GulliverEnvoy.sizeNextTo`; Gulliver alone unchanged); the client's gravity of a projectile of lattice k is vanilla's times 2^k (`MixinProjectileGravityR9`) | player scenario (client, with Gulliver): "size 1: shoot a normal bow" (vanilla reference), "size 1: shoot a 1/8 bow", "1/8: shoot a 1/8 bow", "... crossbow", "throw a 1/8 trident": seen within 3 ticks at its size (vanilla: 2), in view its first 8 ticks, client height within 1 own block of the server's path (vanilla's packet timing costs up to ~0.8); before the fix the 1/8 bow's arrow flew 0.26 blocks and lay 76 deg below the view |

## Verification (main, 2026-12-11)

- quickcheck OK on both loaders (incl. `TornReadsTest`, the static mixin checker).
- Baseline (a second checkout with part 32 but none of the fixes): the 1/8 and 8x reach stations and the normal pig
  on the 1/8 plate fail, so the stations see the reports; with the fixes all nine pass.
- Player scenario with the Gulliver working-tree jar: the six shot stations pass; the full scenario 40/41 with the known
  drop-offset flake on "1/8: pick a normal poppy" (passes alone).
- After the storage rule (D408): server self-test **1185 + 74, zero failures, on Fabric and NeoForge**; **1227 + 74 with Gulliver c288869** (one earlier run under heavy load failed "R6 entities: a normal body's normal boat is vanilla's": the boat item's use was refused, a 1/8 boat placed just before on the same water in the way; passes on rerun).
- After the bow, stuck-arrow and knockback-station work: server self-test **1177 + 73 on Fabric and NeoForge**, **1219 + 73 with the Gulliver working-tree jar** (P6's 2x crossbow now charges in 50 ticks with Gulliver, D405); player scenario's six shot and two stuck-arrow stations pass.
- Server self-test (first push): **1176 + 73, zero failures, on Fabric and on NeoForge** (part 32 included; P3 rest's plate and
  detector stations unchanged); **1218 + 73 with the Gulliver jar (7c50244) on Fabric**. Torn light reads in these runs: 0 (the race stays rare; it now can't hang a run).

## Open

- **Normal water doesn't flow into an open 1/8 channel beside it** (video finding, confirmed by part 32: 0 of 36 cells,
  in both orders, with and without Gulliver; logged as `selftest open R9`, not checked). DESIGN 6.5 says the coarse
  water's slices should act as fine sources. Waking fluid-presenting covers in `LatticeMarkerBlock.onPlace` didn't make
  it flow and broke R6's bobber station (reverted): the slices beside the channel are probably the view of air
  (`LatticeWorld.viewOfAir`), never written, so nothing schedules their fluid tick. The store text no longer claims it.
- Other video findings: a 1/8 skeleton does shoot a 1/8 golem by its own AI (part 32; the video's golem was
  invulnerable, which vanilla never targets); a 1/8 body may pick up a normal item (R6 station; the video's player
  never touched it); a 1/8 player's use key on a 1/8 floor lever is not checked on a client yet.

- An ownerless scaled arrow (a dispenser's) hitting a Gulliver-sized body: D378 corrects only a living shooter's factor, so Gulliver's no-attacker rule (a light body thrown up to 3x) stays; the stuck-arrow station found a 1/8 player thrown ten blocks by an ownerless 1/8 arrow. Part 32 now checks D378 for a normal pig (an eighth of a normal arrow's push).
- The R6 notes' open list is partly out of date: round 7 (D378) built projectile knockback, Punch, pearls' endermites and damage, and the trident's loyalty pull at scale.
- Projectiles' other client-side motion that isn't gravity: a firework's added climb (0.04 a tick) and the fishing
  bobber's float are vanilla's world values on the client (the server's frame scales them).
- Gulliver's half of D405 is on Gulliver's main (c288869, owner's go; unreleased like the APIs). Its checks: quickcheck on its 8 targets, the 26.3 NeoForge build and its 26.3 server self-test.
- Stuck arrows (D406) are built; only the size each is drawn at is checked (the station reads the client's per-arrow
  size, not a picture). Bee stingers keep vanilla's count only (a bee's size isn't an item's).
- Detector rails, tripwires and buttons keep D145 (only bodies of their lattice). Plates count every world body (lattice
  mobs are world bodies with a frame state), so a 1/8 mob is weighed on a 1/2 plate too (0.125 < 0.15: too light).
- Not run on a client: a player's own press of a scaled plate (the server decides; the plate's look follows its state).
- D404 scales only melee reach; ranged attack distances (skeletons' 15 blocks) and follow range are Gulliver's.
- Gulliver alone still has the fixed mob reach (its own fix would make Lilliput's redirect stand aside).
