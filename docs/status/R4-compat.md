# R4 compat: remaining config options, level lists, claims, compat run property (status)

Updated 2026-12-08. Minecraft 26.3, Fabric and NeoForge. DESIGN.md 17 (other mods),
19 (budgets), P8-ship open item 3 (D177). Decisions D220–D229, self-test part index 12
(`debug/SelfTestCompat`, area origin 28672). Branch `worktree-agent-a75e727ad432cbd88`
(based on main 078ce65). No game window was opened: everything client-side is
compiled and unit-tested at most, and listed under "Runs the integrator still has to
do".

## Built

### 1. Config options (`GBConfig`, settings screen, 15 languages)

| Option | Default | Range | Effect |
|---|---|---|---|
| `maxSplitCellsPerChunk` | 4096 | 256..98304 (a whole chunk), step 256 | world cells of one world chunk that may be split into finer cells. At the cap, fine content only goes into cells that are split already (D220) |
| `latticeBandwidthKB` | 256 | 16..4096, step 16 | lattice chunk data per player in KB/s; beyond it the farthest chunks wait (D221) |
| `latticeRenderDistance` | 32 | 2..32 chunks | client: lattices finer than the world are drawn within this many world chunks (D222) |
| `latticeLevelsDeny`, `latticeLevelsAllow` | empty | lists of names, file only | the level allow/deny list of section 17 (D223) |

- **Split cap.** `CellStore.maySplitWorldCell` (default true, so the octree's unit
  tests are unchanged) is asked by `LatticeOctree.place` before anything is changed
  when the target's world cell is not split yet; the refusal is
  `LatticeOctree.SPLIT_CAP`. The guard for vanilla writes (`LatticeWorld.vanillaWrite`,
  flow-driven splitting) asks the same question. `LevelCellStore.splitCells(cx, cz)`
  counts the split markers of a world chunk once per loaded chunk object (palette
  pre-check, then the sections that can hold one) and is kept current by
  `LatticeWorld.onWorldWrite`, which already sees every world write. The 1.x
  migration (`placeQuiet`) is not capped.
- **Bandwidth cap.** `LatticeChunkTracker.update` now sorts what a viewer is still to
  be sent over all lattices by distance (it was nearest first per lattice level) and
  sends while both the chunk budget (`latticeChunksPerTick`) and the byte allowance
  last. The allowance refills by `latticeBandwidthKB · 1024 / 20` bytes per tick up to
  one second's worth, starts full, and is charged the chunk payload's data length
  after sending (so one chunk larger than a tick's worth still goes out). Block,
  section, block-entity and light updates of chunks a player already has are not
  charged or held back.
- **Render distance.** `client/LatticeRenderDistance` (pure, unit-tested) and one line
  in `LatticeRenderer.drawLayers` after the frustum test: a section of a lattice
  below 0 whose nearest point is horizontally farther than the setting isn't drawn.
  Big blocks are always drawn (their world cells are invisible covers). Block
  entities keep vanilla's own view-distance check.
- **Screen.** Nine rows now: when they don't fit above the note the screen uses two
  columns of half the width (vanilla buttons scroll text that is too long). The lists
  are not on the screen; Defaults leaves them alone.
- **Languages.** 6 new keys (label and tooltip of the three sliders) in all 15 files,
  inserted after `latticeSpawning.tooltip`; `LangTest` passes (same keys and
  placeholders everywhere, nothing left in English).
- **Compatible with the self-test's config file**: `scripts/selftest.sh` writes only
  `minLattice`, `maxLattice`, `splitsPerTick`; the new keys get their defaults
  (checked in the verify phase and in `GBConfigTest`).

### 2. Level allow/deny list and map mods (`compat/LevelLists`, `mixin/MixinMinecraftServerLevelLists`)

`MinecraftServer.getAllLevels()` returns the levels without lattice levels to callers
on the deny list. The caller is the class of the frame above `getAllLevels` (one
`StackWalker` step, cached per class). Entries are class name prefixes (`"xaero.map."`);
an entry without a dot is a package (`"journeymap"` = `journeymap.`). Built in:
JourneyMap and Xaero's map mods. `latticeLevelsDeny` adds entries,
`latticeLevelsAllow` takes entries out again, built-in ones too. Minecraft, the
loaders and this mod itself are never filtered. Nothing here needs the mods present.

What the jars for 26.3 actually do (read with `javap`, not run):

| Mod (version) | `getAllLevels` | level load events | Result |
|---|---|---|---|
| JourneyMap 6.0.12 | `journeymap.common.helper.DimensionHelper` (its dimension list) and `journeymap.common.util.JourneyMapTeleport` | none | on the built-in list: without it every lattice level would be offered as a dimension |
| Xaero's Minimap 26.6.3 | none | none | nothing to skip in this version; on the list as a precaution (`xaero.minimap.`, `xaero.hud.`, `xaero.common.`, `xaero.map.` for the World Map, which was not read) |
| Open Parties and Claims 0.34.1 | none | none | not on the list (its package `xaero.pac.` is deliberately left out) |

"Map mods render the world's covers and splits by their aggregate colour" (17) is not
built: on the client the map mods read the player's world, where a split or cover is
the marker block; what colour they draw for it was not looked at (open item 3).

### 3. Claims (Open Parties and Claims 0.34.1)

No code was needed: P4 rest fires the loader's break, attack and use events in the
player's world at the world block (D120), and that is what OPAC listens to
(NeoForge: `BreakBlockEvent`, `PlayerInteractEvent.LeftClickBlock` /
`RightClickBlock`, read from `xaero.pac.common.event.CommonEventsNeoForge`).
`SelfTestCompat.claims` runs only when the mod `openpartiesandclaims` is loaded:
it claims a chunk for another player through OPAC's API (by reflection, no compile
dependency), then a stranger breaks a 1/2 stone inside the claim (must fail, the stone
stays) and one outside (must work), and the use event is asked at both places.
See "How verified" for the runs.

