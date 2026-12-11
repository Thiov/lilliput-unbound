# R7 block families across scales (round 7 item 2, D365–D369, self-test part 25)

Round 7's share of the round-6 block-family open items (`R6-blocks.md` "Open" 4–7, `R6-entities.md` hopper minecart
note). Branch `worktree-agent-ae2be076e2565574a`, based on main c79b264. `GB/` = `src/common/java/gulliverblocks/`; new
code in `GB/family/` (`Insertion`, `Contact`, `Replace`, `Targets`) and `GB/mixin/family/` (`*R7B`).

## Built

| # | Open item | Fix |
|---|---|---|
| 4 | Right-click insertion changed an item's scale: a normal disc went into a 1/8 jukebox and came back out at 1/8; buckets, bottles, books, plants and taken items came back normal | `family/Insertion`, `MixinInsertionR7B` (HEAD of `BlockStateBase.useItemOn`, vanilla's path and `Hands.use` alike): jukebox, lectern, chiseled bookshelf, decorated pot, campfire, shelf (a powered shelf checks the whole hotbar), flower pot, composter, respawn anchor, every cauldron, beehive (glass bottles only), vault and cake (candles) refuse an item whose scale isn't the block's lattice; the block is then used as with an empty hand (D314's answer). `Hands.use` wraps its framed block use in `Insertion.use`: the accepted held stack (a powered shelf's hotbar) is stripped for the call and stamped again if it is still the player's afterwards; every unstamped stack the player's inventory receives meanwhile (`Inventory.add`, `Inventory.setItem`, `LivingEntity.setItemInHand`: `MixinInventoryHandedR7B`, `MixinLivingEntityHandedR7B`) is stamped with the block's lattice. Drops (a jukebox's disc, compost, campfire food, vault loot) leave the lattice as item entities and are stamped by the export as before. The lectern's "take book" button (`MixinLecternMenuR7B`) runs outside the use: the menu keeps the lattice it was opened in. D314's hook skips the stripped stack (its holding was checked before stripping). |
| 4b | A 1/8 cake fed a normal body a whole slice | `MixinCakePortionR7B` (`CakeBlock.eat`'s `FoodData.eat(2, 0.1)`) → `Insertion.cakeBite`: vanilla's nutrition and saturation times `HandlingLaw.dose` of the effective ratio (D310), nutrition rounded stochastically. Candle cakes eat through the same method. |
| 5 | Contact effects never crossed scales: markers had no `entityInside`, and vanilla's `stepOn`/`fallOn` ask the block 0.2 below the feet (the normal floor under a 1/8 magma or farmland) | `family/Contact`. `LatticeMarkerBlock.entityInside` forwards: a split cell to the real finer blocks inside it that the body's world box touches (any depth), a cover to its owner. `MixinEntityContactR7B` (HEAD of `Entity.applyEffectsFromBlocks(List)` and `Entity.checkFallDamage`) forwards `stepOn` (magma) and `fallOn` (farmland) from the marker cells right under the body's sole. Each block acts at most once per body, event and tick, by its own vanilla code in its own level; damage reaches the body in its world (`MixinHurtInWorldR6B`; framed bodies: deferred as always). The size rule is D368's. Powder snow holds a living body only with its feet in the snow (vanilla's "in block" test): its in-block state is set to the snow for the call when the feet are in the snow's cell. Trampling: vanilla's test (random < fall distance − 0.5, a player or mob griefing, width² × height > 0.512) with distance and body measured in the farmland's blocks, then the farmland's own `turnToBaseBlock`. Blocks of the body's own level are untouched (vanilla's and Gulliver's rules). |
| 6 | A 1/8 block couldn't be placed into a world cell of short grass (or a snow layer, a flower), nor a 2x block over them | `family/Replace`, `LatticeMarkerBlock.canBeReplaced(state, context)`: a cover in a fine lattice whose owner (world or finer lattice) is vanilla-replaceable, holds no fluid and no block entity (snow only at one layer), and isn't the item's own block, answers like its owner; a coarse lattice's split cell answers yes when its volume holds only air and such world blocks. The guard (`LatticeWorld.vanillaWrite`) then removes the owner as vanilla replaces it (no drops; a tall plant's other half goes by vanilla's shape update) before splitting the air, or clears the replaceable world cells of a big block's volume, only for the cell a placement context was just told it may replace (`Replace.approved`): fluids and other vanilla writes don't wash normal grass away. The context doesn't say which cell is asked (vanilla asks the clicked one and the target with one context): the clicked cell is taken when it holds the asked state. |
| 7 | Lodestone compasses linked to a 1/8 lodestone pointed into the lattice level's dimension; lightning ignored lattice rods | `family/Targets`. `MixinCompassLodestoneR7B`: the link stores the world dimension and the world cell at the lodestone's centre. `MixinLodestoneTrackerR7B`: the compass keeps its target while that world cell holds a lodestone of some lattice (never loads a chunk for it: kept while unloaded). `MixinServerLevelRodR7B` (RETURN of `ServerLevel.findLightningRod`): rods of each lattice level within 128 of its own blocks (around the mapped point), topmost in their lattice column and in a topmost world cell; the closest of these and the world's wins; the target is the world cell above the one holding the rod's top. `MixinLightningBoltRodR7B`: a bolt striking a world cell that holds a lattice rod strikes the topmost one there (`onLightningStrike` in its level). |
| — | Hopper minecarts took normal item entities as their own (`Boundary.mayMove(null, ...)` read an unstamped stack as the container's) | `Boundary.mayMove`: into a container entity (a hopper minecart sucking in item entities, which live in the world) with no source container, the stack's real scale must be the cart's home lattice. |

## Decisions

| # | Decision | Why |
|---|---|---|
| D365 | **Right-click insertion keeps scale.** A block whose use moves the held item's matter into it (jukebox, lectern, chiseled bookshelf, decorated pot, campfire, shelf, flower pot, composter, respawn anchor, cauldrons, beehive bottles, vault keys, candles on cakes) takes only items of its own lattice; any other item is refused and the block is used as with an empty hand. Tools keep acting through the item's own `useOn`. | 12.3: items only move between containers of their own scale; crossing scales is the Press's job. Without it a normal disc became a 1/8 disc inside a 1/8 jukebox. The empty-hand answer is D314's, so a refused item behaves like any item the block doesn't take (a jukebox still gives its disc back, a lectern still opens). One hook covers vanilla's path and the lattice path. |
| D366 | **What a lattice block hands back is matter of its lattice.** During a framed block use the accepted held stack is stripped for the call and stamped again if still the player's; whatever the player's inventory receives unstamped is stamped with the block's lattice; drops are stamped by the export; a lectern menu remembers the lattice it was opened in. | Block entities keep items without the component (D29): keeping the stamp inside would make hand-inserted and hopper-fed items differ (a decorated pot wouldn't stack them) and leave stamped items where the lattice defines the scale. Stamping at the inventory's entry points covers every vanilla hand-back (`ItemUtils.createFilledResult`, `addItem`, a shelf's swap) without a hook per block. |
| D367 | **A cake slice feeds by the portion law**: vanilla's food times `dose(effective ratio)` (10.3, D310). A normal body gets 1/512 of a slice from a 1/8 cake, a 1/8 body a whole slice from a 1/8 or a normal cake. | The same law as eaten items (`Portions`). A slice is always taken whole: with the effective ratio at most 1, a bite's `1/D` is at least a whole slice. |
| D368 | **Contact effects across scales by a size rule**: harm (fire, soul fire, campfires, magma, wither roses) when the block is at least 1/8 of the body; spines (cactus, sweet berry bushes) when the body is less than 4 times the block; hold (cobwebs, powder snow) when the block is at least half the body; farmland is trampled by vanilla's own test in the farmland's blocks. Markers forward `entityInside`, the cells under the sole `stepOn`/`fallOn`; once per body, block, event and tick. | R6-blocks designed spines with the /8 harm rule. Changed for an objective reason: Gulliver #41 makes a body 4 times a normal cactus prick-proof; with /8, a normal body would feel a 1/4 cactus while a 4x giant doesn't feel a normal one, the same ratio. Ratio 4 keeps both mods consistent (a 2x giant on a normal cactus and a normal body on a 1/2 cactus are both pricked). The sole-cell forward is needed because vanilla's `getOnPosLegacy` is 0.2 below the feet: under a 1/8 magma layer it is the normal floor. |
| D369 | **Placing into replaceable cells across scales, and the aiming blocks.** A finer block may take a cell of a replaceable coarser block (short grass, flowers, one snow layer; not its own block, none with fluid or a block entity), a big block may stand over replaceable world blocks; the replaced block goes without drops, as vanilla, and only for an actual placement. A lodestone compass stores the world dimension and world cell; lattice lightning rods draw lightning within 128 of their own blocks and are struck in the world cell holding them. A container vehicle takes item entities of exactly its home scale. | Vanilla's replace semantics at every scale (DESIGN 9.3). Removing replaceable owners for every vanilla write would let a 1/8 trickle of water wash away normal grass; the approval ties it to placement contexts. A lattice dimension and lattice position mean nothing to the player's client (the needle spun). The rod's range follows D351 (ranges in the block's own lattice blocks), which also keeps the POI search at vanilla's 17x17 chunks per lattice. Vehicles live in the world, where an unstamped item entity is a normal one. |

