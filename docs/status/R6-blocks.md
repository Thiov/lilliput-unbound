# R6 block families across scales (play-test 6, D350–D353, self-test part 23)

Round 6 package from play-test 6 (`PLAYTEST-6.md`, "Block families"). Scope narrowed by the integrator (budget)
to items 1–3 of the brief: plants on soil of another scale, spawners/trial spawners/vaults, entity queries of
lattice blocks. Items 4–7 are open below. `GB/` = `src/common/java/gulliverblocks/`; new code in `GB/family/` and
`GB/mixin/family/`.

## Built

| # | Audit finding | Fix |
|---|---|---|
| 1 | Plants can't be planted on soil of another scale: the lattice reads the marker, not the soil (DESIGN 13 "top slice of a normal farmland" not built) | `family/Soil`: where vanilla asks an identity question about the block below (or beside) a block, a **cover** reads as its owner (the top slice of a normal farmland *is* farmland, with its moisture) and a **split cell** reads as block X when its whole top face is X. Redirects of that one `getBlockState` call (`mixin/family/MixinSoil*`): `canSurvive` of every `VegetationBlock` (crops, saplings, flowers, mushrooms, nether wart, berries, stems, dead bushes, roots, lily pads...), sugar cane, cactus, bamboo (and its placement), bamboo sapling, mushrooms, cocoa, soul fire, bubble columns; crop growth speed (farmland and moisture under the 3x3); melon/pumpkin fruit soil; soul fire on soul sand (`BaseFireBlock.getState`), infiniburn (`FireBlock.tick`), bubble columns (water `onPlace`/`tick`, column `tick`), campfire hay smoke, note block instruments, mob spawn rules (`Mob.checkMobSpawnRules`, `Animal.checkAnimalSpawnRules`). Reverse: dry farmland is kept by a crop of another scale on it (`shouldMaintainFarmland` reads the split cell's bottom face). Shapes (support, collision) are never asked through this. |
| 1b | Coarse → fine shape updates weren't forwarded (6.3's port, R6-redstone open item 6): a 1/8 crop would float when the normal farmland under it turned to dirt or broke | `LatticeMarkerBlock.updateShape` (split cells) → `family/ShapePort.forward`: the finer blocks on the face of the split cell toward the changed neighbour get vanilla's `updateShape` with what they now see there; `Block.updateOrDestroy` as vanilla. Marker neighbours (structural) are not forwarded. |
| 2 | Spawners, trial spawners and vaults never activate (they look for players in their own level) | `LatticeLevel.hasNearbyAlivePlayer` → `family/Watchers`: the world's players at the mapped position, range in the block's lattice blocks. Trial spawners and vaults: redirects of `PlayerDetector.detect` (`TrialSpawnerStateData.tryDetectPlayers`, `VaultSharedData.updateConnectedPlayersWithinRange`) to `Watchers.detect` (vanilla's three detectors; line of sight by the world's ray, which sees scaled blocks); `TrialSpawner.shouldMobBeUntracked` measures its world mob in lattice blocks. `LatticeLevel.getEntity(UUID)` and `getPlayerByUUID` fall back to the world (bodies made in a lattice live there under the same UUID). A spawner's cap of 6 counts the world's mobs in its own spawn range (sight scope around `BaseSpawner.serverTick`). |
| 3 | Beacon/conduit effects, conduit attacks, bell alerts/raider glow, hopper pickup, dispensers on entities do nothing (the Entity Window is empty when no body is framed) | `family/Sight`: a scope opened around vanilla's own query (beacon `applyEffects`, conduit `applyEffects` and `updateAndAttackTarget`, bell `updateEntities` and `serverTick`, hopper `getItemsAtAndAbove`, spawner `serverTick`) in which `EntityWindow.entities` answers with the world's bodies in the mapped box, filtered by a size rule; vanilla's own distance checks in those methods see body positions in the block's lattice units (`Sight.position`/`blockPosition` redirects in conduit and bell). Dispensers: `EquipmentDispenseItemBehavior.dispenseEquipment` and `ShearsDispenseItemBehavior.tryShearEntity` reimplemented for lattice sources. A lattice block hurting a world body (a conduit's attack) hurts it in its own world (`MixinHurtInWorldR6B`, `hurtServer` of `LivingEntity`/`Player`/`ServerPlayer`). |

## Decisions

| # | Decision | Why |
|---|---|---|
| D350 | **Soil across scales.** Where vanilla asks *what* the block below (or beside) a block is (survival, placement, growth, fire kind, bubble columns, smoke, instruments, spawn ground), a cover reads as its owner and a split cell reads as X when its whole top face is X (else it stays the marker); "what stands above" (farmland kept by crops) reads a split cell's bottom face, the first block that answers yes. Only identity questions are redirected, at their call sites; shapes stay the slices' and aggregates'. Neighbours across a seam are what they physically are at the asker's scale: 1/8 sugar cane needs water beside its own 1/8 soil cell (the edge of the normal sand by the normal water), a 1/8 cactus breaks next to a normal stone. Coarse → fine shape updates are forwarded to the face cells of a split cell (6.3). | DESIGN 13 promised "a 1/8 wheat grows on the top slice of a normal farmland"; the start-tiny farming loop (24.2 item 3) needs it. Answering the owner state generally (every `getBlockState` of a cover) would break support shapes (a slab's top slice is sturdy, the slab state at fine scale isn't); per-call-site redirects of identity reads keep both right. Water adjacency at the plant's own scale is 6's principle ("each lattice sees its neighbours as what they physically are at its own scale"). Without the shape port a 1/8 crop floats over broken soil. |
| D351 | **Spawners, trial spawners and vaults watch the world's players** at the mapped position; every range is in the block's own lattice blocks (a 1/8 spawner's 16 blocks are 2 world blocks; a 1/8 trial spawner's 14 are 1.75); vanilla's creative/spectator rules and line of sight (the world's ray) apply. Bodies a lattice made live in the world under the same UUID: a lattice level's UUID lookups fall back to its world. | The block's world is its own lattice (6.6/6.7: everything of a lattice-k block is lattice-k sized), so its reach is too; a tiny spawner waking for players 16 world blocks away would be 8x too eager. Without the UUID fallback a trial spawner forgets its mobs at once (they are in no lattice level) and runs its waves without a fight. |
| D352 | **Blocks that look for bodies see the world's bodies** at the mapped box, in their own lattice units, with a size rule: fields (beacon and conduit effects, a conduit's attack, a bell's alarm and raider glow, a spawner's mob count) reach bodies of every size (DESIGN 13: "applies to bodies of any size"); a hopper takes only item entities of exactly its own scale (12.3: a container holds items of its own scale; a normal item would silently become 1/8 inside it). Damage a lattice block deals to a world body is dealt in the body's world. | One scope around vanilla's own query keeps vanilla's logic (ranges, effects, amplifiers, timings) and only changes what the window sees. Ranges in lattice units follow from the block's scale (a 1/8 beacon of level 1 reaches 20 1/8-blocks = 2.5 world blocks). The hurt rule: vanilla passes the block's level to `hurtServer`; in a lattice that sends the hurt event and death drops into a level without players at the wrong coordinates. |
| D353 | **Dispensers act on bodies within the use window** of 12.2 (1/8 ≤ block size / body size ≤ 8). Armor, saddles and body armor a lattice dispenser puts on are matter of its lattice (stamped) and go only onto bodies they fit (D313, through vanilla's own `canEquipWithDispenser` on the stamped piece); shears shear the body in its own world (its wool is its own scale). | A 1/8 dispenser's inventory is unstamped (D29); handing the piece out as is made 1/8 armor normal. The use window is the same one a body's hands use on blocks of another scale. |

D354–D359 stay free for the open items below.

## Verification

- `scripts/quickcheck.sh`: OK on 26.3 Fabric and NeoForge (build, JUnit, static mixin checker).
- Self-test part 23 (`debug/SelfTestR6Blocks`, origin index 23): a player plants 1/8 wheat seeds on a normal wet farmland
  (Hands.use, vanilla's placement); the wheat reaches age 7 in 60 random ticks and is still there, ripe and surviving,
  after the restart (verify phase); dry normal farmland under a 1/8 wheat stays farmland on its random tick; the 1/8 wheat
  pops at once when the normal farmland under it becomes dirt; a player plants a 1/8 oak sapling on normal grass (also
  there after the restart); 1/8 sugar cane survives at the edge of normal sand by normal water and not in its middle; 1/8
  nether wart survives on normal soul sand; a 1/8 spawner sees a normal player 1 world block away and not 4; a 1/8
  spawner of pigs on normal grass spawns 1/8 pigs into the world (home lattice -3, size 1/8) with a normal player near; a
  1/8 beacon on a 1/8 iron base gives speed to a normal player 1.5 blocks away and not to one 6 blocks away; a 1/8 hopper
  sucks in a 1/8 item entity of the world and leaves a normal one.
- Full server self-tests, base main b0e6017. The machine ran at load average 20–23 (the owner's games and another
  session's servers): two plain `scripts/selftest.sh 26.3 fabric` runs had the place phase killed by vanilla's 60 s
  watchdog during the tick-1 chunk forcing of all parts. The stalled stacks were worldgen and `SelfTest.forceArea`/POI
  loading, with no part-23 or `family` frames, and all 184 checks up to that point were ok. The runs that count used an
  uncommitted copy of the script with `max-tick-time=-1` added to `server.properties`. Nothing else differed.
  - Fabric: place **996 ok / 0 FAIL**, verify **68 ok / 0 FAIL**, both phases PASS (part 23: 13 place + 2 verify checks).
  - NeoForge: place **996 ok / 0 FAIL**, verify **68 ok / 0 FAIL**, both phases PASS.
  - Part 23 is 13 place + 2 verify checks, so the rest is 983 + 66, all ok on both loaders. Main wasn't rerun alone for comparison.
- Not run: the self-test with the Gulliver jar; client checks (none needed for this package; client code is untouched).
- Not run: the new checks against the old code. Each was designed so the old behaviour fails it: the wheat and sapling
  can't be placed on a marker; a dry farmland's random tick turns it to dirt; the wheat stays floating; the spawner's
  level has no players; the beacon's and hopper's queries are empty.

## Open

- **4. Right-click insertion keeps scale** (jukebox, lectern, chiseled bookshelf, decorated pot, campfire, shelf, flower
  pot, composter, respawn anchor, cauldron buckets/bottles, beehive bottles, vault keys; a 1/8 cake's portions): not built.
  Designed: a HEAD hook on `BlockStateBase.useItemOn` refusing (`TRY_WITH_EMPTY_HAND`, like D314) an item whose scale isn't
  the block's lattice for blocks whose use moves matter (the list above, beehive only for bottles; tools act through the
  item's own `useOn`, which stays), and a scope around `Hands.use`'s framed block use stamping stacks handed to the
  player (`ItemUtils.createFilledResult`, `Inventory.add/setItem`, `Player.drop`) with the block's lattice; the powered
  shelf's hotbar swap checks all hotbar items; the cake's `FoodData.eat` in `CakeBlock.eat` scaled by
  `HandlingLaw.dose(effective ratio)`. The lectern's "take book" menu button is outside `Hands.use` and needs its own hook.
- **5. Contact effects across scales** (cactus, fire, magma, berry bushes, cobwebs, powder snow, trampling): not built.
  Designed: markers forward `entityInside`/`stepOn`/`fallOn` (split cells to the fine cells the body's world box touches,
  covers to their owner, deduplicated per body and owner per tick) for a whitelist by class with a size rule: harm
  (cactus, fire, soul fire, campfire, magma, berry bush, wither rose) when block size ≥ body size / 8; hold (cobweb, powder
  snow) when block size ≥ body size / 2; trampling farmland by vanilla's own fall-distance and body-volume test measured
  in the farmland's blocks. `MixinHurtInWorldR6B` (built) already sends such damage to the body's world.
- **6. Placing into replaceable world cells** (a 1/8 block into short grass or a one-layer snow cell; 2x+ blocks over
  replaceables): not built. Designed: `LatticeMarkerBlock.canBeReplaced(state, context)` for covers whose owner is
  replaceable without fluid (vanilla's `canBeReplaced()`, snow only at one layer, not the same item), and
  `LatticeWorld.vanillaWrite`/`volumeEmpty` removing such an owner (as vanilla replaces it, no drops) before splitting.
- **7. Smaller**: note block instruments across seams are built (D350). Lodestone compasses linked to a scaled lodestone
  (lattice dimension → world dimension and mapped position, plus `LodestoneTracker.tick`'s POI check accepting a split
  cell holding a lodestone) and lightning rods in lattices (lightning target search through lattice POI managers, the
  strike reaching the rod) are not built.
- Trial spawners and vaults are built but not covered by the self-test (only the plain spawner); conduits, bells and
  dispensers likewise (the beacon and hopper are).
- Mob spawn rules read soil through D350 only for `Mob.checkMobSpawnRules` and `Animal.checkAnimalSpawnRules`; other
  mobs' own rules (frogs, axolotls, mooshrooms, ...) read the marker.
- A conduit's attack sound plays at the target's world coordinates read as lattice coordinates (the target is hit
  right; the sound is misplaced).
- Fine → coarse shape updates (a normal plant on a split cell of 1/8 dirt when the 1/8 dirt changes) arrive only from
  the end-of-tick aggregate refresh, as before.
- Farmland hydration across scales: a 1/8 farmland is hydrated by the water a 1/8 body would see within 4 1/8-blocks
  (covers of normal water count); a normal farmland is not hydrated by a small 1/8 water channel (split cells count only
  their majority fluid).
- Tree growth from a 1/8 sapling on normal grass: the tree feature's "dirt below the trunk" write into the normal grass
  is refused by the guard (as any write into a cover); not checked.
