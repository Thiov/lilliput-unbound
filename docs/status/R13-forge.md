# Round 13 — the Forge loader on 1.21.1 … 26.3 (2026-12-13)

Forge joins Fabric and NeoForge on Minecraft **1.21.1, 1.21.10, 1.21.11, 26.1.2, 26.2 and 26.3**, from the same source
tree. Decisions **D490–D494** (rows below; the integrator folds them into DESIGN.md section 20). No new self-test part
and no changed station. Forge 1.20.1 is the 1.20.1 port's (branch `port-1.20.1`, on which this branch stands).

## How the tree serves Forge

- `versions/<mc>/forge`: Gulliver's toolchain (ForgeGradle `[7.0.17,8)`, official names; Forge 52.1.21, 60.1.15, 61.2.1,
  64.1.3, 65.1.3, 66.1.0; Java 21 below 26.1, 25 from there; `eventbus-validator` from 1.21.10 on). Mojang's library
  repository comes before Maven Central, which lacks one of LWJGL's macOS natives. **All six run on Mojang names**, so
  there is no refmap and no reobfuscated jar to check; only Forge 1.20.1 ships SRG names.
- `src/forge`: `GulliverBlocksForge` (entrypoint), `ForgeClient`, `ForgePlatform`, `ForgeNetworking` (one
  optional payload channel), `ForgeHandEvents`, `META-INF/mods.toml`. Written for EventBus 7 (a bus per event, 1.21.6+);
  `//#else` is EventBus 6 for 1.21.1. Forge and NeoForge 1.20.1 replace these files by their own through the overlay
  `versions/1.20.1/forge/src` (D492). The mixin config is named in the jar's manifest; dev runs pass it as an argument.
  The mod uses no MixinExtras, so nothing is shipped for Forge 1.21.1, which has none.
- `FORGE` in the preprocessor is every Forge target, 1.20.1 included; what 1.20.1 does differently is `MC < 1.20.5`.
- `scripts/quickcheck.sh` has the six targets and checks their mixins against Forge's patched jar
  (`versions/<mc>/forge/.gradle/mavenizer/...`); `scripts/check_mixins.py` takes `forge-*` as a loader's jar.
  `scripts/selftest.sh` and `scripts/golden.sh` needed no change. `scripts/prodserver.sh <mc> forge` installs a real Forge server in `run-prod/` and runs the built jar on it.

## NeoForge's hooks and their Forge counterparts

| Hook | Forge |
|---|---|
| Trample (D386) | `getMobGriefingEvent`, `canTrample`, `FarmlandTrampleEvent` (`family/Contact`); 1.21.1 shares 1.20.1's branch |
| Dig speed (D244) | `Player.getDestroySpeed(state, pos)` on all six (NeoForge 21.1: `getDigSpeed`); Gulliver's factor undone in `BreakSpeed` |
| Wear | Forge's five-argument `processDurabilityChange` from 1.21.2 on; 1.21.1 is vanilla's `hurtAndBreak` |
| Fluid types and their heights (D416) | same field `forgeFluidTypeHeight` before 26.1; 26.1+ needs nothing (the frame's own hook) |
| Second water update in `checkFallDamage` | vanilla's no-argument call on every version |
| Cached level array (D413) | `markWorldsDirty()` on every version: Forge 26.3 still has the cache |
| Redstone dust asks a marker (D409) | `canConnectRedstone` on every version, 26.3 included |
| Sapling, crop, piston events | none needed: Forge posts them inside vanilla's methods, which run in the lattice level, as on NeoForge |
| Break and use events (D120) | `BreakEvent`, `LeftClickBlock`, `RightClickBlock`, posted directly. No place event, as on NeoForge (D121) |
| Landing particle, shears, section compiler | Forge keeps vanilla's signatures: the Fabric branches apply |
| Pairing packets (the home message) | a channel's payload can't go in vanilla's payload packet: `ForgeNetworking.packet` |
| Wand look (D360, D455) | no item-model-type event: the id map through `ItemModelsAccessorR6W`, as on Fabric; 1.21.1 `ModelEvent.RegisterAdditional` |
| Painting support on 26.3 (D342) | Forge's patch scans with `forEachUntil` instead of `allMatched` |
| Jade plugin | left off (no Jade build pinned for these Forge versions) |
| Block outline before 26.1 | Forge calls `extractBlockOutline` for hidden outlines too and says so: the lattice outline only when shown |
| Main pass on 26.2 | Forge keeps vanilla's `addMainPass` (NeoForge adds a matrix): the Fabric branch |

## Decisions

| D | decision | why |
|---|---|---|
| D490 | On Forge 1.21.1 an axe that strips a lattice's log plays vanilla's strip sound (`MixinAxeItemStripSoundForge`); logs of the world are left as Forge has them | Forge 52's `AxeItem` takes the stripped state from the block before vanilla's code that also plays the sound, so stripping is silent; Forge plays it again in the versions from 1.21.10 on that this mod builds for. D324 says the user and a bystander hear it once |
| D491 | On Forge 26.1.2 and 26.2 a click on a bundle asks the bundle's count where the bundle or the clicked items are scaled (`MixinBundleItemCountForge`, not required); plain bundles are left as Forge has them | these Forge builds refuse clicks on stacked bundles by the count of the **other** stack, so nothing but a single item goes in and nothing comes out (26.3's Forge asks the bundle again). The laws of 10.4 and 12.3 need a working click |
| D492 | `src/forge` is written for Forge 1.21.1 and newer; 1.20.1's loader module (SimpleChannel, EventBus 6, SRG names) is the overlay `versions/1.20.1/forge/src/java`, same file names | the network, registry and entrypoint code have almost no line in common; an overlay is Gulliver's layout too |
| D493 | On Forge the home message of a pairing is sent as the channel's own packet, and a lattice's markers answer `canConnectRedstone` on every version | Forge's payload codec casts to its own payload class, so vanilla's packet around our payload can't be encoded; Forge 26.3 still asks `canConnectRedstone`, not 26.3's `shouldRedstoneWireConnectTo` |
| D494 | No Jade plugin on Forge from 1.21.1 on | no Jade build for these Forge versions is pinned; the mod runs without it |

