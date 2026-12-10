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
- `debug/SelfTestR5Frames` (index 14): framed bodies in world water are in
  water at lattices -3 and 1; the player lattice rule; no prediction
  without the handshake.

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

VERIFY_PLACEHOLDER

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
  line), `test/.../LatticePayloadsTest.java` (table size 9 -> 10).
- Not touched: `ClientSeams`, `LatticeTargeting`, `LatticeHandsClient`,
  item rendering, `docs/DESIGN.md`.
