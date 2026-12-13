# Round 13 — the Forge loader on 1.21.1 … 26.3 (2026-12-13)

Forge joins Fabric and NeoForge on Minecraft **1.21.1, 1.21.10, 1.21.11, 26.1.2, 26.2 and 26.3**, from the same source
tree. Decisions **D490–D495** (rows below; the integrator folds them into DESIGN.md section 20). No new self-test part
and no changed station. Forge 1.20.1 is the 1.20.1 port's (branch `port-1.20.1`, on which this branch stands).

## How the tree serves Forge

- `versions/<mc>/forge`: Gulliver's toolchain (ForgeGradle `[7.0.17,8)`, official names; Forge 52.1.21, 60.1.15, 61.2.1,
  64.1.3, 65.1.3, 66.1.0; Java 21 below 26.1, 25 from there; `eventbus-validator` from 1.21.10 on). Mojang's library
  repository comes before Maven Central, which lacks one of LWJGL's macOS natives. **All six run on Mojang names**, so
  there is no refmap and no reobfuscated jar to check; only Forge 1.20.1 ships SRG names.
- `src/forge`: `GulliverBlocksForge` (entrypoint), `GulliverBlocksForgeClient`, `ForgePlatform`, `ForgeNetworking` (one
  optional payload channel), `ForgeHandEvents`, `META-INF/mods.toml`. Written for EventBus 7 (a bus per event, 1.21.6+);
  `//#else` is EventBus 6 for 1.21.1. The mixin config is named in the jar's manifest; dev runs pass it as an argument.
  The mod uses no MixinExtras, so nothing is shipped for Forge 1.21.1, which has none.
- `FORGE` in the preprocessor is every Forge target, 1.20.1 included; what 1.20.1 does differently is `MC < 1.20.5`.
- `scripts/quickcheck.sh` has the six targets and checks their mixins against Forge's patched jar
  (`versions/<mc>/forge/.gradle/mavenizer/...`); `scripts/check_mixins.py` takes `forge-*` as a loader's jar.
  `scripts/prodserver.sh <mc> forge` installs a real Forge server in `run-prod/` and runs the built jar on it.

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
