# Round 13 — port to 1.20.1 (2026-12-13)

The last of Gulliver Unbound's versions: Minecraft **1.20.1 on Forge (its main loader), NeoForge 1.20.1 and Fabric**, from
the same source tree as 26.3 … 1.21.1 (D412). Decisions **D470–D481** (rows below; the integrator folds them into
DESIGN.md section 20). No new self-test part: the three targets run the existing checks with main's counts (1332 + 80).

## How the tree serves 1.20.1

- `versions/1.20.1/{forge,neoforge,fabric}`: Gulliver's 1.20.1 toolchain. Forge 47.4.23 and NeoForge 1.20.1-47.1.106 build
  with `net.neoforged.moddev.legacyforge` (Java 17, SRG names in the shipped jar, refmap `gulliver_blocks.refmap.json` from
  Mixin's annotation processor, `MixinConfigs` in the manifest); both are `FORGE` to the preprocessor and share `src/forge`
  (NeoForge 1.20.1 is a fork of Forge with the same packages). Fabric: loader 0.19.5, Fabric API 0.92.12+1.20.1, Mod Menu
  7.2.2, intermediary jar as on 1.21.x. Pack format 15. Jade 11.13.3 in the compat catalog.
- `versions/1.20.1/remap.txt` = 1.21.1's file plus a `1.21.1 -> 1.20.1` section. **New in the preprocessor** (no other
  target's file uses them): a rule that starts with `~` is a regular expression with groups
  (`~(\w+)\.canInteractWithBlock\( gulliverblocks.version.classic.Old.canInteract($1,\s`), and `\e` as a replacement is
  nothing. With them a call whose receiver moves (`stack.get(KEY)` → `KEY.get(stack)`), an argument that doesn't exist yet
  or a packet codec is one line in the remap instead of a block in every caller. Data folders are renamed for targets
  before 1.21 (`recipe` → `recipes`, `loot_table` → `loot_tables`, `tags/block` → `tags/blocks`).
- **`version/classic/`** (whole files `MC < 1.20.5`): the few newer vanilla types the shared code names, with the same
  simple names and methods, so callers stay as they are: `DataComponentType`, `DataComponents`, `BundleContents`,
  `ItemContainerContents`, `PotionContents`, `LodestoneTracker` (views of the stack's NBT, D470), `CustomPacketPayload`,
  `StreamCodec` (D471), `CraftingInput`, `SingleRecipeInput`, `DimensionTransition`, `OwnDimensionType` (D475); `BlockUse`
  (D472), `Draw` (D473), `Landing`; `Old` holds single vanilla methods that came later.
- 55 other new files (mostly `*Classic*`, a few `*Forge`) are whole-file variants of mixins whose target has another shape on 1.20.1; the
  mixins they stand for are `MC >= 1.20.5` there. About 135 files have `//#if MC >= 1.20.5` blocks or 1.20.1 branches
  (newer code first and unchanged; the only reformatting is `ClientInformation.createDefault()` and
  `CommonListenerCookie.createInitial(..)` pulled up to the line before in the self-tests, so a line rule can drop them).
- `scripts/quickcheck.sh` builds the three new targets by default and checks Forge and NeoForge against the loader's patched
  jar; **`scripts/check_srg_jar.py`** is `check_remapped_jar.py`'s idea for SRG jars (mixin methods and shadows that kept
  their Mojang name, injector methods, `@At` targets, accessors and invokers without a refmap entry) and runs on both.
  `scripts/check_mixins.py`: a `@ModifyVariable`'s ordinal is no longer read from its `@At`.
- `scripts/prodserver.sh <mc> forge|neoforge`: the shipped jar on a real server (the loader's own installer, checked against
  its sha1, into the gitignored `run-prod/`), the self-test's place phase. It is the Forge branch's script with NeoForge
  1.20.1 added (same file name and arguments, for an easy merge). Fabric: `./gradlew -p versions/1.20.1/fabric prodServer`.

## What had to be redesigned

| | 1.20.5+ | 1.20.1 | D |
|---|---|---|---|
| Scale stamp, portion, wand, 1.x item data | item components | keys in the stack's NBT tag under the same ids, through the same codecs | D470 |
| Bundle boundary | `BundleContents.Mutable` | `BundleItem.add` / `removeOne` / `dropContents` / tooltip | D470 |
| Packets | payload types + stream codecs | one SimpleChannel (Forge), a channel per id (Fabric) | D471 |
| Block use | `useItemOn`, then `useWithoutItem` | one `BlockState.use` that reads the hand | D472 |
| Section meshing, view rotation, baked quads with alpha | `SectionCompiler`, render system matrix, alpha argument | own loop over `renderBatched`/`renderLiquid`, `renderLevel`'s pose stack, a fading vertex consumer | D473 |
| Menu range, food, potions, tool wear, crossbow draw | interface method, food properties, consume, `hurtAndBreak`'s enchantment call, charge time with user | block entities' own calls, `FoodData` from the item, `shrink`, inside `hurt`, the stack's remembered user | D474 |
| Portal arrival, respawn, dimension type | `TeleportTransition`/`DimensionTransition`, direct holder | `Entity.findDimensionEntryPoint`, `PlayerList.respawn`, a holder that names the parent's key | D475 |
| Eye height, riding offsets | scaled with the dimensions' attachments | asked unscaled and scaled; boat seat and rider offset scaled where the boat seats | D476 |
| Melee reach | attack box | (2 x width)² + target width, per goal | D477 |

## Decisions

| D | decision | why |
|---|---|---|
| D470 | Before 1.20.5 Lilliput's item data (scale, portion, wand state, 1.x's scaled block) are keys of the stack's NBT tag named as the components (`gulliver_blocks:scale`), read and written with the components' own codecs by `version/classic/DataComponentType`; removing the last key removes the tag. A bundle's items are stripped and stamped in `BundleItem`'s own methods; an item of another scale isn't even taken out of its slot | 1.20.1 has no components. One type behind the same call shape keeps every caller the newer versions' line; the same ids and codecs make the data readable by eye and by a later converter; a tag left empty would stop the stack from merging with a fresh one |
| D471 | Before 1.20.5 a packet is its record with its id: Forge and NeoForge register the packet table as one optional SimpleChannel (`main`, version checked), Fabric sends each on the channel of its id; both decode off the main thread and handle on it. The scaled-home packet follows vanilla's pairing bundle instead of riding in it | no payload registry exists; these are Gulliver's 1.20.1 channels. A custom packet can't be put into 1.20.1's pairing list (a list of vanilla client packets handled in order), and the client must know the entity first |
| D472 | Before 1.20.5 a block use whose held item Lilliput refuses (another lattice's item into a machine, an item too big to hold) is vanilla's use with the main hand emptied for the call, nothing for the off hand; discs and books, which insert themselves by `useOn`, are refused there and, for lattice blocks, used inside the framed block use so they are stripped like every inserted item | `BlockState.use` has no "with item" half to refuse; an emptied hand is what the newer versions' second half (`useWithoutItem`) sees |
| D473 | Before 1.20.5 a lattice section is meshed by Lilliput's own loop (vanilla's `RebuildTask.compile`: fluids, then the block's render types, vanilla's renderers, one buffer per chunk layer, translucent quads sorted from the camera; markers' fluid left out as D164), and everything drawn outside the terrain layers starts from the pose stack `renderLevel` was given; drawing, scaling and offsets are D453's | 1.20.1's compiler is a private part of its chunk dispatcher, and its view rotation lives in that pose stack, not in the render system's matrix |
| D474 | Where 1.20.1 has no point of its own for a law, it is asked where the same thing happens: a menu's distance in the block entities' calls of `Container.stillValidBlockEntity` (Forge 1.20.1's Mixin 0.8.5 can't inject into an interface), a bite's share in `Player.eat`'s food data call and `LivingEntity.eat`'s `shrink`, a potion's in its effect list, tool wear on what `ItemStack.hurt` adds after the enchantments, a crossbow's charge time for the body that last started using that stack | the laws (9.5, 10.2, 10.3, 9.2) are the same; these are the last points before vanilla applies the value |
| D475 | Before 1.21 a lattice portal answers `findDimensionEntryPoint` when its arrival is in the asked dimension; a respawn point in a lattice level makes the new player in the world, at the mapped place, and the rest of `PlayerList.respawn` runs on the world; a lattice level's dimension type holder carries its parent's registered key | 1.20.1's entity finds its arrival itself, its player list owns the respawn, and its `Level` refuses a dimension type without a key (used only in respawn packets, which lattice levels never send) |
| D476 | Before 1.20.5 a scaled or framed body is asked its eye height with its unscaled dimensions and the answer is scaled (constants included: a player's 1.62, primed TNT's 0.15); a body's dimensions are scaled once, at the living body's (players, armor stands and the three mobs with pose dimensions at their own); a boat's seat height and fore-aft offset scale with its lattice, a rider's own offset with its size (without Gulliver's share, which Gulliver applies) | 1.20.1 keeps eye heights, seats and riding offsets as constants in code; the newer versions scale them with the dimensions |
| D477 | Before 1.20.5 a mob's squared melee reach, (2 x own width)² + the target's width, takes the target's width times the mob's size; spiders, killer rabbits and polar bears (4 + width) have the 4 in their own blocks | adding blocks to square blocks doesn't scale: a 1/8 spider would hit from two blocks away (sixteen of its own). Ravagers, vindicators on ravagers and axolotls keep vanilla's formula (Open) |
| D478 | Self-test stations of features 1.20.1 doesn't have run the same law on what it has, keeping the count (D452's rule): a dropper for the crafter's menu range, a water cauldron for the vault, a lava cauldron for the decorated pot (it holds nothing yet), a leashed chicken for the leashed boat; explosion damage is whole points (the expected range is cut the same way); an arrow's knockback has the arrow as attacker; the test arrow without owner is made and born directly (a bow's and a dispenser's go through their items). Server properties as D456 | the laws must hold on 1.20.1 too; only vanilla's mechanics differ |
| D479 | Before 1.20.5 a player without a connection is paired with no entity, and Forge's block-break hook doesn't tell it anything; a connection without a netty channel has no mod channels | the self-test's players have no connection: the newer versions ask the chunk view (empty then), 1.20.1 only the distance, and Forge sends without asking. No real player is without a connection |
| D480 | Forge 1.20.1 and NeoForge 1.20.1 are one source set (`src/forge`, preprocessor flag `FORGE`); a patch only one of them has is hooked with `require = 0` (NeoForge's rider resync in the vehicle packet) | the fork changed a few methods, not its API; a second set would be a copy |
| D481 | The self-tests' body sizes (`Bodies.TEST`) are in a locked map, asked only after a test gave a size (all versions; the one change to shared code that other targets run). With Gulliver on 1.20.1 a split slime's children get their parent's Gulliver size | world generation makes entities on its own threads, and on 1.20.1 every one of them asks its size while it is made (the eye height): an unlocked `WeakHashMap` read there while the server thread writes can lose or mix up entries. One early run had P3's normal pigs move as 1/8 ones and no later one did; this is the likely cause, not a proven one. Gulliver passes a size on in conversions only, and a slime's split is none before 1.21.2 |

## Verified (this branch)

Final code: **7396618** for every row but the last (later commits change this note only). Counts are `selftest ok` lines of
the place and verify logs; every row but the last had 0 failures.

| Run | Result |
|---|---|
| `scripts/selftest.sh 1.20.1 forge` | **1332 + 80** |
| `scripts/selftest.sh 1.20.1 neoforge` | **1332 + 80** |
| `scripts/selftest.sh 1.20.1 fabric` | **1332 + 80** |
| `scripts/prodserver.sh 1.20.1 forge` (the shipped SRG jar on a Forge 47.4.23 server from its installer, Java 17, place phase) | **1332** |
| `scripts/prodserver.sh 1.20.1 neoforge` (the shipped jar on NeoForge 1.20.1-47.1.106) | **1332** |
| `./gradlew -p versions/1.20.1/fabric prodServer` (the shipped intermediary jar on a Fabric 0.19.5 server) | **1332** |
| `scripts/golden.sh 1.20.1 forge` | **PASS**: 41 client checks, all 24 lattice pictures match lattice 0's |
| `scripts/golden.sh 1.20.1 fabric` | **PASS**: 41 + 24 |
| Spot `scripts/selftest.sh 1.21.1 fabric` | **1332 + 80** |
| Spot `scripts/selftest.sh 26.3 neoforge` | **1332 + 80** |
| `scripts/quickcheck.sh` (all fifteen targets: build, JUnit, mixin checker; remapped-jar check on obfuscated Fabric, SRG check on Forge and NeoForge 1.20.1) | **OK** on all fifteen |
| `scripts/selftest.sh 1.20.1 forge` with Gulliver 1.7.0's Forge jar (`GB_SELFTEST_GULLIVER_JAR`) | **1374 + 80** (the extra stations are Gulliver's) |
| `scripts/itemcheck.sh 1.20.1 forge` (at 190266f, before the last server-side fixes) | 41 ok, 6 FAIL: the fishing line's stations, see Open |

How the first full Forge runs grew: 1037 + 273 FAIL at the first run that finished; 1112 + 205 once lattice levels were in
Forge's cached level array; 1329 + 3 once the self-test's players had no dummy connection; then the explosion's whole
points (D478) and the bobber's luck (Open). NeoForge's first run failed the five steered-boat stations (D480's rider
resync); Fabric's first run passed.

Runtime failures found and fixed on the way: the abstract `getPickupItem` injection and the `serverTick` rename that also
hit the bell (server didn't start), the unregistered dimension type (D475), Forge's cached level array (no lattice ticks),
a living body's dimensions scaled twice (`getDimensions` calls its super there), eye heights and riding offsets in blocks
(D476), item frames that set their box themselves, arrows and dispensed arrows without their item's scale (D450's new
points), the beacon's 1.20.1 tag in its station.

## Open

- **Golden light reference**: the known flake (R12 "Open", every target) also shows here: the first of three Forge runs read
  lattice 0's world light across the chunk border at x 1599 as 0 and failed the light check and the night pictures; the
  other two passed, as did both Fabric runs. That first run started while a server self-test and another checkout's builds kept the machine busy.
- **The fishing line's start** (R12 fishline, D442–D444) has no counterpart before 1.21.2, as on 1.21.1: six of the item
  check's 47 stations fail for it ("nothing drawn": its probes are in the render-state mixins). Gulliver's held-item
  correction likewise.
- **1.21.1's wand look (found here, not changed)**: `GulliverBlocksFabricClient` and `GulliverBlocksNeoForge` register the
  wand's extra models inside a block that is only active on 1.21.2+ (the 1.21.1 branch is a comment), so on 1.21.1
  `WandRendererClassic.models` stays null and the wand has no GUI, recharging, sparkle or glow model (read in the source,
  not run; `scripts/itemcheck.sh 1.21.1` would show it). 1.20.1 registers them on all three loaders, and its item check
  shows the wand with block and glow. The fix is to call `NeoForgeClientModels.init(modBus)` and the Fabric lines for
  `MC < 1.21.2` as 1.20.1 does.
- **Known flake**: "R6 projectiles: the 1/8 bobber floats in 1/8 water" needs one of 20 ticks with the bobber under the
  surface, and its bobbing is random: 2 of about 14 runs here had none ("0/20 ticks in water", every other number as
  always). passing runs had between 3 and 12; rerun.
- **1.21.1 with Gulliver** probably has two of the differences found here and wasn't run (no local 1.21.1 jar of Gulliver
  1.7.0): a split slime's children without their parent's Gulliver size (`Lineage.keepBody`), and the R5 fluid stations'
  exact 0.125 (vanilla measures from the box less 0.001).
