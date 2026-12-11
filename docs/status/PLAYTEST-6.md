# Owner play-test 6 (2026-12-11) — findings and audit

Build played: Lilliput main 7e37763 with Gulliver 157e76c (the play-test 5 jars). Reports from the
owner, plus a code audit of the same areas (sounds; entity items, block families and redstone
across scales). Nothing of this was fixed in the code before; every finding below is current.
`GB/` = `src/common/java/gulliverblocks/`, `MC/` = decompiled vanilla 26.3.

## Fixed in this session (not committed yet)

| # | Report | Cause | Fix |
|---|---|---|---|
| 1 | Game crashes when putting dirt in a crafting table (the wand recipe) | Any crafting/anvil/loom/... menu of a **normal** block crashed the server on its first tick: `MixinMenuLatticeRange` returned null from the `ContainerLevelAccess` lambda, which vanilla wraps in `Optional.of` (NPE). Since c43daa9 (2026-10-31); self-tests only opened lattice menus. | Lambda returns `Optional`; self-test P4 check "a crafting menu of a world block answers vanilla's range check, no crash". Fabric self-test 898 + 65, zero failures. |
| 2 | Opening a scaled chest plays no opening sound (closing does); a scaled door opened by redstone plays no sound | `LatticeLevel.playSeededSound` (D288) measured the listener's distance with `p.distanceToSqr`, but a player acting on a lattice block is framed in it (`Hands.framed`), so its position is in lattice coordinates and it was skipped. Closing runs unframed. Lever/button/plate → door runs inside the actor's frame. | Measure from `ScaleFrame.worldOf(p, p.position())`. Also restores the lever click, bell, candle snuff, respawn anchor, cauldron, berry picking, decorated pot, lectern, fire charge and every other unpredicted sound of the actor's own action. Not checkable in the server self-test (test players have no connection): needs a player-scenario station. |

## Owner decisions (2026-12-11, after the audit)

- **Holding, one relative law for every size** (replaces D301's "up to normal" and 10.2's r <= 4):
  "a 1/8 player can hold size 1 items/blocks, nothing more than that; take that as a general rule
  for everything." A body holds and uses items up to 8x its own size (1/8 → normal, 1/4 → 2x,
  1/2 → 4x, 1 → 8x, 2 → 16x, 8 → 32x; 1/16 → 1/2, 1/32 → 1/4 with Lilliput installed). An item
  bigger than that is inert: not drawn, no use, no placing, no damage part, no Gulliver tool power.
  An item between the body's size and 8x works as a normal item does in a Gulliver tiny's hand
  (ratio 1), at every size; smaller items keep their ratio (10.2 window floor 1/16).
- **Armor only at your own size**: worn armor fits only the body's own lattice (no D301 ratio-1
  exception).
- Paper and Gulliver's other tiny tools: relative to the item (paper at least ~4x its holder, Gulliver's
  0.3 threshold), and only while the holder can hold it.
- Gulliver issues to fix now: #36, #41 (fix first), #38, #37, #35, #25 (worth doing); the rest later.
- Then everything else in this note, in priority waves within the budget rule.

- **Carrying** (owner, same day): an item more than 8x your size can't be picked up, can't be taken out of chests or result slots, and falls out when you shrink; creative and spectator are exempt (D316, D317).
- **The wand's look** (owner): a classic black and white magic wand with the loaded block floating above it, and **a real 3D rod**, not a stepped sprite (D360–D364). **Unloading** gives items at the size dial's size, at most what you can carry (D400).
- **Working rules** (owner): commit and push straight to main when checks are green; subagents run on Opus, never Fable (Fable also counts toward the weekly limit); the weekly budget may go up to 99 % when the owner says so (2026-12-11).
- Rounds 7 and 8 ("can you do those still open?", "why not do the still open ones as well?"): the open items of each round, see R7-*.md and R8-*.md.

Reserved for this round: items law D310–D319 (self-test part 19), sounds/effects/menus D320–D329
(part 20), redstone D330–D339 (part 21), entity items and projectiles D340–D349 (part 22), block
families D350–D359 (part 23), the wand's new look D360–D364.

## Items and sizes

- **Paper glides at too small a size gap.** Gulliver 157e76c glides when `paperSize > holderSize`, so 1/4
  paper glides a 1/8 player. Gulliver alone glides with normal paper when `size < 0.3` (`isTiny`):
  the item is at least ~3.3x its holder. Proposed: the same test relative to the item,
  `holderSize / ItemScale.size(paper) < 0.3` (powers of two: paper at least 4x you). Same for the
  lily-pad raft (`isTiny`), the lily-pad umbrella (`<= 0.5`), the string climb rope (`isTiny`), the lead
  rope (`!isHuge`), slime-ball climbing and the "pointy item" use privilege (`GulliverEnvoy`,
  `InteractEventHandler`, `MixinLivingEntity`). Gulliver alone stays exactly as it is.
