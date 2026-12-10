# R5 hands timing: owner play-test 4, how scaled blocks feel in the hand — status

Branch `worktree-agent-a13e70f9f3590e2bb` (from main 33dab02), 2026-12-10.
Minecraft 26.3, Fabric and NeoForge. Decisions D290–D293 (D294–D299 unused).
No self-test part was added (index 18 unused): all four are client-and-timing
matters, checked by new stations of the player scenario (`scripts/playtest.sh`).

Every report was first reproduced in the scenario, then fixed; the stations stay
as regression checks. Numbers are from Fabric with Gulliver eaad5fc; NeoForge
agrees (see Verify).

| # | Owner's report (shortened) | Cause | Fix | Before → after |
|---|---|---|---|---|
| 1 | Really close to a scaled chest it's difficult to open, you have to right click multiple times; not just chests | The crosshair pick (`LatticeTargeting.pick`) casts the ray in every client lattice level. A 1/8 block lies inside split **markers** of the 1/2 and 1/4 levels, and since D242 a marker's shape is the union of its content: the ray hits the marker and the real block at the same point, and "ties go to the finer lattice" depended on rounding in two levels' coordinates. From up close the marker won; the click went to a cell that holds no block and the server did nothing. | **D291**: a hit on a marker of a lattice level never wins, as vanilla's hit on a marker of the world already didn't (D242). | A 1/8 player, one click on a 1/8 chest from 7 places (touching its side, its corner, standing on it, 1 and 3 blocks away): **5 of 7** opened (the two misses hit `Cell[k=-1]` and `Cell[k=-2]`) → **7 of 7**. A normal player at a 1/2 chest: 7 of 7 before and after (one lattice level, no marker between). |
| 2 | Start breaking a scaled block and move while doing it: it resets the breaking every time you move | The same tie. Each tick the eye moved, the rounding fell the other way, the hit jumped from the block to its marker cell and back; vanilla's attack code saw "another block", the client sent ABORT_MINING and START_MINING again. Not the server (reach is measured to the hit point and was fine), not view bobbing. | D291 | A 1/8 player mining a 1/8 log while strafing: the hit left the block on the 7th tick and the log **never broke** in 300 ticks → **1** mining start, 0 ticks off the block, broke after **61** ticks (standing: 60). A normal player on a 1/2 log: 1 start, 30 ticks, before and after. |
| 3 | Scaled blocks don't always drop naturally and instantly | Two causes. **Instantly**: vanilla shows a new entity at once to the players in range, by their positions; the player breaking a lattice block is framed in that block's lattice at that moment, so its position is a lattice level's, out of range. Everyone else saw the drop; the breaker saw it only when the tracker next looked (the drop or the player crossing a 16-block section, or the player moving). **Naturally**: the server moves a scaled item in its Scale Frame, the client moves item entities itself between position packets (every 20 ticks) and frames nothing: a 1/8 drop popped up at 1/8 of vanilla's speed and was pulled down by the full 0.04. | **D293**: an entity added while a player is framed is paired with that player at the end of the tracker's tick. **D292**: on the client a scaled item entity's gravity is 0.04 × 2^k. | Drop first seen, ticks after the block went: standing still **9** (1/2 dirt) and **5–6** (1/8 dirt), moving 1–2 → **1** everywhere (vanilla: 1). Rise after it appears, in the drop's own blocks: **0.038** (1/2) and **0.000** (1/8: it fell at once, 0.117 blocks/tick down) → **0.224** (vanilla: 0.224), the same hop tick by tick (0.157, 0.114, 0.073, 0.032 …). |
| 4 | The first scaled block you place on a normal block has a delay before it appears; everything after places normally | A fresh area has no lattice chunk on the client. `LatticeChunkTracker` looks for new chunks per player only every 10 ticks while the player stays in its world chunk. | **D290**: a block change in a lattice chunk that a viewer in range doesn't have makes that viewer's range be evaluated in the same tick. | First 1/2 dirt and first 1/8 dirt of a fresh area: shown **7** ticks after the click (anything from 2 to 12 by where the 10-tick cycle stood) → **2** ticks, the same as a second block (2). |

Play-test 3's report 5 ("too close to a scaled block it can't be broken, only from
some distance", not reproduced then) is report 1's cause: the up-close stations of
play-test 3 used a 1/8 block at a world cell's corner, where the rounding happened
to fall the right way.

## Decisions

- **D290** A block change in a lattice chunk that a viewer in range has not been
  sent wakes that viewer's range evaluation in the same tick
  (`LatticeChunkTracker.wakeViewers`, from `flushChanges`). Why not create the
  chunk on the client: the server stays the only source of lattice content, and
  the cost is one range scan in a tick in which something was built in a new
  chunk. Chunks out of the viewer's range wake nobody.
