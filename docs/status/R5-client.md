# R5 client: play-test 1 fixes and the player scenario — status

Round 5, item 1 (2026-12-10, Mac, integrating session). Decisions D242–D249.
Packages beside it: R5 frames (client frame prediction for players, D250–D259,
`R5-frames.md`) and R5 items (items drawn at their scale, D260–D269, `R5-items.md`).

## The root cause of play-test 1's jitter (D242)

`Seams.site` answers only for a `ServerLevel` or a `LatticeLevel`, so on the client
every `split`/`cover` marker had an **empty collision, outline and support shape**.
The client walked players into and through scaled content that the server collides
with; the server's movement check ("moved wrongly") teleported them back: rubber-banding
at every size, "standing on air", getting stuck.

Fix: `Seams.ShapeSource`, set by the client entry point (`client/ClientSeams`):

- a split cell is the union of its eight children in the next finer client level
  (`LatticeTargeting.where`, now a direct map lookup by lattice and tile instead of a
  scan; child markers recurse through their own level);
- a cover is the slice of its owner, the first real block on the way up through the
  coarser client levels (world cells, then coarse lattice levels, where an empty cell is
  stored as air); a split marker on the way means nothing owns it from above (empty);
- the geometry is the server's own (`Seams.addChild`, `Seams.slice`, shared; the slice
  cache is now a `ConcurrentHashMap`, since the integrated server and the client thread
  share it); split shapes are cached per cell and kind and dropped whenever a client
  lattice level's blocks change.
- The crosshair pick (9.1) ignores vanilla's hit on a marker: the marker's content is
  picked in its own level, and a cover would otherwise win the tie against the big
  block it slices (ties go finer). With no lattice hit behind it, the pick is a miss.

## Chipping cracks the piece (D243)

While a tiny chips a piece off a coarser block, the server used to crack the whole
coarse block (a giant block cracking all over for one 1/8 piece). The crack is now sent
for the piece's own cell in its lattice level (`Hands.show` remembers the cracked cell,
abort clears it), and the client draws a crack on a cell that is air or a cover with
the owner's model at the piece's size (`LatticeRenderer.submitBreaking`,
`ClientSeams.owner`). Lattice cracks also go to players within 32 blocks of the spot,
not only to players that were sent the lattice chunk (the piece usually lies in a
lattice chunk the client never received). Open: the first chip in a tile the client has
no level for yet shows no crack (the client creates lattice levels from chunk packets).

## Mining speed with Gulliver (D244)

Both mods scale a body's mining: Gulliver "speed × size", Lilliput the ratio law
s_tool / s_block (9.2; s_tool = the body's size for bare hands, the item's scale for a
fitting tool). For bare hands on world blocks they are the same factor, so exactly one
may apply. On Fabric both hook the return of `Player.getDestroySpeed` and the first to
set the value ends the method: which one ran depended on mixin order. On NeoForge
Gulliver uses the BreakSpeed event inside the method and Lilliput's hook still applied
at the return, so a 1/8 player mined world blocks 64× slower than vanilla and chipped
1/8 pieces 8× slower (measured: 123 ticks for a 1/8 dirt piece on NeoForge, 16 on
Fabric). Now the ratio law replaces Gulliver's factor on both loaders:
`MixinPlayerDestroySpeed` has priority 900 (applied before Gulliver's default 1000, so
it runs first and Gulliver's hook is skipped on Fabric), and on NeoForge a BreakSpeed
listener at `LOWEST` divides Gulliver's size factor out again before the law is applied.
Measured after: 16 ticks (Fabric), 17 ticks (NeoForge), vanilla's 15 + 1 for dirt by
hand at the body's own scale.

## Sweeping starts below the handling window (D245)

See DESIGN.md D245. 9.2 had a body sweep content three lattices finer than itself
(a normal player mining a 1/8 block took the whole world cell's 1/8 content in one
quick action, outlined as the whole cell): that is exactly what the owner reported as
"whole-block outline" and "disappears instantly" (PLAYTEST-1 reports 2 and 4). Sweeping
now starts where the item handling window ends (q = block scale / body size < 1/16,
`k ≤ k_e − 5`): a normal player mines 1/8 and 1/16 blocks one at a time at the ratio
law's speed (fast, with the crack), an 8× giant still sweeps 1/4 and finer content.

## What a body carries away (D247, first piece of the start-tiny game)

DESIGN.md 24.2: items a body's own action produces (a block it takes whole, a mob it
kills, a mob it shears) whose scale is above its handling window (q > 4) come out at the
body's scale, count unchanged. `matter/Carry` holds the acting body for the duration
(mixins on `ServerPlayerGameMode.destroyBlock`, `LivingEntity.die` with the killer,
`Player.interactOn`; `Hands.breakBlock`), restamps item entities entering the world at
once and tags those made in a lattice level, which the exporter stamps
(`Carry.exportLattice`). Self-test part 16 (`SelfTestCarry`): a 1/8 body picks a normal
poppy (1/8 poppy), kills a normal chicken (1/8 chicken and feathers, none normal), takes
a 2x dirt whole (one 1/8 dirt out of lattice 1); a normal body's poppy stays normal.
Scenario station "1/8: pick a normal poppy, get a 1/8 poppy".

