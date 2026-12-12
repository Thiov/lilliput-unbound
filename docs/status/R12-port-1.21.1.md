# Round 12 — port to 1.21.1 (2026-12-12)

The third family of Gulliver Unbound's versions: Minecraft **1.21.1 on Fabric and NeoForge**, from the same source
tree as 26.3 … 1.21.10 (D412). Decisions **D445–D459** (rows below; the integrator folds them into DESIGN.md section
20). No new self-test part: every target runs the existing checks (1233 + 74 with R12 redstone merged). Forge 1.21.1
is not part of this package (Open).

## How the tree serves 1.21.1

- `versions/1.21.1/{fabric,neoforge}`: Gulliver's 1.21.1 dependency versions (Fabric loader 0.19.5, Fabric API
  0.116.17+1.21.1, Mod Menu 11.0.5, NeoForge 21.1.265, ranges `>=1.21.1 <1.21.2` / `[1.21.1,1.21.2)`, NeoForge loader
  range `[21.1,)`, pack format 34, Java 21). Fabric builds with `fabric-loom-remap` on Mojang names and ships an
  intermediary jar, as 1.21.10; NeoForge runs on Mojang names (moddev). The Jade compat catalog has 1.21.1's Jade
  (Fabric 15.11.1, NeoForge 15.11.0).
- `versions/1.21.1/remap.txt` = 1.21.10's file plus a `1.21.10 -> 1.21.1` section: `MobSpawnType`, `Boat`/`ChestBoat`,
  `moveTo`, `hurt(source, amount)`, `dropLeash(boolean, boolean)`, build heights and section counts
  (`getMinBuildHeight`, `getMaxBuildHeight() - 1`, `getMaxSection() - 1`), `DimensionTransition`, registry `get`,
  `InteractionResult.SUCCESS`, `CompoundTag` getters (through `version/Nbt`), `BushBlock`, `TrialSpawnerData`,
  `WeightedRandomList`, `ThrownPotion`, the neighbour update's source position (D447), `updateShape`'s old argument
  order, `getLightBlock(level, pos)`, `getAnalogOutputSignal(level, pos)`, NeoForge 21.1's `PacketDistributor` and
  `FMLEnvironment.dist`; a self-test section (calls whose shape changed after 1.21.1: use results' `getResult()`,
  `inventory.selected`, vehicle packets through `version/Packets`, villager professions, effect names, the bundle
  station's clicks, `Screenshot.takeScreenshot` through `version/Screens`); a client section (`LatticeRenderer` →
  `LatticeRendererClassic`, `RenderChunkRegion`, `Camera.getPosition`, `LevelRenderer` as the level-event handler,
  `ParticleEngine`).
- New `//#if MC >= 1.21.2` blocks (newer code first and unchanged) in about 150 files. Whole-file variants for 1.21.1
  only (`//#if MC < 1.21.2`): `version/{SideEffects, Nbt, TntPower, Equip, Chunks, Packets, Screens}`; server mixins
  `MixinLevelSideEffectsClassic`, `MixinLevelChunkSideEffectsClassic` (D445), `MixinServerChunkCacheTicksClassic`,
  `ChunkMapSpawnInvokerClassic` (D446), `MixinWireStrengthClassicR6R`, `MixinMinecartPushClassicFrame`,
  `MixinEntityOwnLootClassicR6E` (D448), `MixinPrimedTntPowerClassic` (D449), `MixinChunkSerializerClassicP8`,
  `EntityFallInvokerClassic`, `MixinCauldronContentClassic` (D459), `MixinLivingEntityStillBodiesClassic`,
  `EntityInsideInvokerClassic` (D457); the born points `MixinArrowBornClassicR6P`, `MixinThrowableBornClassicR6P`,
  `MixinFishingRodBornClassicR6P`, `MixinWindChargeBornClassicR6P`, `MixinDrownedTridentClassicR7E` (D450),
  `MixinEyeOfEnderScaleClassicR8E`, `AbstractArrowGroundAccessorClassic` (self-tests); the consumption mixins
  `MixinItemStackConsumeClassic`, `MixinLivingEntityEatClassic`, `MixinPlayerEatClassic`, `MixinPotionItemClassic`,
  `MixinInventoryRemainderClassic` (D451), `MixinArmorSlotFitClassic`; client `LatticeRendererClassic`,
  `MixinLevelRendererLatticeClassic`, `LevelRendererLevelAccessorClassic` (D453, D454), `WandRendererClassic`,
  `MixinItemRendererWandClassic` (D455), `MixinEntityRenderDispatcherClassic`, `MixinEntityRendererShadowClassic`,
  `MixinItemRendererScaleClassic`, `MixinItemEntityRendererClassic`, `MixinFishingHookRendererClassic`,
  `MixinStuckInBodyLayerClassicR9`. 1.21.2+-only files (whole-file `MC >= 1.21.2`): the render-state, render-pass and
  item-model-type code (`LatticeRenderer`, `LatticePipelines`, `WandItemModel`, the `*R5`/`*R6E`/`*R6P` render-state
  mixins, `lattice_terrain.vsh`), the wire-evaluator and minecart-behaviour mixins, `MixinSerializableChunkDataP8`, the
  consumable/equippable/potion-contents mixins, `BundleContentsInvokerR5`, `MixinHurtInWorldR6B`; `NeoForgeClientModels`
  registers the wand's model type on 1.21.2+ and its extra models on 1.21.1.