### 4. Compat mods for dev runs (`gradle/gulliverblocks.gradle`)

One catalog of the 26.3 builds, all from Modrinth's Maven
(`https://api.modrinth.com/maven`, group `maven.modrinth`, exclusive content filter),
pinned by Modrinth's version id:

| Name | Mod | Fabric / NeoForge | Pulls in |
|---|---|---|---|
| `sodium` | Sodium mc26.3-0.9.4 | yes / yes | |
| `iris` | Iris 1.12.3 | yes / yes | sodium |
| `jade` | Jade 26.3.5 | yes / yes | |
| `wthit` | WTHIT 21.1.0 | yes / yes (beta) | badpackets 0.12.3 |
| `jei` | JEI 31.25.0.136 (beta) | yes / yes | MezzConfig 0.7.1 |
| `rei` | REI 26.3.824 | yes / yes (beta) | Architectury 22.1.7, Cloth Config 26.3.161 |
| `opac` | Open Parties and Claims 0.34.1 (beta) | yes / yes | Forge Config API Port 26.3.1 (Fabric) |
| `xaero` | Xaero's Minimap 26.6.3 | yes / yes | |
| `journeymap` | JourneyMap 6.0.12 | yes / yes | |

- `-Pcompat=opac,jade` (or `-Pcompat=all`) puts the named mods and what they pull in
  on the run classpath of `runServer` / `runClient`. Without the property nothing is
  added: the default build and self-test are as before.
- `scripts/golden.sh`: `GB_COMPAT=sodium,iris scripts/golden.sh 26.3 fabric` passes
  `-Pcompat=...` to its gradle call (one line).