- **D291** The pick ignores a hit on a marker of a lattice level
  (`LatticeTargeting.pick`). The marker's shape is the union of the finer
  content, so a ray that meets the marker meets that content at the same point
  in the finer level, and what lies behind the marker in its own level is
  farther. Where the client holds no chunk of the finer level the pick goes
  through (as with a marker of the world, D242).
- **D292** A scaled item entity's gravity on the client is vanilla's × 2^k
  (`MixinItemEntityGravityR5T`, `ItemEntity.getDefaultGravity`, client level
  only; the server's is the frame's own 0.04). Drag and the bounce are ratios
  and need nothing. Not done: the buoyancy constants in water and the client's
  collision box of a scaled item without Gulliver (0.25 wide in the world; with
  Gulliver the item entity is resized).
- **D293** An entity that enters the world while a player is framed is paired
  with that player at the end of the entity tracker's tick
  (`MixinChunkMapPairR5T`): left out of vanilla's first pairing in
  `ChunkMap.addEntity` (a coarse lattice's coordinates could put it in range by
  accident), noted, and paired after the tracker's loop. Why not at once when
  the frame ends: a new entity's first position packet ("moved by nothing",
  tick 0 of `ServerEntity.sendChanges`) is sent later in the same server tick;
  the client had usually begun moving the drop by then, and the drop hopped,
  snapped back to its start and hopped again (measured: −0.157 blocks at age 2).
  Paired after it, the client gets one spawn packet and nothing to correct.
  Covers everything made in a player's frame: drops, XP orbs, falling blocks.

## The scenario's new stations

`client/LatticePlayerScenario` (R5-client.md). `GB_PLAYTEST_ONLY=a,b` runs only
the stations whose names contain a or b (plus the baselines and the size
command), for a quick look at one thing.

- `open a 1/2 chest from up close` (and `holding a 1/2 dirt`), `1/8: open a 1/8
  chest from up close` (and `holding a 1/8 dirt`): seven places, one click each,
  the menu must open every time; the line lists the hit of every click.
- `mine a 1/2 log while strafing` (walking at the block, strafing 8 ticks each
  way, the aim kept on its centre), `... while stepping about with a fixed aim`,
  `1/8: mine a 1/8 log while strafing`: exactly one START_MINING
  (`LatticeHandsClient.startsSent`), no tick with the crosshair off the block.
- Every mining station now also reports the drop as the client sees it (ticks
  after the break, offset, velocity, rise, in the drop's own blocks) and fails
  when it shows later than 3 ticks or rises less than 0.15 of its blocks;
  `mine a normal dirt by hand (vanilla, the reference for drops)` is vanilla's
  own number beside them.
- `place a 1/2 dirt on a normal block in a fresh area`, and the existing 1/8
  one: ticks from the click until the client shows the block, for the first
  block and for a second one; the first may take at most one tick longer.

## Verify

Run on this branch (2026-12-10, Mac):

- `scripts/quickcheck.sh`: OK 26.3/fabric, OK 26.3/neoforge.
- `scripts/selftest.sh 26.3 fabric` and `neoforge`: PASS (place and verify),
  zero failures; with `GB_SELFTEST_GULLIVER_JAR` (eaad5fc): 944 + 65 on both
  loaders, zero failures. No rerun of a known flake was needed.
- `GB_GULLIVER_JAR=... scripts/playtest.sh 26.3 fabric` and `neoforge`: **PASS,
  28 checks, zero failed, zero corrections** on both (the 16 stations of before
  plus 9 new ones; every mining station with the drop check).
- `scripts/golden.sh 26.3 fabric` and `neoforge`: PASS on both.

## Open

- A scaled block placed by the player still shows 2 ticks after the click (the
  server's answer); vanilla predicts its own placement on the client at once.
  Predicting lattice placements on the client is the next step if the owner
  still feels a delay (D282 predicts the swing and the sound only).
- Sounds and level events the server sends "to players near x, y, z" while the
  breaking player is framed use that player's lattice position the same way
  the entity pairing did (the integrator's lattice sound forwarding covers the
  lattice level's own sounds; world-side broadcasts during a frame were not
  looked at here).
- D292's two leftovers (water buoyancy constants, the client box without
  Gulliver).

## Shared files touched

None of the files the integrator is changing. Touched: `client/LatticeTargeting.java`
(5 lines in `pick`), `client/LatticeHandsClient.java` (the `startsSent` counter),
`lattice/LatticeChunkTracker.java` (`wakeViewers`), `client/LatticePlayerScenario.java`
(stations); new: `mixin/MixinItemEntityGravityR5T.java`,
`mixin/MixinChunkMapPairR5T.java`, `mixin/TrackedEntityInvokerR5T.java`.
