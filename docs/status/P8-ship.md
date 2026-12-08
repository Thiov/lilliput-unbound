# P8 Ship, round 3: 1.x migration, config and settings screen, languages, page band ticks (status)

Updated 2026-12-08. Minecraft 26.3, Fabric and NeoForge. DESIGN.md 18 (migration),
19 (budgets), 5.3 (bands), roadmap row P8. Branch `worktree-agent-a65fd2c3d66b9511c`
(based on main 63ce2ee). Compat modules (Sodium, Iris, Jade, JEI/EMI, claims, Create)
are not part of this round.

## Built

### 1. Migration of 1.x worlds (`migrate/`)

1.x (mod id `gulliverblocks`, Minecraft 26.1.2 and later) kept scaled blocks in two
block entities and scaled items in one item with a component. In 2.x:

- **Blocks.** Neither 1.x block is registered, so their cells read as air (a chunk
  section's palette turns an unknown block into air). Their block entities are taken
  out of every chunk as it is read from disk (`MixinSerializableChunkDataP8` on
  `SerializableChunkData.read`, `Migration.onChunkRead`) and replayed into the
  lattices on the server thread by the end of that tick (`Migration.tick`, called at
  tick start, tick end and server stop from `LatticeLevels`):
  - `micro_host`: each entry (edge 1, 2 or 4 eighths) becomes a real block of
    lattice −3, −2 or −1, its guest data loaded into the new block entity
    (`loadCustomOnly`, as 1.x saved it); each fluid unit of the 8×8×8 water and
    lava arrays becomes a lattice −3 water or lava block with vanilla's level
    (source 0, flow 8 − amount, falling +8). The host's world cell becomes a split
    cell through the octree.
  - `big_block`: the master becomes a block of lattice 1, 2 or 3 with its guest
    data; its world cells become covers through the octree. Fillers carry nothing
    and are dropped.
  - Saved block states are read in both forms: `{Name, Properties}` (what the codec
    of 26.1 and 26.2 wrote, and so what a 1.x save holds) and 26.3's name or
    `{id, properties}`.
- **Off the grid.** 1.x placed entries anywhere on the 1/8 grid and big blocks at
  any world block; lattice cells are aligned. `LegacyLayout` (pure arithmetic):
  entries on their lattice's grid stay, the others move to the nearest free aligned
  position inside the host; a big block off the grid goes to the lattice cell that
  shares the most volume with it, then the other cells it touches.
- **Nothing is lost.** What can't be placed (its lattice is disabled in the config,
  the spot is taken) lies there as a scaled item with its block entity data
  (`minecraft:block_entity_data`) that never despawns. Only a block whose mod is gone
  is counted as lost.
- **Items.** `gulliverblocks:scaled_block`, `gulliverblocks:resizing_wand` and the
  component `gulliverblocks:scaled_block` stay registered under their old ids
  (`Legacy`, registered by both loader entrypoints) so saved stacks still decode;
  `MixinItemStackLegacy` turns every decoded stack into today's item in the
  constructor the codecs use: a scaled block becomes the block's own item with
  `gulliver_blocks:scale` (a fluid block its bucket), the resizing wand the Lattice
  Wand. This covers every container, entity and inventory without walking NBT.
- A summary line per tick with conversions is logged
  (`Converted Gulliver Blocks 1.x content: …`).

### 2. Config (`GBConfig`) and settings screen (`client/GBConfigScreen`)

`config/gulliver_blocks.json`. Every value is listed once in `GBConfig.OPTIONS`
(json name, range, step, default, whether it needs the world reopened); the file is
clamped by it, the screen is built from it, the tests walk it.

| Option | Default | Range | Effect |
|---|---|---|---|
| `minLattice` | −3 | −5..−1 | finest lattice (world reopen) |
| `maxLattice` | 3 | 1..5 | coarsest lattice (world reopen) |
| `splitsPerTick` | 4096 | 0..65536 | coarse air cells fine content may split per tick (6.5, 19) |
| `latticeChunksPerTick` | 24 | 1..256 | lattice chunks sent per player per tick (`LatticeChunkTracker`; the network cap of 19) |
| `randomTickBudgetMs` | 10 | 0..50, 0 = off | time per tick a lattice of a dimension may spend on random ticks; beyond it the rest of that tick's chunk ticks are skipped, with a warning at most every 600 ticks (`LatticeTicks`, `MixinServerLevelP8Ticks`; 19) |
| `latticeSpawning` | on | | natural spawning per lattice (`LatticeSpawner`) |

A file of an older version keeps its values and gets the new defaults. `GBConfig.apply`
makes an edited config live and writes it; an edited lattice range is written but the
running world keeps its range (`INSTANCE` in force, `SAVED` in the file).