- NeoForge 21.1's own patches differ from 21.10's: `Player.getDigSpeed(state, pos)` (not a `getDestroySpeed`
  overload), `LivingEntity.checkFallDamage` calls the no-argument water update, `BlockParticleOption` takes its position
  by `setPos`, the pairing data goes to a `PacketAndPayloadAcceptor`.
- Recipes: 1.21.1 reads ingredients as `{"item": …}` objects; `lattice_wand.json` and `press.json` carry both forms in
  `//#if` blocks (resource files drop directive lines).
- `scripts/quickcheck.sh` builds all twelve targets by default (`jar_for`'s Loom pattern already finds 1.21.1's jar);
  `scripts/selftest.sh` writes 1.21.1's two extra server properties (D456). `scripts/check_mixins.py`: an INVOKE/FIELD
  target must be called on its exact owner (javap omits the owner for the class's own members; 1.21.1's note block
  reads through `LevelAccessor`, not `LevelReader`, and the Fabric server crashed on it while the old check passed);
  string constants named in annotations (`target = GB_WATER_STATE`) are read as their values (that target was never
  checked, and the NeoForge server didn't start); "loader patch" targets are no longer exempt when the jar is
  NeoForge's patched one (21.1 names its overload `getDigSpeed`).

## What had to be redesigned

| | 1.21.2+ | 1.21.1 | D |
|---|---|---|---|
| Block update flags 256/512 (inert mirror and structure writes) | vanilla flags | flags carried to the chunk write: block entity removed first, `onPlace` skipped | D445 |
| Lattice random ticks, keep-awake | ticks in every ticking chunk | ticks without players, no natural spawning; empty time reset while a mirror has tickets | D446 |
| Neighbour update source | orientation (null) | position; Lilliput's sourceless updates name the receiver | D447 |
| Own loot (shearing, eggs, scutes) | loot-table call | `Entity.spawnAtLocation` | D448 |
| Primed TNT power | field | mixin field, saved as `explosion_power`, `version/TntPower` | D449 |
| Projectile birth | `Projectile.spawnProjectile` | arrow constructor, `setItem`, firework constructor, rod, wind charge, drowned's trident; refused shot at `addFreshEntity` | D450 |
| Consumption, portions, remainders | consumable / use-remainder components | `finishUsingItem`, `eat`, potion durations, inventory remainder | D451 |
| Lattice terrain, block entities, crumbling, outline | render passes, submit nodes, lattice shader | scaled meshes in vertex buffers drawn with vanilla's shader and `CHUNK_OFFSET`, renderers into vanilla's buffers, vanilla's decal, outline lines | D453 |
| Lattice level events | handler per level | world's `LevelRenderer` with the lattice level swapped in | D454 |
| Wand look | item model type | `ItemRenderer` shaft swap + floating layer, extra models per loader | D455 |
| Self-test world | bundles, command blocks on; block effects every tick | bundle experiment, `enable-command-block` (D456); still bodies get block effects (D457); other substitutions (D452) | D452, D456, D457 |
| Lattice portal entry | first portal block of the tick | last (vanilla 1.21.1 updates its entry for every block) | D458 |
| Cauldron content across scales; a painting's load | entity-inside shape; variant read after the position | `isEntityInsideContent` with the body's box in the cauldron's units; the saved position checks the block position | D459 |

## Decisions

| D | decision | why |
|---|---|---|
DECISIONS

## Verified (this branch)

VERIFIED

## Open

OPEN

## For 1.20.1

FOR1201