## Verified (this branch)

Counts are `selftest ok` lines, place + verify; every target has main's counts (26.3 and 1.21.1: 1332 + 80). Every
station is main's, unchanged.

| Target | quickcheck | `scripts/selftest.sh <mc> forge` | shipped jar on a real Forge server (`scripts/prodserver.sh`, place) | `scripts/golden.sh <mc> forge` |
|---|---|---|---|---|
| 1.21.1 | OK | **1332 + 80**, 0 failures (three runs since D490, the last on the final code) | **1332**, 0 failures | **PASS**, first run (41 client checks) |
| 1.21.10 | OK | **1332 + 80**, 0 failures | **1332**, 0 failures | not run |
| 1.21.11 | OK | **1332 + 80**, 0 failures | **1332**, 0 failures | not run |
| 26.1.2 | OK | **1332 + 80**, 0 failures | **1332**, 0 failures | not run |
| 26.2 | OK | **1332 + 80**, 0 failures | **1332**, 0 failures | not run |
| 26.3 | OK | **1332 + 80**, 0 failures (four runs, the last on the final code; one of them had 4 failures, below) | **1332**, 0 failures | **PASS**, first run (41 client checks) |

Spot check `scripts/selftest.sh 26.3 neoforge`: **1332 + 80**, 0 failures. `scripts/quickcheck.sh` (all 21 targets): **OK** on
all 18 from 1.21.1 up at 528b5db; the three of 1.20.1, 26.3 Forge and 1.21.1 Forge on the final code.

**Which code ran**: the golden images, the shipped jars of 1.21.1 and 26.3 and the self-tests of 1.21.10 and 1.21.11 ran
before `port-1.20.1` was merged; 26.1.2, 26.2 and the spot check after its first merge; 1.21.1 and 26.3 once more with
all of it (190266f). On Forge 1.21.x the merges change only names, comments and an accessor's `remap` flag (compared
on the preprocessed sources), plus mixins of 1.20.1's that this branch keeps to `MC < 1.20.5`
(`MixinVehicleRiderResyncForge`, `MixinForgeHooksNoConnection`, `MixinNetworkHooksNoChannel`: later Forge needs none).
The last merge (b1e4956) brings only such a mixin and 1.20.1's build files; quickcheck ran on it, no server run. 1.21.1 and 26.3
passed their self-tests once more on the final code (942a39a): 1332 + 80 each.

Failures on the way:

- 1.21.1, first run: 1331 + 1 FAIL, the axe's sound on a 1/8 log (Forge 52's bug, D490).
- 26.1.2 and 26.2, first runs: 1325 + 7 FAIL each, the same seven bundle checks (Forge's bug, D491).
- 1.21.1, first run of the shipped jar: the server ran out of memory, because `prodserver.sh` capped the heap at 3 GB; the
  cap is gone (the dev runs have none).
- **26.3, second self-test run: 1328 + 4 FAIL, 80 in verify; the rerun of the same code passed.** The four are P5's checks at place
  tick 1 that look an entity up in the world right after adding it (exported item, broken stone's drop, XP, mob). The
  item's position was right and only the lookup came back empty. That fits the known hazard that an entity added one
  tick after its chunks are forced is not found until their entity storage has loaded (D182, R4-range.md, finding 4);
  it was not proven for this run. The 20 other complete place runs of this package passed these checks. Waiting for the chunks
  in P5 would be the fix, for every loader; the self-test was left alone here.

## Open

- **Two loader bugs are only repaired for scaled things** (D490, D491): in the plain world, stripping a log is silent on
  Forge 1.21.1, and bundles take and give nothing by click (more than one item) on Forge 26.1.2 and 26.2, with or
  without this mod. A newer Forge build may have them fixed; the targets keep Gulliver's pinned builds.
- **The wand's extra models are not registered on 1.21.1 Fabric and NeoForge** (found while porting, not changed):
  `GulliverBlocksFabricClient` has its 1.21.1 branch inside an outer `//#if MC >= 1.21.2`, and `GulliverBlocksNeoForge`
  calls `NeoForgeClientModels.init` only from 1.21.2 on, so `WandRendererClassic.models` stays null there. Forge 1.21.1
  registers them.
- Jade on Forge (D494). Item, frame and player checks (`itemcheck.sh`, `framecheck.sh`, `playtest.sh`) and a run with
  Gulliver's Forge jar were not made on Forge; golden images only on 1.21.1 and 26.3.
- The compat catalogue has no Forge ids: `-Pcompat=...` adds nothing on these targets.
- Merging: `port-1.20.1` still has its loader module in `src/forge`; here it lives in the overlay (D492). Later changes
  there to `src/forge` belong into `versions/1.20.1/forge/src`.