- **Too-big items still work while invisible.** D301 hides an item bigger than normal in a tiny's hand
  (`ScaledItems.factor` returns 0) and `ItemLaws.mayUse` refuses `use`, but Gulliver's passive item
  powers (glide, raft, umbrella, ropes) ignore it, so 2x paper glides a 1/8 player unseen. Proposed:
  Gulliver asks the provider whether the holder can hold the stack (`ItemScale` gains a
  `canHold(LivingEntity, ItemStack)`), and a too-big item is fully inert, with a visible cue (slot
  tint and an action-bar line) instead of silently invisible.
- **The holding limit is not relative.** Today: bodies under 1 hold up to normal (r up to 1/size),
  bodies from 1 hold r <= 4. So a 1/2 player can't hold a 2x item but a normal one holds 4x.
  Proposed one law: hold and use up to 4x your size, never less than normal size (Gulliver's own
  tinies keep normal tools at 1/8, 1/16, 1/32).
- **D301 side effect: armor and elytra fit tinies at any size up to normal.** `HandlingLaw.effective`
  answers 1 for an item between the body and normal, and `ItemLaws.fits` uses it, so a 1/8 player
  wears 1/4, 1/2 and normal armor. That defeats "craft 1/8 armor that fits" (24, D241). Needs a decision.
- **Projectiles carry no scale** (known: R4-things, D215). A 1/8 bow takes 1/8 arrows but shoots a
  normal arrow (range, damage, trail, sticking); the same for crossbows, tridents, snowballs, eggs
  (normal chicks), pearls, potions (splash radius 4 world blocks), XP bottles, wind charges, fire
  charges; fishing hooks, fireworks and eyes of ender aren't framed at all. Mobs' ammo isn't filtered.

## Sounds and effects still open (audit)

High confidence unless noted.
- Items used on lattice blocks are silent for the user: axe strip/scrape/wax-off, hoe, shovel path,
  flint and steel, honeycomb, brush, scaled buckets (server excludes the user, the lattice client
  never predicts `useOn`; `LatticeHandsClient.java:145-153`, `matter/ItemUse.java`).
- `ServerLevel.sendParticles` from a lattice level reaches nobody (lattice levels have no players):
  sculk vibrations and catalyst souls, decorated-pot dust, jukebox notes, eyeblossom, creaking heart,
  powder snow, bucket evaporation, mud splash.
- Jukebox songs in lattices play at raw lattice coordinates on the client (`LevelEventHandler`
  `playJukeboxSong` goes straight to the sound manager; `ClientLatticeLevel` maps only `playLocalSound`).
- Scaled TNT's fuse hiss is mapped twice (the TNT is exported before vanilla plays it).
- Medium: vanilla packets broadcast to the lattice dimension also reach the framed actor at lattice
  coordinates (duplicates in the wrong place); world-level effects of a framed action skip the actor
  (a scaled lever powering a world door). A `PlayerList.broadcast` mixin using the frame's world
  dimension and `ScaleFrame.worldOf` fixes both.
- Block-entity-only updates (`sendBlockUpdated` without a state change) never reach clients: sign
  text, campfire items, conduit, shelf, spawner/trial spawner/vault displays (`MixinLevelChunkTrack`).
- Left-click on a lattice block never calls `BlockState.attack`: scaled note blocks play nothing,
  redstone ore doesn't light, the dragon egg doesn't teleport (`Hands.java:376-391`).
- Unframed bodies walking on scaled floors hear the marker's stone sound and make no landing or
  sprint particles (markers have no sound type; `Surfaces` resolves friction/speed/jump only).
- Game events: only framed bodies' events reach the world; redstone-driven doors, containers and
  jukeboxes in lattices are inaudible to world sculk/wardens/allays; nothing reaches lattice sculk.
- Lower: lattice spawner poof lost; beehive bottle sound misplaced; D282 place sound plays even when
  the server refuses; pitch/volume clamps (a 1/8 note block heard at size 1 clamps to pitch 2.0).

## Things that don't exist or don't work at scale (audit)

### Items that make entities
- **Boats and chest boats: always a normal boat.** `BoatItem` places through `use()`; only buckets and
  lily pads are rerouted (`ItemUse.aims`), `Hands.place` handles `BlockItem` only. A tiny usually can't
  place it at all (a full-size box collides with tiny scenery). The scaled item is used up.