The screen is one row per option (slider over the option's stops or an on/off
button, each with a tooltip), a note line (range applies after reopening the world;
on a remote server: the server's settings apply), Done / Defaults / Cancel; Esc keeps
the edits like vanilla option screens. Vanilla widgets only, common code.
- Fabric: Mod Menu's settings button (`fabric/GBModMenu`, entrypoint `modmenu`,
  `suggests`; compile-only dependency `modmenu_version=21.0.0` through the existing
  block in `gradle/gulliverblocks.gradle`). Mod Menu stays optional.
- NeoForge: the mod list's Config button (`NeoForgeClientConfig`,
  `IConfigScreenFactory`).

### 3. Languages

`assets/gulliver_blocks/lang/`: en_us plus Gulliver's 14 (de_de, es_es, fr_fr, it_it,
ja_jp, ko_kr, nl_nl, pl_pl, pt_br, ru_ru, tr_tr, uk_ua, zh_cn, zh_tw), 41 keys each:
blocks, items, tooltips, the Chisel and Lattice Wand messages, the two 1.x item names
and the settings screen. The mod's name is "Lilliput Unbound" in every language
(creative tab, settings title). Terms per language are fixed in the generator the
files were written from: Lattice (Gitter, treillis, retícula, reticolo, rooster,
siatka, malha, решётка, ґратка, kafes, 格子, 격자, 晶格), Chisel, Lattice Wand,
Gulliver Press.

### 4. Band ticks on pages (P8-pages open item 1)

Band rows of a page are copies of the neighbouring page's border rows and don't tick:
- scheduled block ticks and fluid ticks: `ServerLevel.tickBlock` / `tickFluid` are
  cancelled there (`MixinServerLevelP8Ticks`);
- random ticks: `BlockStateBase.randomTick` and `FluidState.randomTick` are cancelled
  there (`MixinBlockStateP8Bands`, `MixinFluidStateP8Bands`);
- block entity tickers: `LatticeLevel.shouldTickBlocksAt(BlockPos)` is false there.
Tile bands (whole chunks) were already kept from ticking by the level.

## Decisions

