# R13 rest: particles' children, contact a player feels, pitch, brushing, steered mounts (D530–D534, self-test part 38)

Round 13, the last package. Branch `r13-rest`. `GB/` = `src/common/java/gulliverblocks/`.

## What was wrong, the cause, the fix

| Finding | Cause | Fix |
|---|---|---|
| A drop under 1/8 water hung small, but fell and splashed at normal size; the smoke of a 1/8 lava ember was normal (R12-gallery) | only particles made while `ClientLatticeLevel.particleScale` was set were scaled; a particle makes its successors later, in its own tick | D530: particles of lattice blocks go through `GB/client/ScaledParticles` (D379's frames), which a particle keeps and hands on |
| A 1/8 lava ember jumped as high as a normal one; a 1/8 block's crumbs fell at normal gravity; a note's colour changed with the block's size | only the speed handed over was scaled, not the one vanilla's constructor sets, nor gravity; a note's "speed" is its colour | D530: speeds stay vanilla's numbers, what a particle *moves* by is times its size (`MixinParticleMoveR13`) |
| A player walked through 1/2 and 2x cobwebs, powder snow and berry bushes at full speed and fell along 2x honey | the contact ran on the server only, and a player's movement is its client's | D531: `GB/family/Contact` runs the four contacts that move a body on the client's cells too (`ClientFrames.behind`) |
| A 1/8 or 8x note block lost its tune for a normal player | vanilla's sound engine clamps every pitch to 0.5–2 | D532 (the design of D398) |
| A brush did nothing on suspicious sand or gravel of another scale | each tick of a brush looks for its block with a ray in the world, where a scaled block is a marker | D533 (the design of D399): `GB/matter/Brushing`, `GB/client/ClientBrushing` |

**No correction was ever counted for the contacts**, before or after: the server allows a quarter of a block of difference
a tick and took the client's unslowed steps. So the number to compare is how far the player gets, not the corrections.

## Decisions

| # | Decision | Why |
|---|---|---|
| D530 | A particle of size s keeps s and hands it on; each particle of a lattice is anchored where it is made; speed, gravity, wind and drag stay vanilla's numbers and the move is times s. Only portal, enchanting, vault and ominous spawner particles, which follow a path instead of moving, carry a scaled speed (portal's one-block rise is the portal's block). `MixinParticleEngineScaleR5` and `particleScale` are gone | one mechanism for lattices, projectiles and explosions. Scaling the move instead of the speed keeps constants vanilla adds in a tick (cherry leaves' wind) in proportion, and a child gets its parent's speed once, not squared |
| D531 | The client runs cobwebs, powder snow, berry bushes and honey of other scales by the same size rules (D368), with vanilla's numbers; harm, freezing and everything else stay the server's | these four only change how a body moves, and that is the client's to decide |
| D532 | A lattice's sound whose pitch for a listener is outside 0.5–2 goes as `EffectPayloads.Sound` (vanilla's packet inside); sounds made for a lattice are clamped to 1/8–8 instead. The mark is on the sound instance, set when it is made (`GB/client/WidePitch`), not in a weak set as D398 had it | entity-bound and delayed sounds keep it without bookkeeping; every other sound keeps vanilla's clamp, vanilla asks for 3.4 itself and counts on it |
| D533 | A brush works in the lattice of the block it was started on, whatever its own scale; the wear and the find (of the sand's scale) are vanilla's | a brush moves no matter, so "the finer of item and block" (D151) doesn't fit: a normal brush on 2x sand would have brushed a cover |
| D534 | Steered living mounts get player-scenario stations, no server speed check | see "Dropped" |

## Dropped

- **Dust connections predicted on markers**: only the placing player can see a difference, for one round trip to the
  server, as one arm of one dust. Not noticeable in play.
- **A server speed check for steered living mounts**: an honest player never notices it, and a limit that is slightly off
  would pull honest riders back. The stations were the useful half: the client prediction of D380 had never been run
  with a living mount.

## Checks

- Item check (`GB/client/ItemCheck`; `GB_ITEMCHECK_ONLY=particles` runs only these): a drop three blocks of its size above
  the floor hangs, falls and splashes, embers fly and smoke, at size 1, 1/8 and 2x; the pitch the engine plays for notes of
  1/8 and 8x blocks, by the client's own call and by the payload; brushing 1/8 sand with the use key held.
- Player scenario: "contact: ..." (cobwebs, powder snow, bushes, honey of lattices 0, -1, 1, and once with the client's
  contact switched off) and "steer a 1/8 horse", "steer a 2x horse".
- Self-test part 38 (`GB/debug/SelfTestR13Rest`): which packet a note of a 1/8, 1/2 and 8x block goes out as; brushing 1/8
  and 2x suspicious sand from start to find.

**They fail without the change.** Item check with the new code switched off (children unscaled, vanilla's clamp, no brush
session), 26.3 Fabric: 26 ok, 14 FAIL. The 1/8 drop falls at size 0.142 (0.023 with it) in 5 ticks instead of 11, ember
smoke is 8 times too big, notes stop at 0.5 and 2.0, the sand stays suspicious; every size-1 station is green. Without the
client's contact the player gets to x 6.97 in 1/2 cobwebs, with it to 2.35, as in normal ones.

## Verification

Run on 2026-12-13, Gulliver 1.7.1 on the client runs' classpath except where noted.

| Check | Result |
|---|---|
| `selftest.sh` 26.3 Fabric, 26.3 NeoForge, 1.21.1 Forge, 1.20.1 Forge (after it only station and script files changed) | PASS in both phases: 1387 ok / 0 FAIL placed and 81 ok / 0 FAIL after the restart on each; part 38: 11 ok |
| `itemcheck.sh` 26.3 Fabric / 1.21.1 Fabric, all stations | PASS, 124 ok / PASS, 132 ok |
| `itemcheck.sh` 26.3 Fabric, new code switched off, no Gulliver | 26 ok, 14 FAIL (see above) |
| `playtest.sh` 26.3 Fabric, all 91 checks | 89 ok, 2 FAIL, both the stations' own mistakes; corrected, then "steer" alone: PASS, 5 ok |
| `playtest.sh` 1.21.1 Fabric, all 89 checks | 81 ok, 8 FAIL: see below |
| `quickcheck.sh` | all 21 targets OK (build, JUnit, mixin check); while it ran, the player scenario's stations changed once more (compiled again on 26.3 and 1.21.1 Fabric only) |

What failed on the way, and why:

- The first full scenario (26.3: 56 ok, 35 FAIL) was the 2x horse station's fault: the horse ran off the end of the lane
  and took the player into the void, every later station met a dead player. It stops after six of its blocks now.
- The 1/8 horse station put the player too far away, then inside the still normal horse. The 1/8 boat on normal water
  expected the surface at a full block (the same line as `r13-client` 86ab340).
- "The splash rose 0.71" was a wrong limit (0.6) in the item check: vanilla's fastest splash (0.3 a tick, gravity 0.04,
  drag 0.98) rises 0.902. A normal particle takes none of the new paths: its size is 1 and no frame is open.
