# R6 entities: items that make entities, at their scale (D340–D344, self-test part 22)

Owner (play-test 6): "scaled boats don't work and don't exist + scaled boats with chests". Audit list:
`PLAYTEST-6.md` → "Items that make entities". Branch `worktree-agent-aac1fb5f302a64108`, based on main b0e6017.
`GB/` = `src/common/java/gulliverblocks/`.

## What's built

1. **Boats and chest boats at the item's scale** (D340, `matter/ItemUse.use`): `BoatItem` (all boats, chest boats,
   rafts) and `SpawnEggItem` aim with their own `use()`; a scaled one now runs framed in the item's lattice like a
   scaled bucket (D152): the ray and the reach are the frame's, the placement box (`noCollision`) is the boat's at its
   scale, the boat is made in the lattice level and exported with its home tag. A 1/8 body places a 1/8 boat on 1/8
   water and on normal water (seen from its frame as covers with water). A normal boat is vanilla's.
2. **Entity-placing items act in their own lattice** (D340, `matter/ItemUse.useOn`, `matter/EntityItems.placesEntity`):
   minecarts of every kind, armor stands, spawn eggs, end crystals, item and glow frames, paintings, leads use the item's
   lattice instead of `min(item, block)`; vanilla's placement rule then holds in that frame. A spawn egg on a spawner
   still acts at the spawner's lattice (it changes the spawner). The client no longer predicts these items' `useOn` at
   normal size (`MixinMultiPlayerGameModeHands`).
3. **Drops keep the scale** (D341): vehicles (`MixinScaledDropsR6E`, `VehicleEntity.destroy`), item and glow frames
   (`MixinScaledDecorDropsR6E`, the frame only; the framed item keeps its own scale), paintings
   (`MixinScaledPaintingDropsR6E`), armor stands broken by a player (`MixinScaledArmorStandDropsR6E`) drop their item
   at their home lattice. Container contents leave stamped (`MixinScaledContainerDropsR6E`, `Containers.dropContents`).
4. **Hanging things stay put** (D342, `matter/Hanging`, `MixinBlockAttachedEntityR6E`, `MixinHangingEntityR6E`,
   `MixinItemFrameSupportR6E`, `MixinLeashKnotR6E`): the block position of a scaled frame, painting or knot is its
   absolute lattice position (set on export, saved and checked on load); vanilla's box from it is mapped to the world by
   2^k; the 100-tick survival check runs in its lattice level (level, block position and box swapped for the call, the
   entity section muted). Markers count as the solid blocks they stand for in frame and painting support checks, on both
   loaders (a 1/8 painting or frame on a normal wall; a normal frame on a 2x wall). Vanilla's painting support scan
   (`BlockScanUtils`) reads chunk sections, where a lattice level's covers are air, so the wall is also checked block by
   block through the level (`Hanging.markersSupport`, the `allMatched` redirect).
5. **End crystals**: explosion power 6 x 2^k (`MixinEndCrystalR6E`), as primed TNT; the world's explosion does the
   lattices (8.5).
6. **Client** (D343): the home lattice is sent with the entity's pairing packets (`MixinServerEntityHomeR6E`,
   `network/EntityPayloads.Home`, same bundle as the add packet; `Platform.canSend` added on both loaders); the client
   tags the entity and computes its box (frame dimensions; a hanging thing's box from its lattice block) and draws
   boats, minecarts, crystals, frames, paintings and knots scaled about their position (`client/ScaledThings`,
   `MixinEntityRenderStateR6E`, `MixinEntityRendererR6E` incl. the shadow, `MixinEntityRenderDispatcherR6E`). A rider
   sits in a scaled boat (`MixinBoatRiderR6E`: the seat's fore-aft offset scales with the boat). Armor stands are
   living bodies: Gulliver sizes and draws them (without Gulliver an exported armor stand is normal size, as every
   exported living body).
7. **Container vehicles follow 12.3** (D341, `item/Boundary.latticeOf`): chest boats and chest/hopper minecarts are
   containers of their home lattice: menus see them through `StampedView` (stamped out, stripped in, only their scale
   accepted; normal ones accept only normal items), hoppers apply the same boundary.
8. **Maps** (D344, `MixinBlockStateMapColorR6E`): a marker answers the map colour of the block it stands for
   (`Surfaces.surface`: a cover's owner, a split cell's most common block).
9. **Scaled mobs drop loot of their scale** (D341, `MixinLivingEntityLootR6E`, `EntityItems.lootLattice`): a mob whose
   size is a lattice size (2^k, k enabled, not 0) drops the produce of its own loot tables (death, shearing, brushing,
   gifts) stamped with k; Gulliver's `LootScaling` count change is switched off for that roll (reflection on
   `gulliver.common.LootScaling.end`), since the lattice's items are the same matter. Equipment keeps its own scale.

## Decisions

| # | Decision | Why |
|---|---|---|
| D340 | An item that makes an entity acts in its own lattice: boats and spawn eggs through their framed `use`, carts, armor stands, eggs, crystals, frames, paintings, leads through `useOn` in the item's lattice; vanilla's placement rule holds in that frame (a cart needs a rail of its scale, a 1/8 crystal 1/8 obsidian); a spawn egg on a spawner acts at the spawner's lattice | the entity is the item's matter: `min(item, block)` turned a normal cart into a 1/8 cart (matter x1/512) and a 1/8 boat into a normal boat |
| D341 | What a scaled thing leaves is matter of its home lattice: its own item, its contents (container vehicles keep items unstamped, 12.3), and a lattice-size mob's loot-table produce (instead of Gulliver's count change) | conserved matter (DESIGN 11.4, 16.2, store text); vehicle drops multiplied matter by 512 |
| D342 | A scaled hanging thing's block position is a lattice position; its box is vanilla's in lattice units x 2^k; its survival is checked in its lattice level; markers support hanging things as the blocks they stand for; a scaled end crystal explodes at 6 x 2^k | it was re-anchored to the world block and popped off within 100 ticks; Fabric's `isSolid` never held for markers |
| D343 | The client learns a scaled thing's home lattice with its pairing packets and boxes and draws it at that size; a scaled hanging thing ignores position packets on the client (it doesn't move; the add packet names its lattice block) | tags live on the server only; packets in one bundle, so no frame at the wrong size |
| D344 | Maps (and anything asking `getMapColor`) see a marker as the block it stands for | scaled builds were invisible on maps |

