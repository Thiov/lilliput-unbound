# R5 fluid frames: a tiny player keeps Gulliver's movement but swims in fine water — status

Branch `worktree-agent-a96ee5852a621ec7e` (from main ddb1375), 2026-12-10.
Minecraft 26.3, Fabric and NeoForge. Decisions D274-D279, self-test part
index 17. Owner, play-test 3: "You can't swim in tiny water as tiny. Like
swimming up."

## The cause

Since D270 a Gulliver player isn't framed (it keeps Gulliver's own
movement). Unframed, a 1/8 player in a 1/8 pond reads the world: the world
cells over the pond are markers that present the *aggregate* of the 1/8
water inside them (volume-based level), not the pond's surface. The player
scenario measured it: holding jump the tiny rose from y 100.125 to 100.268
of a surface at 100.486 and stopped.

## Done

- **The fluid frame** (`ScaleFrame.enterFluid` / `exitFluid`,
  `mixin/MixinEntityFluidFrame`, D274). In 26.3 the whole fluid update of a
  body is one method, `Entity.updateFluidInteraction`: the scan
  (`EntityFluidInteraction.update`: fluid heights per fluid and "eyes in
  fluid", which is what swimming, the pose, air and the water overlay read
  later), the in-water flag with the fall reset and the splash, and the
  current's push. It is called from `Entity.baseTick` and a second time from
  `LivingEntity.checkFallDamage` (a body that just moved into water: the
  cushion on landing). Both calls are wrapped: for a small Gulliver player
  that moves in the world, that one method runs with the body as a body of
  its frame size in the lattice level of its size (the server's
  `LatticeLevel`, the client's `ClientLatticeLevel` with the view, the same
  `FrameSpace` map as full frames). In there the 1/8 pond is ordinary water
  around an ordinary body, and normal water is an ocean (the view's slices;
  D257's scan rule applies because the body is "the framed body" for the
  duration).
- **Lighter than a full frame.** Only the fields the update reads are
  converted (position, block and chunk position, the body's own box,
  dimensions, eye height, velocity, fall distance, the level). On leaving,
  the world values are put back as the same objects (the body doesn't move
  in there): no `setPos`, no section callback swap, no change to the
  supporting block or the precision carry. What the update *changes* comes
  back converted: the push on the velocity (x 2^k; untouched velocity is
  put back bit for bit), the fall distance (reset in water), and the
  measured heights.
- **Heights in world units at the source** (D276): leaving the frame
  multiplies each fluid tracker's height by 2^k
  (`FluidInteractionFrameAccessor`, `FluidTrackerFrameAccessor`). The
  movement code that compares them with lengths (jump in liquid, shallow
  water, travel) runs in the world.