- "Mine a 2x stone with a pickaxe" failed twice with "no drop" (once on 26.3, once on 1.21.1) and passed in the other runs.
  In both failures the drop flew sideways at 0.091 or more a tick, in the passing runs looked at 0.078 or less; it lands
  about where the lane ends, so it most likely slides into the void before the station looks. Not proven, station unchanged.

1.21.1's eight: the 1/8 horse (fixed, passes), three "stand on a boat" stations (they fail on `r13-client` too, which works
on them), "1/8: a 1/8 arrow, then a normal one" (fails on this branch's base ce4475e too: the arrow throws the 1/8 body
off the lane), and three normal drops that rose 0.064 instead of 0.224. That last one is not settled:
see "A drop that is put back" below.

### A drop that is put back (1.21.1, open)

In some sessions on 1.21.1 a normal drop (and scaled ones while strafing) rises 0.064 on the client instead of 0.224. Its
speeds are vanilla's tick by tick (0.157, 0.114, 0.073 ...) in every trace; once, at age 2, its place is set back by
exactly the first tick's 0.157, as when the server's first position packet arrives after the client's first tick of the
drop. Nothing in this package runs for a normal block's drop: no mixin on items, entities' movement, trackers or ticks.

But it was only seen with this package, so it is written down as a question, not as a flake:

| 1.21.1 Fabric, sessions in order | this branch, low / drops | base ce4475e, low / drops |
|---|---|---|
| full scenario | 5 / 9 | not run |
| "normal dirt", "normal poppy", arrows | 2 / 3 | 0 / 3 |
| the same plus 1/2 and 1/8 dirt, twice | 0 / 5, 1 / 5 | 0 / 5, 0 / 5 |
| all ten mining stations | 0 / 10 | 0 / 10, 0 / 10 |
| this branch's code in the base's folder, ten stations, twice | 0 / 10, 0 / 10 | |

So 3 of 7 sessions here, none of 5 on the base; none of the last three sessions here. 26.3 Fabric didn't show it (full
scenario, six drops, 0.224-0.225). Next step: a few more base sessions on a loaded machine; one low drop there settles it.

## Open

- A drop's landing sound (pointed dripstone, honey) is still at normal volume and pitch: the particle plays it in the
  world's level.
- Powder snow of another scale holds a player, but throws no flakes on the client.
- 1.21.1: the drop that is put back (above).
- Not run on a client: portal, enchanting and vault particles at scale, fireworks and explosions after the move to D530
  (D379's effects use the same code path, but have no client station).