- Even a real scaled vehicle (made inside a lattice): breaks into a **normal** item (x512 matter; no
  entity drop is stamped), is drawn full size on the client (home lattice not synced), chest boat and
  chest/hopper minecart inventories have no scale rule, steering with a rider is unpredicted.
- Minecarts: `useOn` with `k = min(item, block)`: a 1/8 cart on 1/8 rail works (server side), a normal
  cart on 1/8 rail becomes 1/8, a 1/8 cart on normal rail fails. Entity-placing items should use the
  item's own lattice.
- Item frames, glow frames, paintings, leash knots: exported with `snapTo`, re-anchored to the world
  block, pop off within 100 ticks and drop unscaled items; leashes break.
- Armor stands: placed at the finer lattice, drop a normal armor stand.
- End crystals: drawn full size, explode at full power 6 (export rescales only primed TNT).
- Spawn eggs on water/air (`use()`): normal mob. Without Gulliver every exported living entity is
  normal size (spawn eggs, golems, withers built at 1/8, turtle eggs, frogspawn).
- Maps: scaled builds are invisible (markers have no map colour).
- Scaled mobs don't drop scaled loot (promised in DESIGN 11.4/16.2 and the store text; Gulliver's
  `LootScaling` only changes counts).

### Block families (the DESIGN 13 table claims these work)
- **Spawners, trial spawners, vaults never activate**: they look for players in their own level, and
  lattice levels have none (`BaseSpawner.hasNearbyAlivePlayer`, `PlayerDetector`).
- **Beacon and conduit effects, conduit attacks, bell raider glow, hopper item pickup, dispensers on
  entities (shears, armor, saddles) do nothing**: their entity queries go through the Entity Window,
  which is empty when no body is framed there (`frame/EntityWindow.java:80,91`).
- **Scaled ender chests, crafters and lecterns close the moment they open**: they check range through
  `Container.stillValidBlockEntity` (lattice coordinates), which the range mixins don't cover
  (`MixinContainerBlockEntityRange` covers `BaseContainerBlockEntity.stillValid`; Crafter, ender chest
  and lectern override it). Modded menus with their own distance check fail the same way.
- **Signs and hanging signs can't be edited** (the editor opens while framed: lattice position in the
  packet, text update looked up in the world, text lost; command/structure/jigsaw screens likely too).
- **Plants can't be planted on soil of another scale** (1/8 seeds on normal farmland, saplings on
  normal dirt, sugar cane, cactus, bamboo, nether wart, mushrooms, berries): the lattice sees the
  marker, not the soil (`LatticeLevel.java:278-288`; DESIGN 13 "top slice of a normal farmland" not
  built). Same cause: soul fire on soul sand, bubble columns, campfire hay smoke, infiniburn.
  This blocks the start-tiny farming loop.
- Lodestone compasses linked to a scaled lodestone spin (lattice dimension); note blocks play harp
  across seams (instrument from the marker).
- Right-click insertion ignores scale (jukebox, lectern, chiseled bookshelf, decorated pot, campfire,
  shelf, flower pot, composter, respawn anchor, cauldron buckets/bottles, beehive bottles): a normal
  disc put into a 1/8 jukebox comes back 1/8 (`Boundary.out` re-stamps). A 1/8 cake gives full food.
- Contact effects don't cross scales: fire, cactus, magma, berry bushes, cobwebs, powder snow and
  trampling only act on bodies of their own lattice (markers have no `entityInside`/`stepOn`/`fallOn`).
- Sculk partly deaf (above); lightning rods in lattices are never struck; a 1/8 block can't be placed
  into a world cell with grass, snow or flowers, and 2x+ blocks need all world cells empty (`LatticeWorld.java:447-487`).
- Already known: bees, raids, sieges, end portals/gateways at scale, piston sliding, enchanting table
  mixed scales.

## Redstone across scales (audit)