| # | Decision | Why |
|---|---|---|
| D170 | 1.x block entities are taken out of the chunk's saved data in `SerializableChunkData.read` and converted by the end of that tick; the 1.x blocks and block entity types are not registered | vanilla drops a block entity it doesn't know, with a warning, as soon as it loads or saves the chunk, so the read is the one place the data is still there; conversion needs the server thread and the lattice levels; unregistered blocks never reach a client or a registry sync |
| D171 | "Once per chunk, versioned" (18) is: the conversion consumes its input, and placing is idempotent (a block already where it belongs counts as done, a fluid unit only goes into an empty cell). No version stamp is saved | the 1.x block entities are gone from the chunk when it is saved again (the chunk is marked unsaved), so there is nothing to run twice; if the server dies before that save, the second run finds its own blocks and changes nothing (self-tested). A stamp would be saved data without a reader |
| D172 | Migration places with `LatticeWorld.placeQuiet`: clients are told, neighbours and shapes are not updated (`onPlace` still runs, so fluids schedule their tick) | the content was valid where it was saved, and its surroundings may sit in a host or chunk that is converted later: a 1/8 torch would pop off before the 1/8 block it hangs on exists |
| D173 | Content off the lattice grid moves onto it: a micro entry to the nearest free aligned position in its host (ties: lower y, z, x), a big block to the cell sharing the most volume with it, then the other cells it touches. What fits nowhere, or whose lattice is disabled, is dropped there as a scaled item with its block entity data and unlimited lifetime | 1.x allowed any 1/8 offset and any world block as a corner, lattice cells are aligned (4); the shift is at most half the block's edge; both halves of a 1.x two-part block (door, bed) have the same offset from the grid and move alike; an item on the ground loses nothing |
| D174 | 1.x's two items and its item component stay registered under the old ids and are converted in `ItemStack`'s `(Holder, int, DataComponentPatch)` constructor: the item by a static `@ModifyVariable` before the stack exists, the component at `RETURN` | every decode path (containers, item entities, player and ender inventories, modded storage) builds stacks there, so no saved format has to be walked; an unknown item id or component would fail the stack's codec and delete it. The component has no network codec: a 1.x stack never exists long enough to be sent |
| D175 | Micro fluid units become lattice −3 liquid blocks with vanilla's level (source 0; flow 8 − amount; falling +8; a full non-source unit is a falling column); a 1.x scaled fluid "block" item becomes that fluid's bucket at that scale; saved block states are read as `{Name, Properties}` and as 26.3's form | 18 "micro fluid voxels become sources/flows of lattice −3"; 1.x's units used vanilla's amounts, so the mapping is `FlowingFluid.getLegacyLevel`; a fluid block has no item, the bucket is what holds it (P5's fine buckets); 1.x ran on 26.1/26.2 and vanilla's data fixers never see a mod's own fields |
| D176 | Band rows of a page don't tick: `tickBlock` and `tickFluid` cancelled in `ServerLevel`, random ticks cancelled in `BlockStateBase` and `FluidState`, block entity tickers through `LatticeLevel.shouldTickBlocksAt(BlockPos)`; counters in `LatticeTicks` for the self-test | a band row is a section inside a ticking chunk, so the chunk test that keeps tile bands quiet can't see it; the owning page already ticks the cell and its result is mirrored (5.3, D107). Cancelling at the tick, not at scheduling, also covers ticks scheduled by `onPlace` of a mirrored copy |
| D177 | `GBConfig` holds exactly the settings that have an effect today, each once in `GBConfig.OPTIONS`. Section 19's `maxSplitCellsPerChunk`, the bandwidth cap in KB/s and `latticeRenderDistance` are not in the file yet; the network cap exists in the unit the tracker works in (`latticeChunksPerTick`); `splitsPerTick` stays the per-tick total it was | a setting that does nothing is worse than none, in the file and on the screen; those three need a mechanism in the octree, the network layer and the renderer (other phases' code). One list keeps the clamp, the screen and the tests from drifting apart |
| D178 | The random-tick budget is per lattice per dimension (all tiles and pages of a lattice share it), measured around `ServerLevel.tickChunk`; when it is used up the remaining chunks of that lattice skip `tickChunk` for this tick. An edited lattice range is written to the file but applies at the next start | 19: "per-lattice tick-time budget, random ticks deferred, never block/fluid ticks"; `tickChunk` is exactly the random ticks of a lattice chunk (weather is the world's). Lattice levels, their geometry and the creative tab exist per range, so a live change would leave levels without a lattice |
| D179 | Languages: en_us and Gulliver's 14; the mod's name is never translated. The settings screen is vanilla widgets in common code, reached through Mod Menu on Fabric (optional, compile-only) and the mod list on NeoForge. The output of the `/gulliver_blocks` debug commands stays English literals | the design names 15 languages without listing them, Gulliver ships these; the owner named the mod "Lilliput Unbound" (2026-12-08); the debug commands print the octree core's free-form reasons and are read on server consoles, where no language file is loaded and a key would print raw |

## How verified

- `scripts/quickcheck.sh`: OK 26.3/fabric, OK 26.3/neoforge (build, all unit tests,
  mixin checker). New unit tests (29): `LangTest` (every language file has exactly
  en_us's keys and the same placeholders, at most the mod's name is still English,
  the name is in the tab and settings title of every language, the chisels share
  their noun, every option has its texts), `GBConfigTest` (defaults, every field is
  an option, clamping, file round trip, an older file, a missing or broken file,
  slider stops, copy/reset/restart), `LegacyLayoutTest` (sizes and lattices, cell
  mapping incl. negative hosts, entries on and off the grid, a full host, 2000 random
  hosts never overlap, fluid levels and packing, big blocks on and off the grid,
  2000 random big blocks), `LatticeTicksTest` (the budget's bookkeeping).
- Server self-test, new part `debug/SelfTestP8Ship` (index 8, area origin 20480):
  - phase 1: the config file is read, out-of-range values are clamped; saved 1.x
    stacks decode (5 stone of 1/8, a 4x oak log, a 1/2 water block as a bucket, the
    wand as the Lattice Wand, a block that no longer exists as nothing; ordinary
    stacks untouched); a 1.x block in a chunk section reads as air; block states read
    in both formats; a micro host in 1.x's save format (entries of 1/8, 1/4 and 1/2,
    a torch on a 1/8 stone, a chest with a guest, one entry off the grid, a water
    source and a flow unit) converts to lattice blocks, the chest holds its 3
    diamonds, the octree is valid, converting it again changes nothing; big blocks: 4x
    gold on the grid over 64 covers, a 2x barrel with its guest's 9 emeralds, a 2x
    iron block off the grid, a filler, a 2x emerald block with no room that lies there
    as a 2x item; 50 ticks later the torch still stands and the water flows as vanilla
    water; a chest gets 1.x stacks for the restart.
  - phase 2: 1.x block entities are written into two saved chunks that are not
    loaded (`ChunkMap.read`/`write`), the chunks then load through the normal path:
    the migration received them, the entries, the guest chest (4 gold ingots), the
    water source, the split cell and the 2x gold block over covers are there, the
    block entities are gone and the chunks unsaved; the chest's 1.x stacks loaded as
    5 stone of 1/8, the Lattice Wand and 2 oak logs of 4x; phase 1's content is all
    back; the octree is valid.
  - `SelfTestPages` (index 6, only with minLattice −5) adds: block entities tick in a
    page's own rows and not in its band rows, a scheduled block tick and fluid tick in
    a band row are swallowed, the bands still match.
- Results (main baseline 623 + 39):

  | Run | place | verify | result |
  |---|---|---|---|
  | `scripts/selftest.sh 26.3 fabric` | 661 | 53 | PASS / PASS (see the note on P4 below) |
  | `scripts/selftest.sh 26.3 neoforge` | 661 | 53 | PASS / PASS |
  | `GB_SELFTEST_MIN_LATTICE=-5 scripts/selftest.sh 26.3 fabric` | 685 | 66 | FAIL (3, not from this round) / PASS |

  New checks: 38 + 14 per loader in the default runs (all `P8 ship`), 3 more in the
  −5 run (`P8` band ticks).

  Two things that are not from this round, both checked against an export of main
  63ce2ee built and run beside this worktree:
  - **−5 run, 3 failures in `P3 gaps` (falling sand at lattice −3)**: "the lattice body
    moves bit-identically … one body was removed", "the sand didn't land as a block of
    its own lattice", "1/8 sand … lands back as a 1/8 block". Main 63ce2ee fails the
    same three with `GB_SELFTEST_MIN_LATTICE=-5` (644 + 52 there). The pages part was
    last run before P3 gaps existed; with −4/−5 enabled the falling 1/8 sand ends as a
    world block. That is `frame/`/`matter/` code, left alone here. Every `P8` and
    `P8 ship` check passes in that run.
  - **Default Fabric run, one flaky P4 check**: "the 1/2 stone dropped one 1/2
    cobblestone in the world" failed in 3 of 6 Fabric place runs of this branch (never
    on NeoForge, not in the −5 run, 0 of 3 on main). The check counts the drop inside
    the broken block's box grown by 0.5; the drop pops off with vanilla's random
    velocity and flies about 25 ticks at 1/2 scale. A logged run shows it start at
    x 12294.27, z 12290.29 and land at x 12295.11, z 12289.68, 0.18 inside the box's
    edge; with another random direction it lands outside. Nothing of this round
    touches item entities in the world. A wider box in `SelfTestP4.drops` would fix it
    (not changed here: another phase's test).

## Open items

1. **Play-test list** (no game window this round): the settings screen has never been
   opened. Fabric with Mod Menu: Mods → Lilliput Unbound → settings; NeoForge: Mods →
   Lilliput Unbound → Config. Check: six rows with their values and tooltips, the
   sliders' stops, Defaults, Done writes `config/gulliver_blocks.json`, Cancel
   doesn't, Esc keeps the edits, the note at the bottom, the remote-server note, the
   screen in a non-English language (long German and Russian rows at width 310).
2. No real 1.x world was at hand: the fixtures are built from 1.x's save code
   (`MicroEntry.save`, `MicroHostBlockEntity.saveAdditional`,
   `BigBlockEntity.saveAdditional`, `ScaledBlockData.CODEC` at 6ef3d7e^). A 1.x world
   of the owner should be loaded once at the play-test.
3. Config: `maxSplitCellsPerChunk`, the bandwidth cap in KB/s and
   `latticeRenderDistance` of section 19, the level allow/deny list of section 17
   (with the compat modules) and Gulliver's `legacyItemRules` (Gulliver's own
   config) are not built (D177).