## Verification

- `scripts/quickcheck.sh`: OK on 26.3 Fabric and NeoForge (build, JUnit, static mixin checker) after every increment.
- Self-test part 25 (`debug/SelfTestR7Blocks`, origin index 25, 24 place checks incl. the tree check + 1 verify check): each step is
  wrapped so a crash fails this part's check instead of ending the run. Insertion: a 1/8 jukebox refuses a normal disc
  (it stays in the hand), takes a 1/8 disc and keeps it without the component, gives it back as a 1/8 item entity; a 1/8
  water bucket fills a 1/8 cauldron (level 3) and leaves a 1/8 bucket in the hand; a 1/8 cauldron refuses a normal water
  bucket. Cake: a 1/8 body eats a whole slice of a 1/8 cake (food +2, saturation +0.4), a normal body 1/512 of one. A 1/8
  dirt placed on a grass block replaces the normal short grass standing there (and is still there after the restart,
  with the 1/8 cauldron's water). A compass used on a 1/8 lodestone points at its world cell and keeps the target on its
  tick. Thunder near a 1/8 lightning rod aims at the world cell above it; a bolt striking that cell powers the rod. A 1/8
  hopper minecart takes a 1/8 item entity (stored without the component), not a normal one. Contact (no-AI pigs, the
  1/8 ones framed): a normal pig isn't pricked by a 1/8 cactus but is by a 1/2 cactus; a 1/8 pig is pricked by a normal
  cactus; a normal pig standing on 1/8 magma burns; a 1/8 cobweb holds a 1/8 pig and not a normal pig; a normal cobweb
  holds a 1/8 pig (and the three cacti still stand at the check).
- Full server self-tests in this worktree (base main c79b264 + this branch):
  - Fabric: place **1066 ok / 0 FAIL**, verify **72 ok / 0 FAIL**, both phases PASS. (The first Fabric run had 2 FAILs,
    both this part's: the sand under the cacti was the floor layer with air below, fell, and the cacti broke; stone under
    the sand and a "cacti still stand" check fixed it. Every other check of that run passed.)
  - NeoForge: place **1066 ok / 0 FAIL**, verify **72 ok / 0 FAIL**, both phases PASS.
  - Part 25 is 24 place + 1 verify checks of these (every one ok on both loaders).
- Not run: the self-test with the Gulliver jar (Gulliver's prick-proof giants are untouched code); client checks (no
  client code changed; the client doesn't predict being held by scaled cobwebs, the server corrects).

## Open

- Chiseled bookshelves, shelves (incl. the powered hotbar swap), decorated pots, flower pots, composters, respawn
  anchors, beehives, vaults, campfires and the lectern's take-book button are built but not covered by the self-test
  (the jukebox, cauldrons and cake are).
- Gulliver's prick-proof rule (#41) is by absolute size at `isInvulnerableTo`: a 4x giant also ignores a 2x or 4x
  cactus (ratios 2 and 1). Design: Gulliver's `prickProof` asks the ratio of the body to the block that pricks, through
  `gulliver.api` (Lilliput answers the block's lattice for a cactus damage source dealt in a lattice level).
- The forward tests the body's box against the block's whole cell, not its entity-inside shape (only powder snow
  overrides that among the forwarded blocks; its context-dependent shape is read through the marker's collision shape).
- Other contact blocks aren't forwarded: honey and slime landing, turtle eggs and redstone ore stepped on, pointed
  dripstone falls, sculk sensors stepped on, lava cauldrons. Speed and jump factors already read through markers (D45).
- NeoForge's `canTrample` and farmland trample event don't run for forwarded trampling (vanilla's test is replicated).
- Lightning: paged lattices (1/16, 1/32) are not searched; copper cleaning and the bolt's fire use the world cell.
- Fluids flowing into covers of replaceable blocks don't replace them (by design, D369); a 2x block placed over
  replaceable world cells is built but not self-tested.
- Placement contexts don't say which cell is asked; when the clicked cell and the target cell present the same marker
  state (identical cover props), the clicked one is answered (a placement into the target may then be refused as
  before).