## How verified

- `scripts/quickcheck.sh`: OK on both loaders (build, JUnit — `LatticePayloadsTest` counts 13 clientbound packets —,
  static mixin checker).
- Self-test part 22 (`debug/SelfTestEntitiesR6`, index 22, starts at tick 20; 30 place checks + 3 after the restart):
  a 1/8 body's 1/8 boat item on 1/8 water and on normal water places one 1/8 boat (width 1.375/8, on the 1/8 surface);
  a normal body's normal boat is vanilla's (not rerouted, home 0, full width); a 1/8 chest boat takes only 1/8 items and
  keeps them unstamped; a 1/8 cart on a 1/8 rail is a 1/8 cart; a 1/8 cart on a normal rail and a normal cart on a 1/8
  rail are refused and kept; 1/8 item frame and painting on a 1/8 wall and on a normal wall, all still there after 200
  ticks with 1/8 boxes; a 1/8 end crystal on 1/8 obsidian is 2/8 wide and explodes at 0.75 (takes a 1/8 dirt beside
  it, leaves a normal dirt 1.5 blocks away); a 1/8 cow drops only 1/8 beef/leather, a normal cow normal loot; a world
  cell with a 1/8 stone is stone on maps; broken: one 1/8 boat item, one 1/8 minecart item, a 1/8 chest boat item and
  its 1/8 diamond. Verify: the 1/8 boat is still a 1/8 boat; the frame and painting hang at their saved lattice block
  with 1/8 boxes and survive the check in their lattice.
- `scripts/selftest.sh 26.3 fabric`: place 1013 ok / 0 FAIL, verify 69 / 0 (both PASS). Earlier runs on this loaded
  machine (load average 18-28, several parallel self-tests) hit the 60 s watchdog during tick-0/early chunk generation
  of other parts (`SelfTest.seam`, `SelfTestItemsR6`, `SelfTestR6Effects` forcing chunks); reruns passed.
- `scripts/selftest.sh 26.3 neoforge`: **not green yet on the final commit**. One complete run (before the last test
  fix) had place 1008 ok / 5 FAIL and verify PASS: every part-22 check green except the crystal-blast geometry (the
  obsidian shielded the test dirt; fixed, green on Fabric) and four P5 tick-1 export checks disturbed by this part forcing
  chunks at tick 0 (moved to tick 20; green on Fabric). Four later NeoForge runs hit the 60 s watchdog in the main
  self-test's early work (`SelfTest.propertyTest` twice, `SelfTest.seam`, chunk loading), before part 22 starts, at load
  average 17-28; the integrator should rerun NeoForge on a quieter machine.
- Not run here (integrator, one client at a time): drawing on a client (boats, carts, frames, paintings at 1/8),
  a rider seated in a 1/8 boat, a 1/8 player steering one.

## Open

- **Steering prediction for a scaled boat or cart**: the client moves a vehicle its player controls in the world, not
  in a frame (only the local player is framed on the client, D250); the server's frame physics and the client disagree
  and the server corrects. Needs client frames for vehicles (round 5 open item "vehicles of framed players").
- Leads keep no scale: a leash broken from a 1/8 knot drops a normal lead (the leash holds no item).
- A scaled spawn egg on normal water does nothing (its frame sees a cover, not a `LiquidBlock`); without Gulliver an
  egg's mob is normal size (as every exported living body).
- A scaled armor stand's equipment drops at the world block above it (`Block.popResource` at `blockPosition().above()`).
- Hopper minecarts take item entities through `Boundary.mayMove(null, ...)`, which treats an unstamped stack as the
  container's own (the block-family package owns hoppers).
- Map markers of a map in a scaled item frame use its lattice block position.
- After the restart the self-test's 1/8 boat on 1/8 water is found at the pool's floor (y +0.00 instead of +0.11) at
  verify tick 50: probably it ticked in its frame before its lattice chunk (the 1/8 water) was loaded. Not looked into.
- Not checked in a running client: the drawing at scale, the synced home lattice, the seated rider, the client box.
- Untested paths (built, no self-test station): armor stand drops, leash knots, glow frames, rafts, hopper/chest
  minecart menus (same `Boundary` rule as the chest boat, which is tested), shearing/brushing loot of a 1/8 mob.