- `scripts/selftest.sh` was not touched (R4 range's file); Gradle reads project
  properties from the environment, so
  `ORG_GRADLE_PROJECT_compat=opac scripts/selftest.sh 26.3 neoforge` does the same.
- `./gradlew -p versions/26.3/<loader> compatJars -Pcompat=...` downloads the named
  mods and prints the jar paths (to read them with `javap`).

### 5. Jade (`compat/jade/GBJadePlugin`, `GBJadeClient`): loads on the server, client part compile-only

Jade casts its own ray through the player's world, so on a lattice block it would
describe whatever world block lies behind it. The plugin registers a ray-trace
callback (`IWailaClientRegistration.addRayTraceCallback`): when the crosshair's hit
(`Minecraft.hitResult`, refined through the lattices by `MixinMinecraftTargeting`) is
a `LatticeBlockHitResult` of a lattice other than 0, Jade gets a block accessor built
from the client lattice level (`LatticeTargeting.where`): that level, the block's
position in it, its state and block entity, `serverConnected(false)`. Jade then shows
the lattice block's name, mod and harvest line from client data.

Loaded by Jade alone: the `jade` entrypoint in `fabric.mod.json` on Fabric, the
`@WailaPlugin` annotation on NeoForge; without Jade the class is never loaded (the
default self-tests run without Jade and pass). Jade 26.3.5 is a compile-only
dependency of both loaders (the only compat mod the build downloads, like Mod Menu).
Jade also instantiates plugins on a dedicated server, so `GBJadePlugin` names no client
class and the callback lives in `GBJadeClient` (a first version with the callback
inline failed there: verifying the class loaded `ClientLevel`; found by the run below
and fixed). **Verified**: with Jade on a dedicated server of both loaders the plugin
is found and loaded ("GBJadePlugin loaded"). **Not verified**: the callback itself,
which only runs in a client.

## Decisions

| # | Decision | Why |
|---|---|---|
| D220 | `maxSplitCellsPerChunk` counts split **world** cells (lattice-0 split markers) per world chunk, default 4096, range 256..98304. It is enforced where a world cell would become split: `LatticeOctree.place` (refusal `SPLIT_CAP`, nothing changed) and the vanilla-write guard. Cells that are split already take content without limit; removing content that joins a cell back frees the budget; the 1.x migration is exempt | the count is in the world chunk's own sections, so it needs no lattice level loaded and survives restarts without saved data; each split world cell bounds the fine content under it (at most 8^-minLattice cells), which is the memory row of 19; refusing at the split keeps the octree valid (no half-made chains); migration must never drop content that exists (D173) |
| D221 | The bandwidth cap is `latticeBandwidthKB` (KB/s per player, default 256): a byte allowance per viewer, refilled per tick up to one second's worth, charged with the encoded chunk data after sending; the order is nearest first over all lattices. `latticeChunksPerTick` stays as a second limit. Updates to chunks a player already has are never held back | 19: "per-player lattice bandwidth cap, farthest sections first deferred"; sorting per lattice level would let a far chunk of one lattice go before a near chunk of another; charging after sending means a chunk bigger than the allowance is never stuck; holding back block updates would show a stale world |
| D222 | `latticeRenderDistance` is one number in world chunks (2..32, default 32) for all lattices below 0, measured horizontally to the section's nearest point; lattices above 0 are always drawn | 19 says "per lattice"; one slider that fine lattices share is what a player can use, and a per-lattice table can still be added to the file. Big blocks stand on invisible covers, so not drawing them would open holes; at the default the setting limits nothing, as before |
| D223 | The allow/deny list filters `MinecraftServer.getAllLevels()` by the calling class (class name prefix; no dot = package). Built in: JourneyMap and Xaero's map mods. The two lists are in the config file only, not on the screen. Minecraft, the loaders and this mod are never filtered | 17: "known problem mods get a tiny compat patch that skips them (an allow/deny list in the config)". One hook covers every such mod without compiling against any; a class prefix needs no loader-specific lookup from class to mod and also works for a library inside a mod; a wrong entry for the game itself would stop lattice levels from ticking and saving, so it is impossible |
| D224 | Claims need no module: the loader events of D120 are the contract, checked against the real Open Parties and Claims in an optional self-test run (`-Pcompat=opac`), through OPAC's API by reflection | a compile dependency for a test would put a claims mod into every build; OPAC's handlers were read from its jar and are exactly the events P4 fires |
| D225 | Compat mods come from Modrinth's Maven only, pinned by version id, behind `-Pcompat`; nothing is added to a run without it. Only mods with a plugin class in `gulliverblocks.compat` are compile-only dependencies | one repository with an exclusive content filter; a version id can't be re-pointed the way a version number can; the default build and self-test must not depend on any of them at run time |
| D226 | EMI and Create modules wait: neither has a 26.3 release (Modrinth, 2026-12-08) | code against a guessed API can't be compiled or tested; the catalog takes one line each when they ship |
| D227 | Jade is handed the lattice block through its ray-trace callback, with Jade's server data off for lattice blocks; WTHIT, JEI and REI plugins are not written | Jade does its own ray cast, so without the callback it names the wrong block: that is a bug with Jade installed, not a missing feature, and the callback API fits in 20 lines; the server would look the lattice position up in the player's world, so server data stays off until lattice positions are sent. The other three need a window to be judged at all (a selector widget, item display) and were left out when the round was cut short |
| D228 | Sodium and Iris get no code this round; what was read from Sodium 0.9.4's jar is recorded for the client work (below) | the fix touches the renderer's frame hook and can only be judged in a game window, which this package may not open |

## How verified

- `scripts/quickcheck.sh`: OK 26.3/fabric, OK 26.3/neoforge (build, all unit tests,
  mixin checker; the Jade plugin compiles on both loaders). New unit tests:
  `GBConfigTest` (defaults of the new options, the lists round trip and are cleaned, a
  file without the new keys), `compat/LevelListsTest` (built-in list, config adds and
  takes out, the game and this mod are never filtered, OPAC's package is not a map
  mod), `client/LatticeRenderDistanceTest`; `LangTest` covers the new keys.
- Server self-test, new part `debug/SelfTestCompat` (index 12), 22 checks in the
  place phase and 3 in the verify phase:
  - split cap (cap set to the chunk's count + 3 for the test): three 1/2 stones split
    three world cells; a fourth cell is refused with `SPLIT_CAP` and stays air; a
    cell that is split already still takes blocks; the next chunk is not affected; a
    vanilla `setBlock` into the 1/2 level can't split a fourth cell; `placeQuiet`
    (migration) is not capped; removing pieces joins cells back and frees the budget;
    with the default cap the vanilla write works; the octree is valid;
  - level lists: the server's list holds lattice levels; a probe class standing in
    for another mod sees them, on `latticeLevelsDeny` it gets the dimensions without
    any lattice level while the game and this mod still see all, `latticeLevelsAllow`
    takes the entry out again;
  - bandwidth (a viewer outside the player list, three 1/8 stones in three lattice
    chunks 4 blocks apart): at 1 KB/s one tick's allowance lets exactly one chunk
    out, the nearest (200 bytes); nothing more without a new allowance; the next
    tick's worth sends one more and the farthest still waits; at the default
    256 KB/s everything in range follows;
  - verify phase: the split count is recounted from the chunk's blocks after the
    restart and the cap holds against it; the config file written by
    `scripts/selftest.sh` (without the new keys) gave the defaults.
- Results (main baseline 800 + 58, count of `selftest ok` lines; `selftest FAIL` 0
  unless noted):

  | Run | place | verify | result |
  |---|---|---|---|
  | `scripts/selftest.sh 26.3 fabric` (before the OPAC check and Jade were added) | 822 | 61 | PASS / PASS |
  | `scripts/selftest.sh 26.3 neoforge` (same state) | 821 + 1 FAIL | 61 | FAIL / PASS: the known P3 portal flake ("second arrival" at lattice -3, SESSION_PROMPT "Known flakes"), not from this package |
  | `ORG_GRADLE_PROJECT_compat=opac scripts/selftest.sh 26.3 neoforge` (final code, OPAC 0.34.1 loaded) | 829 | 61 | PASS / PASS |
  | `ORG_GRADLE_PROJECT_compat=opac scripts/selftest.sh 26.3 fabric` (final code, OPAC 0.34.1 + Forge Config API Port) | 829 | 61 | PASS / PASS |
  | `scripts/selftest.sh 26.3 neoforge` (before the Jade plugin was split) | 822 | 61 | PASS / PASS |
  | `scripts/selftest.sh 26.3 fabric` (same state) | 822 | 61 | PASS / PASS |
  | `scripts/selftest.sh 26.3 fabric` (**final code**) | 822 | 61 | PASS / PASS |
  | `scripts/selftest.sh 26.3 neoforge` (**final code**) | 822 | 61 | PASS / PASS |
  | `ORG_GRADLE_PROJECT_compat=jade,journeymap,xaero scripts/selftest.sh 26.3 neoforge place` | 819 + 3 FAIL | | the server starts with all three, the Jade plugin loads; the 3 failures are P7's villager checks (bed at night, morning, golem), see below |
  | same on fabric | 821 + 1 FAIL | | as above; the failure is P7's "at night it walks to the bed" |
  | `ORG_GRADLE_PROJECT_compat=jade` / `=journeymap` / `=xaero` `scripts/selftest.sh 26.3 fabric place`, one mod per run (final code) | 822 each | | PASS, PASS, PASS |

  New checks: 22 + 3 per loader in the default runs, 7 more with OPAC.

  The P7 villager checks are a known flake (SESSION_PROMPT: 2 of 7 runs in one
  agent's runs). Here they failed in both runs with Jade, JourneyMap and Xaero's
  Minimap together and in none of the 7 runs without those three (4 default, 2 with
  OPAC, 1 before the patches), so one of the mods may make it more likely
  (each of the three alone passed once on Fabric, so it is the combination, the extra load, or chance: two runs are not enough to tell). Every `R4 compat` check passed in all of these runs.
- The 7 OPAC checks, identical on both loaders: the chunk is claimed for another
  player through OPAC's API and the chunk beside the area is not; two 1/2 stones
  placed; `Hands.breakBlock` by a stranger inside the claim returns false and the
  stone is still there; outside the claim it breaks; the use event at the claimed
  world block comes back refused (NeoForge `Pass` with block and item denied, Fabric
  `Fail`; the attack event is refused too) and allowed outside. The stranger is a
  `ServerPlayer` subclass without a connection, which OPAC may treat as a fake
  player; either way the decision is OPAC's and differs by claim.
- Not verified at run time: everything client-side (render distance hook, settings
  screen layout, Jade plugin), JourneyMap / Xaero with a running game.

## Read from Sodium 0.9.4 (for whoever runs the client with it)

`net.caffeinemc.mods.sodium.mixin.core.render.world.LevelRendererMixin` wraps
(`@WrapOperation`) the call of `LevelRenderer.prepareChunkRenders(Matrix4fc, boolean)`
and returns its own `SodiumChunkSection` without calling vanilla's method. Our
`MixinLevelRendererLattice` calls `LatticeRenderer.beginFrame` from the HEAD of
`prepareChunkRenders` / `prepareChunkRendersIndirect`, so **with Sodium `beginFrame`
is never called**: `modelView` keeps its first value (identity), `sectionInfos.endFrame()`
never runs (the section UBO storage is never recycled) and `frameCamera` is never
reset. Expected picture: lattice content drawn with a wrong rotation, if at all. The
injections at `ChunkSectionsToRender.renderGroup` / `renderOit` inside
`executeSolid`, `executeClassicTransparency` and `executeOit` are not touched by
that mixin class, so they should still apply. Likely fix: begin the frame where both
paths pass, e.g. inject in the method that computes `terrainMatrix` (LevelRenderer
line ~268 in the decompiled 26.3 source) or derive the matrix from
`CameraRenderState.viewRotationMatrix` (vanilla's `terrainMatrix` is a copy of it) in
`submitBlockEntities`, which Sodium leaves alone. Iris was not read.

## Runs the integrator still has to do (client; none was run here)

1. `scripts/golden.sh 26.3 fabric` and `... neoforge` without compat mods: the
   `LatticeRenderer` hook for `latticeRenderDistance` must not change a picture
   (default 32 chunks; the golden scene is nearer than that).
2. `GB_COMPAT=sodium scripts/golden.sh 26.3 fabric` (and neoforge): expected to fail
   or draw lattices wrongly until `beginFrame` is called with Sodium (see above).
   Then `GB_COMPAT=sodium,iris` with and without a shader pack.
3. `GB_COMPAT=jade scripts/golden.sh 26.3 fabric keep` is not enough for Jade: it
   needs a look. `./gradlew -p versions/26.3/fabric runClient -Pcompat=jade` (and
   neoforge): aim at a 1/8 block, a 2x block, a 1/8 chest and a normal block; Jade
   must name the lattice block (not the world block at the lattice position), and
   nothing may be logged by `GBJadePlugin`.
4. Settings screen (also on P8-ship's play-test list): nine options; at GUI heights
   where they don't fit, two columns; the three new sliders with their tooltips;
   `latticeRenderDistance` 2 hides 1/8 content beyond 32 blocks and big blocks stay.
5. `runClient -Pcompat=journeymap` and `-Pcompat=xaero`: the game starts, the maps
   draw, JourneyMap's dimension list shows no `gulliver_blocks:lattice/...` entry;
   note what a split and a cover look like on the maps.
6. `runClient -Pcompat=jei`, `-Pcompat=rei`, `-Pcompat=wthit`: the game starts and a
   world loads with each (no plugin of ours yet; this only shows nothing breaks).

## Open items

1. Sodium: `beginFrame` (above). Iris: not read, not run.
2. WTHIT tooltips, JEI / REI scale selector or scaled-item display (11.3): not
   written. Jade: no "scale" line in the tooltip yet, no server data for lattice
   block entities (a furnace's progress), not run in a client.
3. Map mods: the colour of splits and covers on the maps (17's "aggregate colour").
   Xaero's World Map was not read.
4. EMI, Create: wait for a 26.3 release (D226).
5. `latticeRenderDistance` is one value, not per lattice (D222); lattice block
   entities are not limited by it.
6. The bandwidth cap charges chunk payloads only (not light or block updates) and
   counts bytes before the connection's compression.
7. The level lists name code by class prefix; a mod id is not resolved to its
   packages. Calls of `getAllLevels` through a lambda or a library on behalf of a
   listed mod are judged by the frame that makes the call.
8. Other `getAllLevels` iterators (17 lists none by name beyond map mods): no mod was
   found that needs an entry; `fireLevelLoad` still announces lattice levels to
   listeners of the loader's level-load event.
9. OPAC: only breaking and the use event were run against it; placing through
   `Hands.place` goes through the same use event; entity and explosion protection
   inside lattices was not looked at.

## Shared code touched

- `GBConfig` (+3 options, +2 lists, `LISTS`, list cleaning; calls `LevelLists.reload`).
- `lattice/octree/CellStore` (+`maySplitWorldCell`, default true),
  `lattice/octree/LatticeOctree` (`SPLIT_CAP`, one check in `place`),
  `lattice/LevelCellStore` (split count, `uncapped`), `lattice/LatticeWorld`
  (`splitCells`, the guard's check, `placeQuiet` uncapped, one call in `onWorldWrite`).
- `lattice/LatticeChunkTracker` (`update`'s sending loop rewritten: global order and
  the byte allowance; `sink()`, `grant()` for the self-test).
- `client/LatticeRenderer` (one line in `drawLayers`), `client/GBConfigScreen`
  (two-column layout), new `client/LatticeRenderDistance`.
- `debug/SelfTestPart` (+1 line), new `debug/SelfTestCompat`.
- `gradle/gulliverblocks.gradle` (compat catalog, `-Pcompat`, `compatJars`),
  `scripts/golden.sh` (`GB_COMPAT`, one line), `src/fabric/resources/fabric.mod.json`
  (`jade` entrypoint), 15 language files (+6 keys each),
  `src/test`: `GBConfigTest` (+ lists), new `compat/LevelListsTest`,
  `client/LatticeRenderDistanceTest`.
- Not touched: `scripts/selftest.sh`, `SelfTestP8Ship`, `frame/`, `life/`, `item/`,
  `network/`, `docs/DESIGN.md`, the store text.