- Not run on 1.20.1: golden images on NeoForge (the same classes as Forge's), the item check on NeoForge and Fabric, the
  player scenario, the frame check, claims (Open Parties and Claims), Jade in a client (compiled against 11.13.3).
- Melee reach (D477): ravagers, vindicators riding them and axolotls keep vanilla's formula across sizes.
- `./gradlew -p versions/<mc>/fabric prodServer` keeps `run-prod/world`: delete it before a second run (a run on a used
  world failed thousands of stations here). `scripts/prodserver.sh` deletes it.
- `scripts/golden.sh` and `scripts/selftest.sh` close every game JVM of their checkout when they end, the Fabric
  `prodServer` included: run them one after another.


## For Forge 1.21.1 and newer

- The Forge classes here (`src/forge`) are 1.20.1's: `SimpleChannel`, `FMLJavaModLoadingContext.get()`,
  `ConfigScreenHandler`, `net.minecraftforge.common.ForgeHooks`. Forge 1.21.x has the component and payload versions of the
  shared code, so its loader classes are the only new part; conditions that mean "Forge's patches" are now
  `NEOFORGE || FORGE` in the fluid heights, dig speed, redstone (`canConnectRedstone`, weak power) and the cached level array
  (`markWorldsDirty`: without it lattice levels never tick, and every scheduled tick, piston and fluid of a lattice fails
  while the rest passes).
- Forge runs Mixin 0.8.5: no injector into an interface mixin, and an `@Inject` handler takes all of the target's arguments
  or none (Fabric's Mixin allows some); the annotation processor rejects one mixin with two targets whose methods have
  different SRG names (`MixinObserverFrontForge`).
- `@Inject` into an abstract method passes the checker and fails at start (`AbstractArrow.getPickupItem`).
- `scripts/check_srg_jar.py` needs a refmap; on a Forge version with Mojang names at run time there is nothing for it to check.
