# Round 12 — port to 1.21.1 (2026-12-12)

The third family of Gulliver Unbound's versions: Minecraft **1.21.1 on Fabric and NeoForge**, from the same source
tree as 26.3 … 1.21.10 (D412). Decisions **D445–D459** (rows below; the integrator folds them into DESIGN.md section
20). No new self-test part: every target runs the existing checks (1290 + 79 with main's round-12 packages up to R12 water
merged). Forge 1.21.1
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
  `EntityFallInvokerClassic`, `MixinCauldronContentClassic` (D458), `MixinLivingEntityStillBodiesClassic`,
  `EntityInsideInvokerClassic`, `MixinServerLevelTickBudgetClassic` (D457), `MixinServerEntityPreciseClassic` and
  `version/Precise` (D459); the born points `MixinArrowBornClassicR6P`, `MixinThrowableBornClassicR6P`,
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

- Main merged in while porting (each built and run on 1.21.1): R12 redstone (part 34; its sourceless neighbour
  update names the receiver on 1.21.1, D447), R12 boats (part 36; D459 for 1.21.1's exact positions and carts), R12
  fishline (its render-state mixins are 1.21.2+, see Open), the gallery tooling and the showcase world (26.3-only
  files), the R12 redstone follow-up (D460; beside D457's tick drain), R12 water (part 33; on 1.21.1 a fine slice's
  "only into owned cells" is asked at `canSpreadTo`, every spread's last gate, and at the path search's
  `canPassThrough`, since 1.21.1 has no `canMaybePassThrough`), R12 life (part 35, from `integ-life` 4c71fc0; D459).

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
| Lattice portal entry; cauldron content across scales; a painting's load | first portal block of the tick; entity-inside shape; variant read after the position | last portal block; `isEntityInsideContent` with the body's box in the cauldron's units; the saved position checks the block position | D458 |
| Round 12's boats (exact positions, carts' boarding) and life (drops, conversions) | `requiresPrecisePosition`, `MinecartBehavior`, `createItemStackToDrop`, `ConversionParams` | `version/Precise` + teleports; boarding and pushes outside the frame from the cart's tick; `spawnAtLocation`'s height, `Player.drop`, `version/Lineage` | D459 |

## Decisions

