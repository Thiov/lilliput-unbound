# R8 block families across scales (round 8, D385–D389, self-test part 29)

The last open block-family items of `R7-blocks.md` ("Open"). Branch `worktree-agent-a0c48fa2774cf162c`, based on main
cf36216. `GB/` = `src/common/java/gulliverblocks/`; code in `GB/family/` (`Contact`, `Targets`, `Replace`) and
`GB/mixin/family/` (`*R8B`).

## Built

| # | Open item | Fix |
|---|---|---|
| 1 | Honey and slime landing/sliding, turtle eggs and redstone ore stepped on, stalagmites, sculk sensors and shriekers, lava cauldrons weren't forwarded; the forward tested the block's whole cell | `family/Contact` (D385). **Landing**: `MixinEntityContactR8B` redirects `Entity.checkFallDamage`'s `Block.fallOn`: when the cell under the body's sole is a marker, the real block under its centre (else the first under its sole) lands it, in its own level, by its own `fallOn`: slime cushions, honey reduces, hay/beds reduce (any block's fall reduction), a stalagmite tip impales (spines rule), turtle eggs crack (crush rule); farmland falls like any block (trampling stays `Contact.fallOn`'s). **Slime as a surface** (D45, both sides, so the client predicts its player): `Contact.sole` = `Surfaces.surface` of the marker cell under the sole; slime there slows a walking body (`SlimeBlock.stepOn`, movement only, HEAD of `applyEffectsFromBlocks`) and is the block a body bounces off (`@ModifyVariable` of `restituteMovementAfterCollisions`' block state, both NeoForge overloads). **Honey's slide**: forwarded `entityInside` with vanilla's `isSlidingDown` in the honey's blocks (body position and width converted), the slide in the body's units. **Stepped on** (server, `Contact.stepOn`): turtle eggs (crush), redstone ore and sculk shriekers (touch) by their vanilla `stepOn`; sculk sensors by vanilla's step vibration with the source at the body's position in the sensor's level. **Inside shape**: the forward tests the block's `getEntityInsideCollisionShape` in its level (a lava cauldron burns only a body reaching its lava; powder snow keeps R7's feet rule); lava cauldrons forwarded (harm rule). |
| 2 | NeoForge's `canTrample` and farmland trample event didn't run for forwarded trampling | `Contact.fallOn`, NeoForge branch (D386): vanilla's test in the farmland's blocks (random, volume), griefing by NeoForge's own rule (spawn protection for players, `EventHooks.canEntityGrief`), the entity's `canTrample` where its class overrides it (with the fall distance in farmland blocks), then `BlockEvent.FarmlandTrampleEvent` (cancelable). Fabric unchanged. |
| 3 | Lightning ignored rods of paged lattices (1/16, 1/32); copper cleaning and the bolt's fire used the world cell | `family/Targets` (D387): the rod search walks every page of the tile at the strike point (`LatticeWorld.pages`/`tile(k, tx, tz, page)`); `MixinLightningBoltLatticeR8B`: a bolt striking a world cell holding a lattice rod lights vanilla's fire (the cell above the rod and 4 random cells around, vanilla's rules) in the rod's lattice level instead of the world, and runs vanilla's copper cleaning (`clearCopperOnLightningStrike`, invoker `LightningBoltInvokerR8B`) at the rod in its level. |
| 4 | Insertion blocks without self-test coverage | Part 29 covers the chiseled bookshelf, shelf, powered shelf (hotbar swap), decorated pot, flower pot, composter, respawn anchor, beehive, vault, campfire and the lectern's take-book button (see Verification). |
| 5 | Gulliver #41 by absolute size also made a 4x giant ignore a 2x/4x cactus | D388: `Contact.inside` marks the forwarded spines call (`Contact.pricking`); `MixinGulliverPrickR8B` (`@Pseudo`, target `gulliver.common.SizeScaling.prickProof`, `require = 0`) answers "not prick-proof" during it. Scaled spines follow Lilliput's relative rule (D368), spines of the body's own level Gulliver's. Without Gulliver the mixin has no target. |
| 6 | Placement contexts don't say which cell is asked | `Replace.marker` (D389): a context's own asks are always its `getClickedPos()` (the constructor asks while `replaceClicked` is still `true`, so that is the clicked cell; `canPlace` asks the target); other asks (a door's top, a bed's head, a tall plant's top, a wall skull) are of a neighbour: the one neighbour presenting the asked marker state, refused when there is none or more than one. R7 took the clicked cell whenever it presented the same state, which was wrong for `canPlace`. |

## Decisions

| # | Decision | Why |
|---|---|---|
| D385 | **More contact blocks across scales.** A landing is decided by the real block under the body's sole (its centre first) when that cell is a marker: slime, honey, hay, beds and any block's own `fallOn` (surface rule: any size, D45), a stalagmite tip by the spines rule (body < 4 × block), turtle eggs by a **crush rule** (body ≥ block / 2); stepping lights redstone ore and sets off sculk sensors and shriekers at any size (touch), cracks turtle eggs by the crush rule; slime slows and bounces bodies as a surface (D45, both sides); honey holds a sliding body by the hold rule; lava cauldrons harm by the harm rule. The forward tests the block's entity-inside shape. | Vanilla asks the block 0.2 below the feet, which under a 1/8 layer is the normal floor: a normal body on 1/8 slime took full fall damage and didn't bounce while D45 already gave it slime's jump factor. Surface properties (friction, speed, jump, bounce, cushion) are one family and keep D45's any-size rule, so what the client predicts (bounce) and what the server deals (damage) agree. Crush mirrors hold (a body crushes what is at most twice its size; vanilla lets chickens crack eggs, so no volume test). A stalagmite is a spike: the spines rule. A touch is a touch. The inside shape is vanilla's own test (`checkInsideBlocks`); the whole cell let a body brushing a 1/8 cauldron's rim burn. |
| D386 | **NeoForge's trample hooks run for forwarded trampling**: griefing by NeoForge's rule, `canTrample` only where an entity class overrides it, then the trample event. | Vanilla's `Entity.canTrample` measures the body in its own units (a chicken never tramples), but D368 measures it in the farmland's blocks; calling it unconditionally would undo D368 for small mobs on finer farmland. An override expresses a mod's intent (never trample) and is honoured; the event lets mods cancel as for vanilla trampling. |
| D387 | **Lightning at a lattice rod acts in the rod's lattice**: paged lattices (1/16, 1/32) are searched page by page; the bolt's fire and copper cleaning happen at the rod in its level. | A rod of a paged lattice is as much a rod as a 1/8 one. Vanilla's fire and cleaning are around the struck block; the struck block is the lattice rod, so their cells are its lattice's (D351's rule, ranges in the block's own lattice blocks). A normal fire lit in the world above a 1/8 rod would be 8 times too big. |
| D388 | **Scaled spines follow Lilliput's relative rule, also for Gulliver giants**; Gulliver's absolute prick-proof size stays for spines of the body's own level. | #41 asks the body's absolute size; for a 2x cactus and a 4x giant (ratio 2) that contradicts D368 and the reason D368 uses ratio 4 (both mods consistent). Lilliput already decided before calling the cactus, so Gulliver's check stands aside only during that call. A `@Pseudo` mixin keeps Gulliver unchanged (R7's design needed a new `gulliver.api` method and a Gulliver release). |
| D389 | **A placement ask is of the context's clicked position, else of the one neighbour presenting the asked state.** | Vanilla's two own asks both use `getClickedPos()` (the field initializer makes it the clicked cell during the constructor). The other askers (doors, beds, tall plants, skulls, scaffolding) ask a neighbour; an ambiguous neighbour is refused, the conservative answer (the block isn't placed rather than a wrong cell replaced). |

## Verification

- `scripts/quickcheck.sh`: OK on 26.3 Fabric and NeoForge after every increment.
- Self-test part 29 (`debug/SelfTestR8Blocks`, origin index 29, 22 place checks incl. the tree check; 23 with
  `GB_SELFTEST_MIN_LATTICE` <= -4; no verify checks). Insertion, each a 1/8 block used by a normal player through
  `Hands.use`: a chiseled bookshelf refuses a normal book, takes a 1/8 one (kept without the component) and gives it back
  at 1/8; a shelf refuses a normal apple and takes a 1/8 one; a powered shelf doesn't swap while hotbar slots 6-8 hold a
  normal item, swaps a 1/8 hotbar and swaps it back at 1/8; a decorated pot refuses normal flint and takes one 1/8 flint;
  a flower pot refuses a normal poppy, takes a 1/8 one and gives it back at 1/8; a composter refuses a normal pumpkin pie
  and composts a 1/8 one; a respawn anchor isn't charged by normal glowstone (which then acts as its own item) and is by
  1/8 glowstone; a full beehive refuses a normal bottle and fills a 1/8 one with 1/8 honey; an active vault refuses a
  normal trial key and unlocks with a 1/8 one; a lit campfire refuses normal beef and takes 1/8 beef; a lectern refuses a
  normal book, takes a 1/8 one, and its take-book button hands it back at 1/8 (the menu is made inside a framed use as
  `Hands.use` would open it: NeoForge's `ServerPlayer.openMenu` needs a real network channel, which the test player
  hasn't). Contact (no-AI pigs): from 10 blocks a normal pig takes nothing on 1/8 slime, less on 1/8 honey than on stone,
  more on a 1/2 stalagmite tip, as on stone on a 1/8 tip; slime slows a walking pig (0.2 -> 0.08) and is what it
  bounces off (stone where the sole is stone); 1/8 turtle eggs crack under a landing pig; 1/8 redstone ore lights and a
  1/8 sculk sensor is set off when stepped on; 1/8 farmland is trampled (on NeoForge through the trample event path); a
  1/8 lava cauldron burns a 1/64 pig in its lava, not one above the lava inside its rim. Lightning: thunder near a
  weathered 1/8 rod aims at the world cell above it and the bolt cleans its copper at its lattice; with paged lattices
  thunder finds a 1/16 rod and the strike powers it.
- Full server self-tests in this worktree (base main cf36216):
  - NeoForge (final code): place **1125 ok / 0 FAIL**, verify **72 ok / 0 FAIL**, PASS.
  - Fabric: place **1125 ok / 0 FAIL**, verify **72 ok / 0 FAIL**, PASS, on the code before the last commit (e9b110d
    only changes how part 29's lectern check makes the menu; that check passed on Fabric through `openMenu` before).
  - Fabric with `GB_SELFTEST_MIN_LATTICE=-5` (one run, before the 10-block landing fix): place 1160 ok / 1 FAIL, verify
    85 ok / 0 FAIL. The one FAIL was part 29's landing check expecting damage from a 5-block fall on honey (vanilla rounds
    it to 0; the check now falls 10 blocks and passed on both plain runs); the paged-lattice rod check passed.
  - Earlier runs found three wrong expectations, not code faults: the lava cauldron's inside shape includes its walls
    (vanilla burns a body touching the rim), a refused block item acts as itself (normal glowstone was placed), honey's
    5-block landing. One code fault: honey's landing used the hold rule (fixed: landings are surfaces except spikes and
    eggs).
- Not run: the self-test with the Gulliver jar (D388's `@Pseudo` mixin is only applied there); client checks (no
  client-only code; slime's bounce and slow-down run on the client through `Surfaces.client`, unverified on a client).

## Open

- **Players and slime/honey across scales**: slime's slow-down and bounce run on both sides (surfaces, D45), but honey's slide, cobwebs and sweet berry bushes across scales are server-only: a player's client doesn't predict them (the server's view differs until it corrects). Design: a client `Contact` path through `Surfaces.client` for the movement-only effects (honey slide, stuck multiplier), like D45's speed factors.
- Honey's slide, the slime bounce through real physics (only `Contact.bounce`'s answer is checked), stalagmite tips at 1/2 from a body that is itself framed, sculk shriekers, the bolt's fire at a lattice rod (the test server's difficulty may not light fire) and the Gulliver prick scope (needs `GB_SELFTEST_GULLIVER_JAR`) are built but not self-tested.
- The prick scope (D388) covers synchronous damage; a framed body's deferred damage reaches Gulliver's check after the scope has closed (Gulliver's absolute rule then decides). Design: carry the decision on the deferred hurt (a flag on the deferred record) and reopen the scope when it is applied.
- Pointed dripstone falling as a block (a stalactite's falling block hitting bodies) is the entities package's (falling blocks of a lattice).
- A paged rod is found only when it is the topmost block in its own page's heightmap and its world cell is the column's topmost; a block of a higher page in the same world cell above it isn't seen by the page heightmap (the world check catches every other case).
- Water cauldrons don't douse burning bodies across scales (not in the forward list; same shape test would apply).