4. Migration: a dropped item keeps its block entity data, but a big block that moved
   onto the grid can end up to half its edge from where it stood; 1.x's primed scaled
   TNT entities are not converted (they are vanilla TNT entities to 2.x).
5. Pages: `tickChunk` still visits band sections for random ticks (the ticks are
   cancelled; skipping the sections would only be an optimisation); the client and
   the Scale Frame per page stay open as in P8-pages.
6. The two 1.x items have an item model (`assets/gulliverblocks/items`) that was
   never drawn; they can't be obtained, a stack is converted when it is built.
7. Compat modules and the store page: next round.

## Shared code touched

- `lattice/LevelCellStore` (+`quiet` flag, 3 lines), `lattice/LatticeWorld`
  (+`placeQuiet`), `lattice/LatticeLevels` (3 calls to `Migration.tick`),
  `lattice/LatticeLevel` (+`shouldTickBlocksAt(BlockPos)`),
  `lattice/LatticeChunkTracker` (budget from the config, 1 line),
  `life/LatticeSpawner` (config switch, 1 line).
- `GBConfig` rewritten (same file name, the three old fields keep their names).
- `debug/SelfTestPart` (+1 line), `debug/SelfTestPages` (+band tick checks).
- Loader glue: both entrypoints register `Legacy`; `fabric.mod.json` (Mod Menu
  entrypoint, suggests), `versions/26.3/fabric/gradle.properties`
  (`modmenu_version`), `GBModMenu`, `NeoForgeClientConfig`.
- `lang/en_us.json` (tab name "Lilliput Unbound" as on main 98cef12, new keys).
- Nothing in `frame/`, `matter/`, `item/` or the renderer.