| D | decision | why |
|---|---|---|
| D445 | Before 1.21.2 the block update flags "skip block-entity side effects" (256) and "skip onPlace" (512) don't exist: the server's Level.setBlock leaves its flags in version/SideEffects for the chunk write, which removes a leaving block entity before onRemove and skips onPlace when they are set | mirror copies and structure writes must stay inert (no spills, no onPlace) as on the newer versions; removing the block entity first keeps onRemove's neighbour updates |
| D446 | Before 1.21.5 random ticks need a player in spawning range: lattice levels' ticking chunks tick blocks anyway (ServerChunkCache.tickChunks), never spawn naturally | lattice levels have no players; newer versions tick blocks in every ticking chunk and spawn only near players |
| D447 | Before 1.21.2 a neighbour update names the changed block's position, not an orientation: a split marker takes the side the change came from from it when that block touches it; Lilliput's own updates with no known source name the receiver itself | the position is more exact than 26.x's orientation (null outside experimental redstone); naming the receiver makes the "side unknown" path the same as 26.x's null orientation (vanilla 1.21.1 blocks only pass the position on to their debug packet) |
| D448 | Before 1.21.2 a scaled body's own drops (shearing, eggs, scutes, gifts) are stamped with its lattice in Entity.spawnAtLocation (leads excluded), as the newer versions stamp them in their loot-table call | 1.21.1 has no loot-table call for these drops; spawnAtLocation is where they all pass; stamping is idempotent, so death loot and gear (already stamped) are unchanged |
| D449 | Before 1.21.2 a primed TNT has no explosion power of its own: a mixin gives it one (default 4, saved as "explosion_power" like the newer versions), and the exporter and self-tests reach it through version/TntPower | an exported scaled TNT must blow with its world power (P5); the newer field and its save key are the model |
| D450 | Before 1.21.2 projectiles are born at their item's scale where they are made from it (the arrow constructor with its pickup item, a thrown item's `setItem`, the firework's item constructor, the fishing rod's bobber where it is added, a thrown wind charge before its shot), before they are shot; a drowned's thrown trident takes its held trident's scale; a mob's shot with a weapon too big for it is refused at `addFreshEntity` | 1.21.1 has no `Projectile.spawnProjectile`; these are the points every item-made projectile passes before its velocity is set (the bobber's speed is set when it is made and scaled where it is added, as `spawnProjectile` does), so the shot power is scaled as on the newer versions |
| D451 | Before 1.21.2 a bite (portions, 10.3) is taken around ItemStack.finishUsingItem: food through LivingEntity/Player.eat (effects only for a whole bite, the item consumed only when nothing is left, the food data fed the bite's share), potions by the share of their effects' durations; the returned or stowed bowl, bottle or bucket keeps the consumed item's scale | 1.21.1 has no consumable or use-remainder components; finishUsingItem is where every consumption runs, and these calls are where 1.21.1 applies what the newer components do |
| D452 | Self-test stations of features or rules 1.21.1 doesn't have run the same law on what it has, keeping the count: the shelf insertion steps use a jukebox and a cake; the experimental wire evaluator's steps (R7, R12) run the default wire's own update; the ticket-type registration check checks the (unregistered) type's name; an arrow at rest is read by its in-ground flag (it keeps a velocity); a fall counts up to its landing move (P3's player fall: 2.5 of 4 blocks, P3's anvil: the drops of the ticks before it lands); the bundle station clicks with the right button and drops by use; a shulker box lists its contents as "name xN"; the R6 damage station's normal arrow starts a block before the pig (an arrow whose step starts inside a body's box inflated by 0.3 passes through it, as D421 on 1.21.10) | the self-test count must match 26.3's; the laws (insertion at scale, dust across a split cell, falls counted in world blocks, bundles at scale) are the same and must hold on 1.21.1 too; only vanilla's own mechanics differ |
| D453 | Before 1.21.2 lattice meshes are scaled to world blocks when uploaded (vertex positions x 2^k) into vertex buffers of their own and drawn after vanilla's sections of each terrain layer with vanilla's own shader and render state, each at its world offset from the camera (CHUNK_OFFSET); block entities by their renderers with the lattice pose into vanilla's buffers, crumbling with vanilla's decal; the classic renderer is LatticeRendererClassic, which the remap names for LatticeRenderer | 1.21.1 has no GPU device, render passes or submit nodes; scaling the mesh makes fog, light and every layer's shader setting vanilla's with no shader of our own (the newer versions need a lattice vertex shader because their meshes stay in cells); section offsets relative to the camera keep float precision |
| D454 | Before 1.21.2 a lattice level's level events (sounds, particles, jukebox songs) run in the world's level renderer with the lattice level swapped in as its level for the call | 1.21.1's ClientLevel hands every event to the one level renderer, which plays it in its own level at the event's (lattice) coordinates; the newer versions give each level its own event handler, so the lattice level's overrides map them to the world |
| D455 | Before 1.21.2 the Lattice Wand is drawn by ItemRenderer: its shaft model chosen by context and state (the GUI and recharging models loaded as extra models by each loader), then its floating layer (block, sparkle, glow) drawn in its model space before the item's pose ends, with WandItemModel's look | 1.21.1 has no item model types or special model renderers; ItemRenderer.render is where every item is drawn, with its display transform applied |
| D456 | The 1.21.1 self-test server turns on the bundle experiment and command blocks (`initial-enabled-packs=vanilla,bundle`, `enable-command-block=true` in the server.properties `scripts/selftest.sh` writes for 1.21.1) | 1.21.1's bundles are an experimental feature (a disabled item takes no clicks) and its dedicated server runs command blocks only when the property says so; the laws for both are tested as on 26.3 (bundles and command blocks are on by default there) |
| D457 | Self-test runs on 1.21.1 run two rules of 1.21.2+'s server tick: a server-side NoAI mob gets the effects of the blocks it stands on and in every tick without moving (`stepOn` on the ground, Lilliput's contacts, the blocks inside its box) and keeps the velocity pushes give it (no damping), and the scheduled block and fluid ticks that are due all run in their tick (no budget of 65536); ordinary play keeps 1.21.1's rules | the self-test's still bodies are NoAI mobs that must touch blocks (cacti, magma, cobwebs, plates, cauldrons): on 1.21.2+ they get their block effects without travelling, on 1.21.1 a body gets them only inside a move (letting NoAI mobs travel instead gave them a gravity they don't have on 26.x); the self-test forces dozens of freshly generated areas at once, and 1.21.1's generation left about 500 000 leaf, sand and gravel ticks due within a few ticks, so a comparator or repeater placed then still waited ten ticks later (R7, R12 stations; seen in the log: the comparator's tick still pending with 504 324 ticks queued); main's D460 (stations wait for their consumers' scheduled ticks) came later for the same cause on 26.x and stands beside it |

| D458 | Where vanilla 1.21.1 reads a body or an entry differently, Lilliput follows its reading: a framed body's lattice portal is the last portal block it touched in the tick (1.21.1 updates the portal entry with every block, 1.21.2+ keeps the first); a cauldron's content test across scales gets the body's box in the cauldron's units (`MixinCauldronContentClassic`, set by `Contact.inside`); a saved scaled painting's block position is checked against its saved position | the lattice destination is taken only when the recorded block maps to vanilla's entry: a 2x body touches two blocks of a lattice-1 portal and went through vanilla's portal instead; 1.21.1's cauldrons test the body's coordinates in `entityInside` (no entity-inside shape); 1.21.1 reads a painting's variant before its block position, and the box recalculated in between moved the 1/8 painting off by a factor of 8, so the load dropped its position ("Block-attached entity at invalid position") |
| D459 | Round 12's boats and life on 1.21.1. Boats (D438–D441): a thing whose watchers need its exact position (a scaled boat) is kept in `version/Precise` and sent a teleport, which carries the exact position, at every update (`MixinServerEntityPreciseClassic`); a minecart's boarding and pushes run outside its frame from its own tick (`MixinMinecartPushClassicFrame`, which now measures touch and speed in the frame and pushes a rider too big for the cart). Life (D434–D437): drops count from `spawnAtLocation(stack, height)` (the height in the dropper's units), a hand drop is a player's `Player.drop` (1.21.1 mobs have none; the self-test's hand station drops from player bodies), sheep shear with `shear(SoundSource)`, no copper golems, sheep graze short grass (no tag), and a converted mob or a split slime keeps Lilliput's home tag and the self-test size (`version/Lineage`, `MixinSlimeSplitClassicR12L`) | 1.21.1 has no `requiresPrecisePosition` flag and no `MinecartBehavior`, a teleport packet is its exact-position message and the cart's tick is where pickup and pushes run; it has no `ConversionParams` (its conversions and slime splits keep no tags, 1.21.2+'s keep them all, so the 1/8 slime's children and a cured 1/8 zombie villager came out normal) and no `createItemStackToDrop` |

## Verified (this branch)

**With R12 life merged** (`integ-life` 4c71fc0 merged at 5355a81; final code c0ae294):

| Run | Result |
|---|---|
| `scripts/selftest.sh 1.21.1 fabric` | **1327 + 80**, 0 failures |
| `scripts/selftest.sh 1.21.1 neoforge` | **1327 + 80**, 0 failures |
| Fabric `prodServer` (the shipped jar) | **1327**, 0 failures |
| Spot `scripts/selftest.sh 26.3 fabric` (at 6098512; c0ae294 changes only 1.21.1 files and a guard) | **1327 + 80**, 0 failures |
| `scripts/quickcheck.sh` (all twelve targets) | **OK**: the ten others at 6098512, 1.21.1 Fabric and NeoForge at c0ae294 |

The first 1.21.1 Fabric run with life counted 1324 + 3 FAIL: the 1/8 slime's children and the cured 1/8 zombie
villager came out normal (1.21.1's conversions and splits keep no tags; fixed by D459's `version/Lineage`), and R9's
"1/8 skeleton shoots a 1/8 golem by its own AI" station once (AI timing; it passed in every run before and after).
Golden images were not rerun for life (its client changes are none on 1.21.1).

**Before R12 life:**

Final code: 10ee04c for every row below unless a row says otherwise (5a6ea6d after it renames one private helper of a
1.21.1-only mixin and updates this note; main 3fb7214 merged: R12 redstone with D460, boats, fishline, water, the
gallery tooling and the showcase world). Counts are `selftest ok` lines of the place and verify logs.

| Run | Result |
|---|---|
| `scripts/selftest.sh 1.21.1 fabric` | **1290 + 79**, 0 failures (PASS, PASS) |
| `scripts/selftest.sh 1.21.1 neoforge` | **1290 + 79**, 0 failures (PASS, PASS) |
| `./gradlew -p versions/1.21.1/fabric prodServer` (the shipped intermediary jar on a real Fabric 0.19.5 server, place phase; `run-prod/` with `eula.txt`, `server.properties` incl. D456's two lines, `config/gulliver_blocks.json`) | **1290**, 0 failures (at 10ee04c and again at 5a6ea6d, the jar with the renamed helper) |
| `scripts/golden.sh 1.21.1 fabric` | **PASS**, first run: 41 client checks, all 20 lattice pictures match lattice 0's (and the crumbling, transparency, OIT, animation and night stages) |
| `scripts/golden.sh 1.21.1 neoforge` | **PASS** on the second run (41 + all pictures); the first failed the light reference check and the night pictures (see Open) |
| `scripts/quickcheck.sh` (all twelve targets: build, JUnit, mixin checker; remapped-jar check on obfuscated Fabric) | **OK** on all twelve (the ten others at 10ee04c; 1.21.1 Fabric and NeoForge at the next commit: the first run's remapped-jar check flagged the still-body helper's plain name `still`, now `gb$still`). One 26.3 NeoForge mixin check earlier in the day failed without output under a load of ~400 and passed when run again by hand |
| Spot checks `selftest.sh 1.21.10 fabric` and `26.3 fabric` (at 37d0835, before main's boats/fishline/water merges; later changes to shared files are `//#if` guards only) | 1.21.10 Fabric **1233 + 74**, 26.3 Fabric **1233 + 74**, 0 failures (the counts of that main) |

How the counts grew on this branch: 1219 + 14 FAIL / 73 + 1 FAIL at the first full 1.21.1 run (D452, D456–D458 and
the bundle, painting and arrow fixes came from those failures); 1233 + 74 with R12 redstone; 1270 + 75 with R12 boats;
1290 + 79 with R12 water. Earlier full passes: Fabric and NeoForge 1233 + 74 (0 failures) and 1270 + 75 (0 failures),
the shipped Fabric jar 1270 (0 failures).

Runtime failures found and fixed on the way (each read against the 1.21.1 source): the note block's `LevelAccessor`
read (Fabric server crash), NeoForge 21.1's `getDigSpeed` and no-argument water update (server didn't start), NoAI
still bodies without block effects (D457), 1.21.1's fall counting and arrows at rest (D452), the bundle experiment and
command blocks (D456), the portal entry (D458), the painting's load order (D458), the cauldron content (D458), the
scheduled-tick backlog of fresh chunks (D457; seen as 504 324 queued ticks), the client's fabulous switch (it needed the
transparency targets and, with a full reload, stalled the lid check), the light check's empty sections (no region).

## Open

- **Forge 1.21.1** (Gulliver ships one): not part of this package. The NeoForge 21.1 code paths are the nearest start
  (Mojang names at runtime through ForgeGradle's reobfuscation; Forge's own patch names, e.g. `getDigSpeed`, the
  fluid-type heights D416 already reads, `ForgeHooks`/`ForgeEventFactory` instead of NeoForge's event classes).
- **The player scenario, frame check and item check were not run on 1.21.1** (compiled and mixin-checked only): the
  machine's load stayed between 50 and 450 during this package; the scenario's 1/8 stations would also need
  Gulliver's 1.21.1 jar from main (a detached worktree build, not done).
- **Golden light reference on NeoForge**: 4 of 6 NeoForge golden runs (1 of 4 Fabric) failed the light check and the
  night pictures the same way: the world's BLOCK light around the lattice-0 scene, across the chunk border at x 1599,
  read 0 where every lattice had 8–14 (the lantern's light hadn't reached the neighbour chunk on the client when the
  reference was read), while all other pictures matched; the reruns passed. R11 saw the same on 1.21.10 NeoForge
  under load. A fix belongs in the harness for every target: read the lattice-0 reference only once the client's
  light engine has no work left.
- The wand's 1.21.1 look (D455) is compiled and mixin-checked; only the golden run's pictures exercise item drawing
  generally, none of them shows the wand.
- Not converted on 1.21.1: blocks whose `entityInside` reads the body's coordinates other than cauldrons (the end
  portal's shape test, sweet berry bushes' movement test read the body's own units across scales); explosions draw no
  block particles on 1.21.1 (vanilla has none either); instant potion effects are not portion-scaled (D451 scales
  durations); the horse/llama menu's saddle and armour slots keep 1.21.1's rules (`version/Equip` covers equipping,
  not the menu).
- Gulliver's third-person held-item correction (26.x render states) has no 1.21.1 counterpart yet; neither has R12
  fishline's line start (D442–D444: `MixinFishingHookRendererR12F` and `MixinSubmitNodeCollectionR12F` are 1.21.2+
  render-state code): on 1.21.1 a scaled rod's line starts where vanilla computes it, off the drawn tip of a rod
  Lilliput scales in the hand (the bobber itself is drawn at its size).
- D457 is a self-test rule: ordinary 1.21.1 play keeps vanilla's frozen NoAI mobs and the 65536 tick budget. A world
  that forces many fresh chunks at once sees the same delay of scheduled ticks in play (vanilla behaviour).
- The R7/R12 comparator stations' failures had the same cause on every target (scheduled ticks queued behind freshly
  generated chunks' leaf, sand and gravel ticks); main's D460 (the stations wait for their ticks) arrived while this
  port ran with D457's drain. Both now stand on 1.21.1; the drain could be dropped if D460 alone holds there (not
  tried: every 1.21.1 run of the final code had both).

## For 1.20.1

- **Start from 1.21.1, not 1.21.10.** The classic renderer (D453: `VertexBuffer`, `ShaderInstance`'s `CHUNK_OFFSET`,
  renderers into `MultiBufferSource`s, `SheetedDecalTextureGenerator`), the classic item path (D455 `ItemRenderer`,
  `MixinItemRendererScaleClassic`), the level-event swap (D454), the side-effect flags (D445), random ticks without
  players (D446), the neighbour source position (D447), loot in `spawnAtLocation` (D448), the TNT power field
  (D449), consumption around `finishUsingItem` (D451) and the self-test harness rules (D456, D457) all apply to 1.20.1
  too. Remap 1.20.1 from `versions/1.21.1/remap.txt` and add a `1.21.1 -> 1.20.1` section.
- **No item components**: everything that reads or writes `DataComponents` (the scale stamp in `api/ItemScale`,
  bundle contents, containers, food, potions, block entity data, custom data) needs an NBT path; put it behind a
  `version/` helper (`version/Nbt` is the start) rather than blocks in every caller. Bundles are an experimental NBT
  item on 1.20.1 too (D456's pack is `bundle` there as well).
- **Java 17**: `List.getFirst/getLast`, `reversed()`, pattern-matching `switch` and record patterns are Java 21; the
  1.21.1 port didn't need to avoid them (1.21.1 runs Java 21).
- **1.20.1 has no** `SectionCompiler` (compile with `BlockRenderDispatcher.renderBatched` per `RenderType` into a
  `BufferBuilder`, `RenderedBuffer` instead of `MeshData`), `DimensionTransition` (Forge's `ITeleporter` and
  `PortalInfo`), `BlockAttachedEntity` (only `HangingEntity`), `SignalGetter.getControlInputSignal` with
  `diodesOnly` (check), wind charges, breezes, trial spawners, crafters, vaults, armadillos (the self-test parts that
  use them need version guards or D452-style substitutions), and arrows don't carry their item (born point: the bow's
  `ArrowItem.createArrow`).
- **Forge is the main loader**: ForgeGradle on SRG with a refmap (`gulliver_refmap`), as Gulliver's 1.20.1. A mixin
  method that overrides a supertype's default keeps its Mojang name in the reobfuscated jar unless the mixin declares
  the interface (D418): run `scripts/check_remapped_jar.py`'s idea on the reobfuscated jar and a production server.
- **Check what this port found the hard way**: a call's owner (1.21.1's note block reads through `LevelAccessor`),
  targets kept in string constants, loader patches checked against the loader's patched jar (all three are in
  `scripts/check_mixins.py` now); vanilla's own rules that changed between versions (NoAI mobs and block effects, fall
  counting up to the landing move, arrows at rest keeping a velocity, a painting's load order, the portal entry of a
  tick) only show at runtime: run the server self-test early and read each failure against the old source.