- **Who** (`ScaleFrame.selectFluid`, D275): bodies the side's rule names
  (server: `ScaleFrame.fluidOnly`, the players of the handshake; client:
  the local player after Rules said so), sized by Gulliver, smaller than 1.
  The lattice is chosen like a full frame's (round(log2 size) with the 7.2
  hysteresis, clamped to the server's lattices and to the finest unpaged
  one, D253/D254). Giants, normal-size players and every mob are not
  touched: mobs stay fully framed, size 1 never enters, a body already in a
  full frame (framePlayers on, P4's block frames) reads its frame's fluids
  as before.
- **Both sides by the same rule** (`network/FrameHandshake`, D277):
  `VERSION` 2; `Rules` carries a mode, `MODE_FULL` (config framePlayers) or
  `MODE_FLUID` (the default). The server marks a connection (full or
  fluid) and answers only when the client's Hello has its version; the
  client does what Rules says (`ClientFrames.fluidOnly`). A client with
  other rules gets no answer and nothing is framed for it on either side.
- **Player scenario**: the pond station now expects, with framePlayers off
  as well, more than 40 ticks in water and a rise to the pond's surface
  (max y >= 100.45).
- **Server self-test** `debug/SelfTestR5Fluid` (index 17, 4 checks, only
  with Gulliver loaded): two 1/8 Gulliver pigs put under the rule for the
  test (they then move unframed like a player). On the floor of a 1/8 pond:
  in water, 0.125 of water over the feet (one block of its own: the scan
  reads the cells the body's box touches, as vanilla's does), eyes in
  water, air drains to 0 (of Gulliver's 37). In a column of normal water:
  the same 0.125 (unframed it would read a whole world block), eyes in
  water, air drains. A third 1/8 pig outside the rule stays fully framed
  (lattice -3, no fluid frame).

## Decisions (D274-D279)

| # | Decision | Reason |
|---|---|---|
| D274 | A small Gulliver player that keeps its own movement (D270) runs `Entity.updateFluidInteraction`, and nothing else, in the Scale Frame of its size ("fluid frame"). The frame restores every world value it converted and brings back only what the update changes. | The fluid state has to come from the exact fine fluid (the owner can't swim in a tiny pond), the movement has to stay Gulliver's (D270). The update is the one place 26.3 measures fluids for a body; a full `enter`/`exit` there would also rewrite the supporting block and move the body through `setPos` in the middle of the base tick. |
| D275 | Fluid frames are for bodies smaller than 1 only. Giants read the world's fluids. | The world already shows a giant exact fluid: finer fluid *is* the world's (or finer still), and coarser fluid (8x water) is presented to the world in exact slices (`Seams.sliceProps`). Only fluid finer than the level a body reads in is an aggregate. A coarse frame would give a giant an aggregate of the world's water, which is less exact, and the coarse view's cost (D251) every tick. |
| D276 | The measured heights are converted to world units in the trackers when the fluid frame ends, not where they are read. | NeoForge reads heights through its own FluidType getters, which a hook on `getFluidHeight(TagKey)` (the full frames' way) doesn't see; the trackers are what every getter of both loaders reads. Wrong units only show at thresholds that aren't 0 (a 1/2 player's 0.4 jump threshold), so it would have passed the 1/8 tests. |
| D277 | Rules carries the mode (full or fluid); handshake version 2. The server answers a Hello only when the versions match, and frames (either way) only then; a version-1 Rules still parses (mode full) and is ignored by its version. Fluid frames are always on when framePlayers is off; there is no option of their own. | Gate as D252: a side that frames fluids alone would disagree with the other about being in water every tick. An older client couldn't parse the longer Rules, so it gets none and stays as under D240/D270 on both sides. No option: there is no play style in which a tiny should not be able to swim in tiny water. |
| D278 | Fluid frames don't need Gulliver's ScaleFrame API (`GulliverFrames.installed()` isn't asked). | No rule of Gulliver's runs inside `updateFluidInteraction`; the body's box and dimensions are written as fields. With an older Gulliver a tiny still swims. (Run only with the 1.6.0+scaleframe build.) |
| D279 | Everything after the measurement stays in world units and Gulliver's: jumping in liquid (+0.04 a tick), travel in water, the hop out at an edge, swim speed, and `Player.travel`'s sprint-swim surface test. | D270. The visible consequence: at the surface a tiny bobs higher than a vanilla player does relative to its size (pond station: up to y 100.627 over a surface at 100.486), in the pond exactly as it already did in normal water (station "swim up in normal water": 102.30). Whether tiny swimming should feel gentler is Gulliver's movement rule, not this mod's. |

## How verified

All on 2026-12-10, branch tip.

- `scripts/quickcheck.sh`: OK 26.3/fabric, OK 26.3/neoforge.
- `scripts/selftest.sh 26.3 fabric` and `neoforge`: PASS, place 902,
  verify 65, zero failures. With Gulliver (`GB_SELFTEST_GULLIVER_JAR`,
  1.6.0+scaleframe-eaad5fc): PASS on both loaders, place 943 (939 + 4 of
  part 17), verify 65, zero failures.
  One Fabric run without Gulliver failed once in an unrelated part ("R4T the
  destroyed box items spilled 3 1/8 gold ingots and 4 2x iron ingots (3, 4,
  other 1)", 901 ok) and passed unchanged on the rerun: a second flake
  besides the known P5 bone meal one.
- `GB_GULLIVER_JAR=... scripts/playtest.sh 26.3 <loader>` (framePlayers
  off, the default): see the table. Every station 0 corrections,
  client-server 0.0.

  | Station | Fabric | NeoForge |
  |---|---|---|
  | 1/8: swim up in a 1/8 pond | y 100.125..100.627, 46 ticks in water, 0 corrections (before: ..100.268, 41 ticks) | the same: y 100.125..100.627, 46 ticks, 0 corrections |
  | 1/8: swim up in normal water | y 100.000..102.301, 49 ticks in water, 0 corrections | the same: y 100.000..102.301, 49 ticks, 0 corrections |
  | swim up in 8x water (size 1) | y 104.000..112.239, 56 ticks, 0 corrections | the same |
  | whole scenario | PASS | PASS (15 checks, 0 failed) |

- `scripts/framecheck.sh 26.3 <loader> <jar>` (framePlayers on, full
  frames, mode full in Rules): PASS on both loaders, 24 scenes each, all with 0 corrections and 0.0 client/server difference (sizes 1/8, 1/2, 1, 2, 8), as before.

What the checks cover of the brief's list: swimming up to the surface of a
1/8 pond (scenario, both sides agree: 0 corrections), drowning (self-test:
eyes under the fine surface, air drains), normal water an ocean (scenario
and self-test), normal-size players untouched (the size-1 stations, all
unchanged), mobs untouched (self-test's third pig; the whole server
self-test). The cushion on landing is the same in-water flag and fall reset
that the self-test and the scenario read; a fall into the pond with a
damage reading wasn't run (Gulliver gives a 1/8 body no fall damage at
these heights anyway, see R4 Gulliver's self-test).

## Open

- **Climbing out at the pond's edge** wasn't driven as its own scene. The
  tiny reaches the surface and bobs above it (100.627; the basin's rim is
  at 100.5), so it should get over the rim holding forward, but that was
  not measured; vanilla's hop out of water
  against a wall (`travelInWater`, +0.3) tests free space 0.6 *world*
  blocks up and stays in world units (D279).
- **The server's own state of a real player** (in water, air) wasn't read
  in a client run: the scenario reads the client's player and counts the
  server's corrections; the server half is measured on pigs under the same
  rule (self-test). The code path is the same once the handshake names the
  player.
- **The camera** (fog, the camera's own fluid test) reads the world level
  at the camera, as under D259: with the eyes under a 1/8 surface the
  overlay and air follow the fine water (eyes-in-fluid), the fog follows
  the world cell's aggregate.
- **`Player.travel`'s sprint-swim test** ("is there fluid 0.9 above my
  feet") reads the world, D279: a sprint-swimming tiny looking up isn't
  held under the fine surface by it.
- **Fluid finer than the frame** (a 1/16 player is framed at 1/8, D254;
  1/32 water seen from 1/8) is still an aggregate, as in full frames.
- **The water surface of a world source seen from a fine frame**
  (R5-frames' open item: every slice of a source owner presents a source
  up to the top of the owner's cell) applies to fluid frames too: a tiny in
  normal water floats up to 1/9 world block above the drawn surface.
- **The first ticks after joining**: server from the Hello, client from the
  Rules, a few ticks apart (as R5 frames). Changing framePlayers applies
  when players join.
- **A dedicated server with a remote client** wasn't run (singleplayer
  sends the handshake and the movement through the real packet path).
- Not run with a Gulliver that lacks the ScaleFrame API (D278).

## Shared files changed

- `frame/ScaleFrame.java`: `ClientHook.fluidOnly` (default false),
  `fluidOnly` predicate, state fields, one branch in `select` (a body under
  the fluid rule is not fully framed), `exit` and `outside` know a fluid
  frame, new `selectFluid`, `enterFluid`, `exitFluid`.
- `network/FrameHandshake.java`: version 2, modes, the fluid set,
  `fluidOnly`; `client/ClientFrames.java`: the fluid flag, `fluidOnly`,
  `fluidReady`.
- `client/LatticePlayerScenario.java`: the pond station's expectation only
  (3 lines).
- `debug/SelfTestPart.java`: one line. `test/.../FrameHandshakeTest.java`:
  the mode and the version-1 shape.
- New: `mixin/MixinEntityFluidFrame.java`, `mixin/EntityFluidFrameAccessor.java`,
  `mixin/FluidInteractionFrameAccessor.java`, `mixin/FluidTrackerFrameAccessor.java`,
  `debug/SelfTestR5Fluid.java`.
- Not touched: `LatticeTargeting`, `LatticeHandsClient`, `hands/*`,
  `WandItem`, containers, `docs/DESIGN.md` (D274-D279 are recorded here
  for the integrator to carry over).