## The player scenario (`scripts/playtest.sh`)

`client/LatticePlayerScenario` (run flag `-Pplaytest`, world "playtest", superflat void)
drives a real local player through vanilla's own inputs, in survival (vanilla forgives
a creative player's movement): movement and jump keys, the attack key with a grabbed
mouse (`MixinMouseHandlerPlaytest`). Per station it measures the server's position
corrections received on the client thread (`MixinClientPacketListenerPlaytest`), the
client's against the server's position (against the client's last four positions: the
server applies each move a tick or two later), and the station's own expectation.
`GB_GULLIVER_JAR=/abs/gulliver.jar` adds the 1/8 stations. Screenshots:
`versions/26.3/<loader>/run/screenshots/playtest_<station>.png`. One client at a time:
`scripts/client-lock.sh` (golden.sh uses it too).

The first three walking stations run once more first **without** the client marker
shapes (play-test 1 as it was); the run checks that the scenario sees that bug.

Results on main (2026-12-10, both loaders, with Gulliver eaad5fc):

| Station | Fabric | NeoForge |
|---|---|---|
| baseline without D242 (step, jump, wall) | 54–60 corrections | 52–58 corrections |
| size 1: step onto a 1/2 slab | ok, 0 corrections, y 100.5 | ok |
| size 1: jump onto a block of 1/2 blocks | ok, on top | ok |
| size 1: walk into a 2x wall | ok, stops at x 3.7 | ok |
| size 1: walk over 1/8 pebbles | ok, steps 0.125 | ok |
| size 1: swim up in 8x water | ok | ok |
| size 1: mine a 1/2 dirt by hand | ok: lattice −1 hit, 0.5 outline, 8 ticks, crack to 9, 1/2 dirt drop | ok |
| size 1: mine a 2x stone with a pickaxe | ok: 2.0 outline, 12 ticks, crack, 2x cobblestone | ok |
| 1/8: walk into a wall of 1/4 blocks | ok, 0 corrections | ok |
| 1/8: jump onto a 1/8 block | ok; unframed it was Gulliver's tiny jump (peak +0.58), framed it is vanilla's at 1/8 (peak +0.1565 = 1.25 body blocks) | ok |
| 1/8: swim up in a 1/8 pond | before R5 frames: **FAIL**, rises 0.14 of 0.375 (unframed, D240); after the merge: ok, rises to the surface (100.125 to 100.521) | same |
| 1/8: swim up in normal water | ok | ok |
| 1/8: chip a normal dirt by hand | ok: piece targeted, 0.125 outline, 16 ticks, crack on the piece, 1/8 dirt | ok (17 ticks) |

The 1/8 pond was play-test report 6: an unframed tiny saw the pond only as the world
cells' aggregate water. Client frame prediction (R5 frames, merged) fixed it. Also in the
scenario since: "mine one 1/8 log by hand" (D245, the other 1/8 log stays) and "1/8: pick a
normal poppy, get a 1/8 poppy" (D247). Final run on merged main: **PASS on both loaders,
16 stations, zero corrections** (with Gulliver eaad5fc).

Two D247 bugs the merged runs found: an item carried at a body's scale out of a lattice was
still tagged and resized as matter of the lattice it left (with Gulliver the resize is real:
the 1/8 dirt became a 2x-sized body and vanished); and a world drop restamped to 1/8 kept
vanilla's pop speed, 8x too fast in its 1/8 frame. Both fixed (Exporter, `Carry.onSpawn`).

## Open

- Water surfaces of covers: a source owner presents a full-height slice at the top of
  its cell, while vanilla draws a source at 8/9: a normal player floats ~0.9 blocks
  above the drawn surface of 8x water, a framed tiny ~one body height above normal
  water (passed to R5 frames).
- The first chip in a tile without a client level shows no crack (above).
