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
| 3 | Scaled bows and projectiles don't work properly; at 1/8 with a 1/8 bow "I didn't see the projectile" and "the path it took seemed so weird" | Two: Gulliver made a 1/8 body's draw 8x slower (full power after 160 ticks) although the bow was its own size, so 20 ticks gave ~15 % power, and the frame made that 1/8 speed: the server's arrow flew 0.26 blocks and lay at the feet; and the client gave scaled projectiles vanilla's world gravity, eight times too steep, until the server's next position update | D405: Gulliver's bow, crossbow and trident draw by the holder's size next to the weapon (`GulliverEnvoy.sizeNextTo`; Gulliver alone unchanged); the client's gravity of a projectile of lattice k is vanilla's times 2^k (`MixinProjectileGravityR9`) | player scenario (client, with Gulliver): "size 1: shoot a normal bow" (vanilla reference), "size 1: shoot a 1/8 bow", "1/8: shoot a 1/8 bow", "... crossbow", "throw a 1/8 trident": seen within 3 ticks at its size (vanilla: 2), in view its first 8 ticks, client height within 1 own block of the server's path (vanilla's packet timing costs up to ~0.8); before the fix the 1/8 bow's arrow flew 0.26 blocks and lay 76 deg below the view |

## Verification (main, 2026-12-11)

- quickcheck OK on both loaders (incl. `TornReadsTest`, the static mixin checker).
- Baseline (a second checkout with part 32 but none of the fixes): the 1/8 and 8x reach stations and the normal pig
  on the 1/8 plate fail, so the stations see the reports; with the fixes all nine pass.
- Player scenario with the Gulliver working-tree jar: the six shot stations pass; the full scenario 40/41 with the known
  drop-offset flake on "1/8: pick a normal poppy" (passes alone).
- Server self-test: **1176 + 73, zero failures, on Fabric and on NeoForge** (part 32 included; P3 rest's plate and
  detector stations unchanged); **1218 + 73 with the Gulliver jar (7c50244) on Fabric**. Torn light reads in these runs: 0 (the race stays rare; it now can't hang a run).

## Open

- Projectiles' other client-side motion that isn't gravity: a firework's added climb (0.04 a tick) and the fishing
  bobber's float are vanilla's world values on the client (the server's frame scales them).
- **Gulliver's half of D405 is not committed**: the four mixins and CHANGELOG.md in `gulliver-fabric-main` are changed
  in its working tree (quickcheck on its 8 targets, the 26.3 NeoForge build and its 26.3 server self-test pass); pushing
  to Gulliver's main waits for the owner's go. The play-test Gulliver jars are built from that working tree.
- Stuck arrows: a body only keeps vanilla's arrow count, so a 1/8 arrow stuck in a normal player is drawn at normal size
  (Gulliver #35 draws each at its "own size", which without item scales is normal). Needs the server to remember each
  stuck arrow's lattice and the client's `StuckInBodyLayer` to draw each at it (mobs show no stuck arrows in vanilla).
- Detector rails, tripwires and buttons keep D145 (only bodies of their lattice). Plates count every world body (lattice
  mobs are world bodies with a frame state), so a 1/8 mob is weighed on a 1/2 plate too (0.125 < 0.15: too light).
- Not run on a client: a player's own press of a scaled plate (the server decides; the plate's look follows its state).
- D404 scales only melee reach; ranged attack distances (skeletons' 15 blocks) and follow range are Gulliver's.
- Gulliver alone still has the fixed mob reach (its own fix would make Lilliput's redirect stand aside).
