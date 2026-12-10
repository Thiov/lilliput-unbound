# R5 frames: client-side Scale Frame prediction for players — status

Branch `worktree-agent-aa0658ea1cf24bb23` (from main 0045426), 2026-12-10.
Minecraft 26.3, Fabric and NeoForge. Decisions D250-D259, self-test part
index 14. The D240 hotfix is lifted for clients that predict frames.

## Done

A player's own movement is computed by its client and only checked by the
server. So "a 1/8 player moves like a vanilla player among 1/8 blocks" has
to be true on the client; the server then checks the client's path in the
same frame.

- **One frame code for both sides** (`frame/ScaleFrame`, `frame/FrameSpace`).
  The level a body is framed in is a `FrameSpace` (lattice and origin):
  `LatticeLevel` on the server, `ClientLatticeLevel` on the client. Enter,
  exit, `outside`, the precision carry (D41), aliases, deferred falls and
  every field conversion are the same code. The body framed "right now" is
  kept per side (`current` for the server thread, `currentClient` for the
  client thread), because in singleplayer both run frames at the same time
  in one JVM; `framedBody()` answers by thread. On the client only the
  local player is framed (remote bodies are moved by the server's packets).
- **Client frame regions**: the regions every living body has
  (`LivingEntity.baseTick`, `LivingEntity.aiStep`, with `serverAiStep` and
  `pushEntities` stepping outside) run on the client through the existing
  mixin, plus the whole `LocalPlayer.aiStep`
  (`mixin/client/MixinLocalPlayerFrame`, D256).
- **The client's view** (`client/ClientFrames.view`, `ClientLatticeLevel`).
  While the local player is framed in a client lattice level, that level
  answers `getBlockState`, `getFluidState` and `getChunkForCollisions` like
  the server's `LatticeLevel.viewState`: the stored state, and where air is
  stored (or no chunk has come) the slice of the block covering the cell
  (fine lattices: `LatticeWorld.viewOfAir`) or the slice of a coarser big
  block / the aggregate of the finer content (coarse lattices:
  `LatticeWorld.coarseView`), read from the client's world and client
  lattice levels the way ClientSeams reads marker shapes (D242). Marker
  shapes inside the frame level come from ClientSeams unchanged. Outside a
  frame a client lattice level reads exactly as before (rendering and
  targeting see stored states).
- **A level to stand in everywhere** (`ClientLattices.getOrCreate`, D251):
  a lattice (tile) the client holds no chunk of gets an empty client level
  on demand, with the geometry `LatticeGeometry.compute` gives (what the
  server sends with a chunk). A 1/8 player on plain terrain stands on the
  covers of world blocks there.
- **Split cells of coarse lattices 2 and up** (`ClientFrames.coarseSplitShape`,
  installed around ClientSeams' shape source without changing ClientSeams):
  ClientSeams unions the *stored* children of a split cell, which is all a
  world marker or a lattice-1 cell needs. From lattice 2 up a child is
  itself a view cell that no client level stores, so the 8x player's floor
  had no shape on the client (51 corrections per scene in the first run).
  The shape is now the union over the children's view states, recursively
  down to the world's blocks, like `Seams.splitShape` on the server.
- **Tile seams**: a read beyond the edge of the frame's tile goes to the
  tile that owns the cell (`ClientFrames.view` through the absolute cell),
  not to the client's band copy; the view applies there too.
- **Entity Window on the client** (`ClientLatticeLevel.getEntities` x2,
  `getEntityCollisions`): the framed player collides with the world's
  boats and shulkers in frame coordinates, like on the server.
- **Surfaces through markers on the client** (`Surfaces.client`,
  `ClientFrames.surface`, D255): friction, speed factor and jump factor of
  the real block behind a cover or split (a 1/8 player slides on normal
  ice, also a size-1 player on 1/8 ice; before, the client used the
  marker's own 0.6).
- **Fluids in the view** (`mixin/MixinEntityFluidInteractionFrame`, D257):
  found by the client check. 26.3's `EntityFluidInteraction` first asks the
  chunk sections whether any fluid is near and skips the scan otherwise; a
  lattice level's sections hold neither slices of world water nor anything
  where no lattice chunk is stored. A framed body stood dry in normal
  water, **on the server too** (mobs, and players before D240). For the
  framed body the scan now always runs and reads the view.
- **Who predicts** (`network/FrameHandshake`, D252): serverbound
  `frame_hello(version)`, clientbound `frame_rules(version, minLattice,
  maxLattice)`. The server frames a Gulliver-sized player only when that
  player's client said Hello with the server's version; the client frames
  only after Rules with its own version. Everyone else stays as under D240.
- **Gulliver's residual size on the client**: `GulliverFrames.install()`
  already runs in common init, and the provider answers from the entity's
  frame state, so the local player answers `frameScale` = 2^k inside its
  client frame without more code.
- **D240 lifted** in `ScaleFrame.select`: the player exclusion is now
  "unless its client predicts" (`ScaleFrame.playerPredicts`).
- **The client check** (`client/FramePredictionCheck`,
  `mixin/client/MixinClientPacketListenerFrameCheck`, `scripts/framecheck.sh`,
  gradle `-Pframecheck`): see "How verified".
- `debug/SelfTestR5Frames` (index 14, 4 checks): framed bodies in world
  water are in water at lattices -3 and 1; the player lattice rule; no
  prediction without the handshake.
- **A player's fall in a coarse frame** is charged at the frame distance
  (`ScaleFrame.deferFall`, D258).

## Decisions (D250-D259)

| # | Decision | Reason |
|---|---|---|
| D250 | The client frames the local player with the server's `ScaleFrame` code: the level swap goes to the `ClientLatticeLevel` of the player's lattice and tile (`FrameSpace`), the active body is tracked per thread. Only the local player is framed on the client. | Sharing the code is the only way both sides convert the same fields with the same rounding (D41). Remote bodies are not simulated by the client. Singleplayer runs both sides in one JVM, so the "current body" can't be one static. |
| D251 | Missing client data never blocks or unframes: a lattice without any client chunk gets an empty client level, and the view answers from what the client holds (world chunks, lattice chunks that have come). Nothing is held back beyond vanilla's own "wait until the level is loaded". Reads past a tile edge resolve to the owning tile. | The server sends lattice chunks only where data is stored, so "no chunk" normally means "nothing but the view there", which the client can compute. A lattice chunk still in transit is the same case as a vanilla block update in transit: the server's check corrects it. Holding the player would feel worse than vanilla. Falling back to unframed movement on one side only is exactly the D240 bug. |
| D252 | Handshake `frame_hello` / `frame_rules` with a rules version (`FrameHandshake.VERSION`, 1). Server frames a Gulliver player only for a client that said Hello with the same version; client frames only after Rules with the same version. | A client without the prediction (older build, channel missing) must keep the D240 behaviour instead of rubber-banding. The version is bumped whenever selection, regions or the view change, so mixed builds fall back to unframed on both sides. |
| D253 | Frame selection clamps to the world's enabled lattices (the server's, sent in Rules), not to the local config: `select` rounds log2(size) itself instead of `Bodies.latticeFor`. | In multiplayer the client's own config file may differ from the server's; both sides must pick the same k. On the server the result is unchanged. |
| D254 | A real player is never framed in a paged lattice: its frame lattice is clamped to the finest enabled lattice that fits one level in the dimension (`ScaleFrame.playerMinLattice`: -3 in the Overworld); the rest of its size is Gulliver's residual. Test-size bodies and mobs are unaffected. | The client has no page levels (`LatticeKey` has no page) and the default range is -3..3. A 1/16 player then moves as a residual-1/2 body in the 1/8 frame on both sides, instead of framed on one side only. |
| D255 | Surface properties through markers (D45) are answered on the client from client data (`Surfaces.client`). | The client computes the player's trajectory; without it a tiny player didn't slide on ice or slow down on soul sand, framed or not. |
| D256 | The whole `LocalPlayer.aiStep` runs in the frame (the `LivingEntity` regions nest inside). | Its client-only part holds absolute numbers too: push out of blocks (0.1), sinking with sneak (0.04), flying up/down, crouch and sprint checks against blocks. The server has no counterpart (it doesn't simulate the player), so nothing can disagree. |
| D257 | For the body framed in a level, `EntityFluidInteraction.hasFluidAndLoaded` is true: the fluid scan always runs and reads the view. Both sides. | See "Fluids in the view". Without it "normal water is an ocean to a tiny" was false on both sides. |
| D258 | A real player in a coarse frame (k > 0) is charged its fall at the frame distance; small players (and every mob and test body) keep the world distance of D47. | Found by the client check: an 8x player died of its own jumps ("hit the ground too hard" after three hops), because 1.25 frame blocks are 10 world blocks and the deferred fall was charged at 10. A jump must never hurt. For tinies the world distance is the kinder one and stays (a 1/8 player falling 8 of its blocks falls 1 world block). Mobs are left alone because P3's and R4 Gulliver's self-tests pin their rule (the 2x faller takes vanilla's damage for 6 world blocks); whether giants should be fragile at all is the owner's taste, see "Open". |
| D259 | Camera: the water overlay and underwater vision follow the frame (they read the player's eyes-in-fluid flag, set in the framed base tick). Fog and the camera's own fluid test still read the world level at the camera. | The first falls out; the second needs the camera's block read mapped into the frame level (left open). |

## How verified

All on 2026-12-10, branch tip, main (092b107, 328620f: player scenario,
D243, D244) merged in.

- `scripts/quickcheck.sh`: OK 26.3/fabric, OK 26.3/neoforge (build, JUnit
  incl. the new `FrameHandshakeTest`, static mixin checker).
- `scripts/selftest.sh 26.3 fabric` and `... neoforge`: PASS, place 898
  (894 + 4 of part 14), verify 65, zero failures. With Gulliver
  (`GB_SELFTEST_GULLIVER_JAR`, 1.6.0+scaleframe-eaad5fc): PASS on both
  loaders, place 935, verify 65, zero failures.
- **The client check**, `scripts/framecheck.sh 26.3 <loader> <gulliver.jar>`
  (`client/FramePredictionCheck`): a real local player in survival, resized
  through Gulliver (`IResizeableLiving.setBaseSize`), driven by vanilla's
  keys, in the singleplayer world "framecheck". Per size five scenes built
  in the player's own units u = 2^k: **jump** (forward + jump onto and over
  a block of its own lattice), **bumps** (step over blocks of the next
  finer lattice, 0.5 u high, then walk into a wall of the next coarser
  lattice; at 1/8 the bumps are 1/8 slabs, at 8 the wall is two 8x blocks),
  **swim** (dropped into a 12 x 2 x 3 u basin of water of its own lattice,
  forward + jump), **ocean** (the same in normal world water: a 4 x 2 x 3
  block pool for the small sizes, a 12 x 2 x 3 u pool of world water for
  the big ones), **ladder** (climb 4 u of ladder of its own lattice).
  90 ticks of keys plus 12 ticks of rest each. Measured every client tick:
  on the server thread, the distance from the `ServerPlayer`'s position to
  the nearest of the client's last 60 positions; on the client thread, the
  `ClientboundPlayerPositionPacket`s received. A scene passes with zero
  corrections, zero difference, both sides framed at the expected lattice
  and the scene physically done (jumped over, stopped at the wall, >= 60
  ticks in water, climbed).

  Result, Fabric and NeoForge alike (24 scenes each, PASS):

  | Gulliver size | frame (client = server) | corrections | max client/server difference | end x / top (own units): jump, bumps, swim, ocean, ladder |
  |---|---|---|---|---|
  | 1/8 | -3 | 0 in all 5 | 0.0 blocks in all 5 | 18.975 / 2.252, 7.700 / 0.500, 15.700 (83 ticks wet), 30.272 (84 wet), 11.987 / 4.153 |
  | 1/2 | -1 | 0 | 0.0 | 18.975 / 2.252, 7.700 / 0.500, 15.700 (83), 11.700 (65), 11.987 / 4.153 |
  | 1 (control) | 0 | 0 | 0.0 | 18.975 / 2.252, 7.700 / 0.500, 15.700 (83), (ocean = swim), 11.627 / 4.153 |
  | 2 | 1 | 0 | 0.0 | 18.975 / 2.252, 7.700 / 0.500, 15.700 (83), 15.700 (79), 11.627 / 4.153 |
  | 8 | 3 | 0 | 0.0 | 18.975 / 2.252, 7.700 / 0.500, 15.700 (83), 15.700 (79), 11.987 / 4.153 |

  The own-unit numbers are the point: at every size the jump scene ends at
  x = 18.975 with a top of 2.252 (a 1-block block plus vanilla's 1.252
  jump), the wall stops the player at 7.700 (wall at 8, half a body 0.3),
  the bumps lift it 0.500, the basin's end wall stops the swimmer at
  15.700: the same trajectory as the size-1 control, bit for bit in the
  printed digits. (The ladder scene ends at 11.987 for 1/8, 1/2 and 8 and at
  11.627 for 1 and 2, after the walk on top of the wall; not looked into.)
- **The integrator's player scenario** (`GB_GULLIVER_JAR=... scripts/playtest.sh
  26.3 fabric`, on this branch): PASS, every station 0 corrections,
  including "1/8: swim up in a 1/8 pond" (y 100.125..100.521, 49 ticks in
  water), which failed unframed (rose 0.14 of 0.375), and "1/8: swim up in
  normal water", "1/8: walk into a wall of 1/4 blocks", "1/8: jump onto a
  1/8 block", "1/8: chip a normal dirt". Not run on NeoForge by me.
- What the first client runs found and this package fixed: no water for a
  framed body in world water, both sides (D257); the 8x player's floor
  missing on the client (51 corrections per scene; coarse split shapes,
  D251); the 8x player dying of its own jumps (D258).

Not measured: the same check with `off` (no prediction, D240 behaviour) as
a baseline; a dedicated server with a remote client (the handshake and the
movement packets do go through the real packet path in singleplayer).

## Open

- **The water surface of a world source seen from a fine frame** (the
  integrator's finding): `Seams.sliceProps` presents every slice of a
  source owner as a source, up to the top of the owner's cell; vanilla
  draws a source without the same fluid above at 8/9. A 1/8 player in
  normal water therefore floats up to 1/9 world block (0.9 of its height)
  above the drawn surface (the player scenario's "swim up in normal water"
  ends at y 101.27 in a pool whose top block is y 100). Not fixed here: the exact
  rule needs the owner's above-neighbour (surface 1.0 when it holds the
  same fluid, else 8/9 or amount/9; the slice containing the surface
  presents flowing water of amount round((surface - bottom) * 2^gap * 9)),
  a refresh of materialised covers and of the coarse view cache when that
  neighbour changes, and it touches buckets and P5's self-test. The client
  view uses the same `sliceProps`, so fixing it on the server fixes both.
- **Fog and the camera's own fluid test** read the world level at the
  camera (D259); the overlay and underwater vision follow the frame.
- **Fall damage of big bodies** (D258): only real players in coarse frames
  are charged the frame distance. Big mobs keep the world distance (D47),
  pinned by P3's and R4 Gulliver's self-tests. Owner's taste.
- **Tile seams** were not driven in a client run (the first seam of 1/8 is
  at world x = 2,097,152). The client reads the owning tile there with the
  view; the server's band holds stored copies only (no view), which makes
  the server's check more lenient there, never stricter.
- **Paged lattices** (1/16, 1/32, off by default): players are clamped to
  the finest unpaged lattice (D254); not run in a client.
- **Vehicles**: a framed boat or minecart ridden by the local player is
  still moved unframed by the client (the server frames it, D111, D142).
  Not part of this package; expect corrections there.
- **The first ticks after joining**: the server frames from the Hello, the
  client from the Rules, a few ticks apart; a player that joins already
  resized is unframed on one side for that moment.
- **Cost at 8x**: the split shape of a coarse view cell is rebuilt from the
  world's blocks for every collision query that has an entity context
  (cached only for context-free queries, like the server). The check ran
  at full speed; not profiled.
- `FramePredictionCheck` is its own harness; its scenes (`build`, `keys`,
  the judgement in `result`) are plain functions and can become stations
  of `LatticePlayerScenario`. `MixinClientPacketListenerFrameCheck` counts
  the same packet as the scenario's own mixin (different handler name).
- Server-side pose and crouch checks of a framed player still run in world
  units (P3's open item), unchanged.

## Shared files changed

- `frame/ScaleFrame.java` (generalised to `FrameSpace`, client hook, D240
  line replaced, per-thread current body), `frame/Surfaces.java` (client
  source), `lattice/LatticeLevel.java` (implements `FrameSpace`, three
  one-line methods).
- `client/ClientLatticeLevel.java` (FrameSpace, view, Entity Window),
  `client/ClientLattices.java` (`getOrCreate`, two tick hooks, one packet
  line), `client/GulliverBlocksClient.java` (one init line).
- `network/GBNetwork.java` (two specs, the Hello dispatch, a generic
  `toServer` sender), `fabric/FabricNetworking.java` and
  `neoforge/NeoForgeClientHands.java` (install `toServer`),
  `GulliverBlocks.java` (one init line).
- `mixin/client/MixinQuickPlayGolden.java` (the world is also created for
  the frame check), both `versions/26.3/*/build.gradle` (`-Pframecheck`,
  `-PframecheckSizes`, `-PclientFrames`), `debug/SelfTestPart.java` (one
  line), new `mixin/MixinEntityFluidInteractionFrame.java` (both sides), `test/.../LatticePayloadsTest.java` (table size 9 -> 10).
- Not touched: `ClientSeams`, `LatticeTargeting`, `LatticeHandsClient`,
  item rendering, `docs/DESIGN.md`.