Ranges are each lattice's own (1/8 dust carries 15 tiny blocks = 1.9 world blocks, 8x dust 120):
correct. Who may flip what follows 12.2 (a tiny uses a normal lever but can't push a normal door).

| Case | Result |
|---|---|
| 1/8 lever in the layer touching a normal door | works |
| 1/8 lever/torch/repeater/dust powering a normal block with a door, lamp or piston behind it | **broken**: the block behind is never notified (a cover notifies only its owner, `Seams.java:317-320`); it may flip late on an unrelated update |
| normal lever next to a 1/8 door, also through the block it sits on | works |
| 1/8 dust next to normal dust | **no signal** (wire-to-wire reads only a real wire); a repeater/comparator at the seam works |

- **Dust over-connects**: markers are always signal sources (`LatticeMarkerBlock.isSignalSource`), so a
  1/8 dust line passing a normal block bends into it and powers it (lamps, doors, pistons turn on);
  normal dust bends into every split cell. Wrong shapes too.
- **Comparators** fail three ways: a comparator facing a marker ignores its redstone input (markers
  always report an analog output); a normal comparator reads the far half of a split cell (reversed
  face in `Seams.java:274,293`); nothing updates it when a scaled container changes (markers are
  neither comparators nor solid, `Level.updateNeighbourForOutputSignal`). No comparator self-test.
- Repeater side-locking and redstone blocks as comparator side inputs don't cross seams.
- Observers: a 1/8 observer facing a normal block misses its changes; a normal observer facing a split
  cell fires a tick late.
- Self-tests cover only redstone block ↔ wire, a line across a tile seam, pistons and hand-used
  levers/doors; nothing covers lever → door across scales, dust ↔ dust, comparators, observers, locks.

## Docs and store text that claim more than is built

DESIGN 8.2 (hoppers), 13 (spawners, sculk, farmland slice), 11.4/16.2 and store text line 22 (scaled
loot), the store's "boats float on tiny water", "conserved matter" (vehicle drops), and the store's
wand text (pre-D303). Owner rule: the store text may only claim what is built and verified.

## The Lattice Wand's look (owner, play-test 6)

Owner: "something more simple but cool: a classic black and white magic wand with the held block
hovering over it". Agreed direction (to decide as D310 when built): a black shaft with a white tip;
the loaded block itself, small, floating above the tip, slowly turning and bobbing; its size follows
the size dial (a tiny cube at 1/8, a bigger one toward 8x) so the wand shows what it will place; the
white tip glows when charged and greys while recharging; empty: a faint sparkle instead of a block.
Replaces the wire lattices (D304) and their unbuilt animations; needs the same special item renderer
(Fabric and NeoForge) that D304's animations needed.

## Verification (main after all round-6 merges, 2026-12-11)

- quickcheck: OK on Fabric and NeoForge.
- Server self-test: **1042 + 71 checks, zero failures, on Fabric and on NeoForge**; with the Gulliver jar (main 7c50244)
  1084 + 71 on Fabric. Parts 19–24 are this round's.
- Player scenario with Gulliver 7c50244: PASS (including the new paper stations: 1/8 and 1/4 paper and 2x paper don't glide a
  1/8 player, 1/2 and normal paper do). Item check: PASS (the wand's 10 checks). Golden images: PASS (Fabric).
- Not run this round: NeoForge client checks except the wand's item check (by its agent), frame check, Sodium/compat runs.
- Test changes at integration: P7's cap check counts only what natural passes add (other parts' 1/8 test mobs share lattice
  -3); the R6 blocks sapling may have grown into an oak; P5 round 3's bone meal judges "one in eight" over 240 uses (the old
  count was a fixed draw of the fixed world seed and failed whenever parts were added). `scripts/selftest.sh` runs without
  vanilla's 60 s watchdog (heavily loaded machines killed passing runs); its own phase timeout still catches hangs.
- Seen once under heavy load: `MissingPaletteEntryException` on the light thread during tick-1 chunk forcing (as in P5.md);
  two reruns clean.

## Verification (round 7, main after the R7 merges and the boat fix, 2026-12-11)

- Server self-test: PASS on Fabric; **1103 + 72, zero failures, on NeoForge**; **1145 + 72** with the Gulliver jar (7c50244) on Fabric.
- Player scenario with Gulliver: PASS, including the new boat stations (a 1/8 player steers a 1/8 boat on 1/8 and on normal water: zero
  vehicle and player corrections, 2.92 blocks, client = server within 0.006). Item check: PASS. Golden images: PASS (Fabric).
- Not run: NeoForge client checks; living-mount steering (no station).

## Verification (round 8, main after the R8 merges, 2026-12-11)

- Server self-test: **1164 + 73 checks, zero failures, on Fabric and on NeoForge**; **1206 + 73** with the Gulliver jar (7c50244).
- Player scenario with Gulliver (Fabric): PASS, boat stations included (predicted 1/8 boats: zero corrections; an old client is now
  held back by the server's speed check, D390). Item check: PASS. Golden images: PASS. Earlier the same day on cf36216 the NeoForge
  player scenario (with Gulliver's NeoForge jar) and item check passed too.
