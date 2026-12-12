# R12 life: babies of scaled animals, drop velocity at scale, grazing at scale (D434–D437, self-test part 35)

Round 12, two of the owner's play-test 8 findings (`PLAYTEST-8.md`) and one found building the showcase world (grazing). Branch `worktree-agent-ab7fe66482c1a42d2`, based
on main 697b431 (after the 1.21.x merge). `GB/` = `src/common/java/gulliverblocks/`.

## How a scaled mob exists (found first)

Lattice levels hold no entities (8.1): a mob made in lattice k is exported into the world with a `home` tag k and its
size x 2^k, through Gulliver (`halveSize`/`doubleSize`) or, in self-tests, `Bodies.setTestSize` (D71). Its physics and
block behaviours run in its Scale Frame; its AI runs in world units. A mob Gulliver resized (the wand, potions) has the
size but no home tag. Without Gulliver there are no scaled mobs outside self-tests (D71). Item entities are matter of
their stamp's lattice and run their whole tick in that frame (D110, D111). Breeding (vanilla's `spawnChildFromBreeding`)
runs in the world, so a baby was a plain world mob: size 1, no home. Drops were made in the world with vanilla's world
speed and then moved in their frame, where that speed is 2^-k times too fast.

## What was wrong, the cause, the fix

| Finding | Cause | Fix |
|---|---|---|
| Two 1/8 animals had a normal baby | the baby is made in the world (`getBreedOffspring` → `EntityType.create`, added by `addFreshEntityWithPassengers`), nothing gave it the parents' lattice; Gulliver gives babies its configured spawn size, it inherits nothing | D434: while parents breed (`Animal`/`Sniffer.spawnChildFromBreeding`, `Fox$FoxBreedGoal.breed`, `VillagerMakeLove.breed`) a context holds their lattice; what enters the world meanwhile (`ServerLevel.addFreshEntity`) is made matter of it: a body gets home tag and size (`Exporter.bodyOfLattice`, as D378's endermite), an item (a sniffer's egg) the stamp (`GB/life/Breeding`, `MixinAnimalBreedR12L`, `MixinFoxBreedR12L`, `MixinVillagerMakeLoveR12L`, the hook in `MixinServerLevelCarry`) |
| A normal and a 1/8 animal mated | `canMate` compares classes and love only | D434: `canMate` (Animal and every override that doesn't call it: horses, donkeys, llamas, camels, wolves) is false across lattices (`MixinCanMateR12L`); both breeding goals and the brains' `AnimalMakeLove` ask it, so a normal cow in love doesn't even walk to a 1/8 one |
| A 1/8 cow spawn egg on a normal cow made a normal calf | same as the first | D434: `SpawnEggItem.spawnOffspringFromSpawnEgg` makes its baby at the egg's lattice (`item/MixinSpawnEggOffspringR12L`; static on 26.x, an instance method on 1.21.x) |
| A pregnant 1/8 frog laid no spawn beside 1/8 water (and a normal one beside normal water) | `TryLaySpawnOnFluidNearLand` looks for water around the frog's world block | D434: the behaviour runs in the frog's frame (one line in `FrameBehaviors.SOURCES`, the POI bridge's mechanism): it finds water of its lattice (or coarser water seen through the view) and places a frogspawn block of its lattice; the tadpoles hatch in the lattice and are exported at its size |
| Two 1/8 cows two blocks apart (16 of their blocks) paired and mated | `BreedGoal` searches 8 and mates within 3 world blocks, `AnimalMakeLove` walks to 2 and mates within 3 | D434: those distances x the animal's size (`MixinBreedReachR12L`, `MixinAnimalMakeLoveReachR12L`) |
| 1/8 villagers in a 1/8 village had no children | vanilla's birth first takes a free bed through the world's POI manager; 1/8 beds are points of the lattice level | D437: for framed villagers the bed search runs in their frame (`MixinVillagerMakeLoveR12L.tryToGiveBirth`): it claims a 1/8 bed within 48 of their blocks; the child's home is that bed (a lattice position, as their homes always are); the birth stays in the world |
| A 1/8 slime's children and a cured 1/8 zombie villager were 1/8 only with Gulliver | conversions keep tags (vanilla) and Gulliver's size (Gulliver's `MixinMobConvert`); self-test sizes weren't carried | `MixinMobConvertR12L` carries the self-test size through `Mob.convertTo` (self-tests only; real play has Gulliver's) |
| A 1/8 cow's 1/8 beef jumped up 2.6 blocks (20.9 of its blocks, 54x a normal beef's 0.38) and slid 28x as far; a 2x cow's 2x beef rose a quarter of its height | `ItemEntity`'s constructor sets vanilla's world speed (0.2 up, +-0.1 sideways); the item then moves in its frame (D110), where that speed is 2^-k times its own | D436: every item entity entering the world gets its velocity x `min(2^k, dropper size)` (`GB/matter/DropVelocity.onAdd`, from `MixinServerLevelCarry` after Carry's restamp, so the final scale counts) |
| A body's Q-drop left 0.3 world blocks below its eyes (under a 1/8 body's feet) at vanilla's world speed; a 1/8 sheep's wool appeared 1 block (8 sheep heights) above it | vanilla's fixed offsets from a body | D436: the hand height (0.3 below the eyes, `createItemStackToDrop`; `BehaviorUtils.throwItem`'s own height) and the shear offsets of sheep (1) and copper golems (1.5) count in the body's units; the sheep's wool spread vanilla adds after the wool entered the world is scaled too |
| A normal chest's 1/8 contents spilled at vanilla's world speed | as above | D436 (no dropper: a world block counts as size 1, the item's units cap the speed) |
| Showcase world (integrator): brown squares of normal dirt in the normal grass of the 1/8 and 1/4 animal pens | `EatBlockGoal` checks and eats at the sheep's world block: a 1/8 sheep on a normal grass block turned the whole block to dirt, and on a 1/8 grass block it found no grass (the world block there is a marker) | D435: a framed grazer's check and bite run in its frame (`GB/life/Grazing`, `MixinEatBlockGoalR12L`): it eats short grass and grass blocks of its own lattice (a 1/8 grass block becomes 1/8 dirt); on coarser grass (seen through the view) it is fed, regrows its wool, and the block stays; a bigger grazer whose frame has nothing grazes the world's grass under it as vanilla does |

The dropper is known wherever vanilla drops for an entity: `Entity.spawnAtLocation` (mob loot, equipment, gift loot:
chicken eggs, armadillo and turtle scutes, panda sneezes, cat gifts; item frames), `LivingEntity.createItemStackToDrop`
(Q, death spills, equipment), `BehaviorUtils.throwItem` (villager trades and gifts, piglin barter, allays, copper
golems), `Containers.dropContents(level, entity, container)` (container vehicles), `EntityItems.popAtScale` (armor
stands, D378), `Carrying.dropAtFeet` (D316). They open a `DropVelocity` work; an `ItemEntity` constructed meanwhile
remembers the dropper's size (`MixinItemEntityMadeR12L`), so NeoForge's captured death drops, added later, still count
from it. Items exported from a lattice level fly at vanilla's speed in the lattice's units x 2^(k_item - k) when they
are smaller (D247 carries, D408 storage) and are marked settled; so is a fishing catch (`ProjectileScale.catchVelocity`
is vanilla's law in the hook's units, D348). `Carry.onSpawn` no longer scales the velocity of a restamped drop itself
(it scaled relative to the old stamp, which was wrong for drops that already had a scale).

## Decisions

| # | Decision | Why |
|---|---|---|
| D434 | Breeding is per lattice, and the distances an animal measures while breeding count in its size (`BreedGoal`'s partner search 8 and mating distance 3, `AnimalMakeLove`'s approach 2, rounded, and mating distance 3; as melee reach, D404). An animal breeds at its loot lattice (D341: the lattice of its size when that is a lattice size, else 0). Animals of different lattices don't mate (`canMate`, every override). What is born while parents breed (vanilla's breeding, a fox's goal, a villagers' birth) is matter of their lattice: a body gets home tag and size as an exported one, an item (a sniffer's egg) the stamp. A spawn egg used on a mob makes its baby at the egg's lattice (the egg is its matter, D340). A frog lays its spawn in its frame. Conversions (curing, slime splits, tadpoles, mooshrooms) keep the lattice (vanilla's tags, Gulliver's size) | A baby of two 1/8 cows is 1/8: it is their kind at their size, and every scale then breeds exactly as vanilla in its own frame. For mixed parents, refusing is vanilla's own answer to partners that don't fit (`canMate` already refuses other species and untamed wolves): a normal and a 1/8 cow are 512 times apart in body, no rule has to pick one parent's scale, nothing is born at a size one parent doesn't have, and a stray 1/8 cow in a normal pen doesn't start making 1/8 calves ("the smaller" would). Gulliver gives every baby its configured spawn size (it inherits nothing, `SpawnSizes`), so Lilliput decides only for lattice sizes; sizes between lattices stay Gulliver's business. In world units two 1/8 cows 16 of their blocks apart found each other and mated across a 1/8 fence |
| D435 | A grazer of another size grazes in its frame (sheep, `EatBlockGoal`): it eats short grass and grass blocks of its own lattice; on coarser grass it is fed (wool regrows, a lamb grows) and the coarser block stays; a bigger grazer whose frame shows only finer grass (split cells) grazes the world's grass under it as vanilla does | A 1/8 sheep's bite is a 512th of a normal grass block: turning the whole block to dirt made bare squares in every pen. Not grazing on coarser grass would starve tiny sheep in the start-tiny world, whose grass is normal; a bite too small to show leaves the block as it is, as a giant's lawn under a tiny sheep would look. A 2x sheep on a normal lawn eats the normal block under it (more than a bite of its own lattice's grass is not available there) |
| D436 | A new item entity's speed is vanilla's x `min(2^k, dropper size)`: vanilla's in the smaller of the item's and the dropper's units. A drop without a body (a world block, a world container, a dispenser) counts as size 1; an export from lattice k flies at its lattice speed x 2^(k_item - k) when smaller. Fixed offsets vanilla gives from a body (a hand 0.3 below the eyes, a sheep's wool 1 up, a copper golem's flower 1.5 up) count in the body's units | A scaled item moves in its frame (D110, D111), so its spawn speed must be vanilla's in its units or it flies 2^-k times too fast (the owner's beef). The item's units cap a small item (a normal chest's 1/8 diamonds pop like diamonds, not like rockets); the dropper's units cap a big one: a 1/8 player tossing a normal item, which it may hold and which "works at ratio 1" (D310), throws it as it throws its own, not 8 times farther than it could. One rule where items enter the world covers every source; per-source fixes would miss modded ones |
| D437 | Villagers of a lattice look for the free bed of a birth in their frame (beds of their lattice within vanilla's 48 of their blocks); their child's home is that bed; the birth itself stays in the world | The bed is a point of interest of the lattice level (the POI bridge, D135–D138, already finds their homes and workplaces there). In the world 1/8 villagers found no bed, so a tiny village never grew |

## Paths checked, built or open

Breeding (item 1 of the task):

| Path | State |
|---|---|
| `Animal.spawnChildFromBreeding` / `getBreedOffspring` (cows, sheep, pigs, chickens, rabbits, bees, pandas, striders, hoglins, goats, axolotls, camels, armadillos, horses, llamas, wolves, cats...) | built (D434), station |
| `canMate`: Animal, horses (and the mule pair), llamas, camels, wolves; cats and sniffers call Animal's; parrots never mate | built (D434), stations for cows, horse/donkey, wolves |
| `BreedGoal` and `AnimalMakeLove` distances | built (D434), station (`BreedGoal`); `AnimalMakeLove` not station-checked |
| The breeding XP orb | checked, unchanged: XP orbs are size-1 world bodies (no scale; exported XP is awarded as normal orbs with the volume value, D72), 1–7 points as vanilla |
| Turtles' eggs | **open**: `TurtleLayEggGoal` (a `MoveToBlockGoal`) searches sand and lays in world units; a 1/8 turtle on normal sand lays a normal egg, on 1/8 sand it finds no sand (markers aren't sand). Needs the block-target goals framed (also rabbits' carrots, foxes' berries, cats on beds, striders' lava) |
| Frogs' spawn | built (D434, framed behaviour), station; tadpoles hatch in the lattice and are exported at its size (8.1) |
| Sniffer eggs | built (the egg item gets the parents' lattice), station; the egg block hatches in its lattice (8.1) |
| Chicken eggs, armadillo and turtle scutes, panda slimeballs, cat gifts | checked: gift loot tables through `spawnAtLocation`, stamped by D341 and popped by D436 (the cow station's path) |
| Villagers' children | built (D434, D437), stations (child; child in a 1/8 bed with that bed as home) |
| Axolotl, fox, cat, goat, frog variants | checked: chosen in `getBreedOffspring` from the parents or at random, independent of scale; the baby gets its lattice after that |
| Horses' children inherit stats | checked: `setOffspringAttributes` reads base attribute values; Gulliver's size works through modifiers and the baby is resized after (Gulliver then applies its size's modifiers) |
| Foxes (their own breeding goal) | built (D434), not station-checked |
| A spawn egg used on a mob | built (D434), station |
| Slimes splitting | checked (vanilla's conversion keeps the home tag, Gulliver the size; self-test sizes now too), station. Open: the children appear at vanilla's world offsets (0.5 up, +-size/4 sideways) |
| Zombie villager curing (and tadpoles growing, mooshrooms sheared) | checked (conversions), station for curing |
| Love mode (feeding) | **open**: food of any scale puts any animal in love (a 1/8 wheat crumb for a normal cow, a normal wheat for a 1/8 cow). Recommendation for a later round: an animal takes food of its own lattice or bigger (a crumb isn't a meal; bigger food is plenty); every `isFood`/`mobInteract` path and `TemptGoal` would need it |

Drops (item 2 of the task):

| Source | State |
|---|---|
| Mob loot and equipment (`spawnAtLocation`) | built (D436), station: 1/8 and 2x cows (rise and distance in their own blocks equal a normal cow's) |
| Block drops (`Block.popResource`) | checked: a lattice block's drop leaves through the export at vanilla's speed in its units (D293's hop), station; a world block's scaled drop (D247/D318 carries) built through the same rule |
| Experience orbs | checked, unchanged (size-1 world bodies, D72) |
| Containers spilling (`Containers.dropContents`) | built, station (a normal chest's 1/8 and normal items); container vehicles count from their size |
| A body's dropped item (Q) and death spill | built, station (`createItemStackToDrop` on 1/8 and normal bodies with 1/8 and normal items; players use the same method) |
| Shearing | built: sheep (station), copper golems' flower (not station-checked); snow golems, mooshrooms and bogged drop at body-relative heights already |
| Dispensers' and droppers' throw | checked: a world dispenser holds only normal items (D29); a lattice one's item leaves through the export at its lattice's speed (as the block-drop station) |
| Eggs and scutes laid | checked (gift loot through `spawnAtLocation`); the sniffer's egg has a station |
| Fishing loot | checked: the catch flies by vanilla's law in the hook's units (D348); marked settled so it isn't scaled twice (R6 projectile stations pass) |
| Thrown gifts and barter (`BehaviorUtils.throwItem`) | built, not station-checked |
| Armor stands' drops (D378), too-big items let go (D316), the Press's output | built (same rule) |

## Stations (self-test part 35, `GB/debug/SelfTestR12Life`, area origin 4096 + 2048 x 35)

The part starts at tick 21 (forcing its area then), after the other parts' early fixed-tick checks, and discards its
mobs at tick 33, right after their checks (see Verification).
Place phase: drops of six normal, six 1/8 and four 2x cows killed on a stone floor, followed for 60 ticks (start speed,
highest rise, where they come to rest, in their own blocks); a broken 1/8 dirt's drop; hand drops of 1/8 and normal
bodies with 1/8 and normal dirt; a sheared 1/8 sheep; a normal chest's spilled 1/8 and normal items; two 1/8 cows, two
normal cows; mixed cows, a 1/8 horse with a normal horse and a 1/8 donkey, tame 1/8 and normal wolves; two 1/8
sniffers; a 1/8 cow spawn egg on a normal cow; two 1/8 villagers' child; a 1/8 slime split; a cured 1/8 zombie villager;
a pregnant 1/8 frog beside 1/8 water; partner search of 1/8 cows 2 and 0.5 blocks apart and normal cows 2 apart; two
1/8 villagers' birth beside a 1/8 bed; grazing (vanilla's `EatBlockGoal`, started and ticked to its bite) of a sheared 1/8
sheep on a normal grass block, a sheared 1/8 sheep on a 1/8 grass block and a sheared normal sheep on a normal grass
block. Verify phase: the 1/8 calf is still of lattice -3 after the restart. The cows'
drops are followed by identity (only beef and leather that appeared at the kill; a merged drop counts for the rise,
not for the resting distance).

## Verification

Baseline = the stations on the unfixed code (commit c5b7278, 26.3 Fabric, place phase): the first run (without the bed
station) **22 failures, all in part 35** and nothing else; the second (with it, in a separate worktree) 23 in part 35
plus the two R7 comparator checks discussed below. With the fix (commit 376de9d; numbers from its first runs, the final
code's runs below agree):

| Station | Unfixed | Fixed |
|---|---|---|
| 1/8 cow's drops: start speed up, in own blocks a tick | 1.6 | 0.2 (vanilla 0.2) |
| 1/8 cow's drops: highest rise, own blocks (normal cow: 0.3842) | 20.92 (ratio 54.45) | 0.3842 (ratio 1.0000) |
| 1/8 cow's drops: mean distance to rest, own blocks (ratio to normal) | ratio 27.8 | ratio 0.89 |
| 2x cow's drops: start speed up / rise ratio / distance ratio | 0.1 / 0.205 / 0.234 | 0.2 / 1.0000 / 1.04 |
| Hand drop of a 1/8 body: below the eyes; forward speed | 0.300; 0.309 | 0.0375; 0.037 |
| 1/8 sheep's wool: spawn height above the sheep; up speed | 1.000; 0.205–0.218 | 0.125; 0.028–0.030 |
| Normal chest's 1/8 items: up speed | 0.168–0.241 | 0.011–0.027 |
| Two 1/8 cows' calf; spawn-egg calf; 1/8 villagers' child | home 0, size 1 | home -3, size 1/8 |
| Mixed cows, horses, wolves mate | yes | no (1/8 horse + 1/8 donkey: yes) |
| Two 1/8 sniffers' egg | normal, up 0.2 | 1/8, up 0.025 |
| 1/8 slime's children / cured 1/8 zombie villager (no Gulliver) | size 1 | size 1/8 |
| Pregnant 1/8 frog beside 1/8 water | air | 1/8 frogspawn |
| 1/8 cows 2 blocks apart find each other | yes | no (0.5 apart: yes; normal cows 2 apart: yes) |
| 1/8 villagers' birth beside a 1/8 bed | no child | 1/8 child, home = the 1/8 bed |
| 1/8 sheep grazing on a normal grass block (baseline on 7c9ee0f) | the block became dirt | grass stays, wool regrown |
| 1/8 sheep grazing on a 1/8 grass block | nothing eaten, still sheared | 1/8 dirt, wool regrown, the normal block under it unchanged |
| Normal sheep on a normal grass block (control) | dirt | dirt |

Check counts (both phases; today's baseline before this package: 1185 + 74, with Gulliver c288869 1227 + 74; part 35
adds 38 + 1).

Final code (eee8a32; the commit after it only changes docs), run in two lanes (this worktree and a second one):

| Run | Place | Verify | Failures |
|---|---|---|---|
| `scripts/selftest.sh 26.3 fabric` | 1223 | 75 | 0 |
| `scripts/selftest.sh 26.3 neoforge` | 1223 | 75 | 0 |
| `GB_SELFTEST_GULLIVER_JAR=.../gulliver-1.6.0+scaleframe-c288869+fabric-26.3.jar scripts/selftest.sh 26.3 fabric` | 1265 | 75 | 0 |
| `scripts/selftest.sh 1.21.11 fabric` | 1223 | 75 | 0 |
| `scripts/selftest.sh 1.21.10 neoforge` | 1223 | 75 | 0 |
| `scripts/quickcheck.sh` (build, JUnit, mixin checker, remapped-jar check) | OK on all ten targets | | |

The grazing package came last (the integrator's showcase finding): its baseline is 7c9ee0f (the stations without the
fix, 26.3 Fabric place: the two 1/8-sheep stations failed, nothing else); a first fix (bc44684) read the frame's view,
where a coarser block is a cover marker, so the 1/8 sheep on normal grass found nothing to eat; eee8a32 reads the
cover's owner.

Before the grazing package, e6926dc (docs on 46ef042) ran at machine load 60-95 on 14 cores: 26.3 Fabric 1219 + 75
and 26.3 NeoForge 1219 + 75 with zero failures; with Gulliver 1259 + 75 (twice), 1.21.11 Fabric 1216 + 75 and 1.21.10
NeoForge 1217 + 75 failing only R7's comparator load flake (below) and, on 1.21.11, the known flake "R6 entities: a
normal body's normal boat is vanilla's"; quickcheck OK on all ten targets (46ef042).

Earlier runs of the same fix (376de9d to 14536ec, part 35 then started at tick 1), at lower load: 26.3 Fabric 1219 +
75 (twice), 26.3 NeoForge 1219 + 75, with Gulliver 1261 + 75, 1.21.11 Fabric 1219 + 75, 1.21.10 NeoForge 1219 + 75,
quickcheck OK on all ten targets (376de9d), all with zero failures; other runs of those commits failed only on:

- **R7 redstone, "a normal comparator in subtract mode takes a 1/8 redstone block / 1/8 dust at its side as ..."**
  (two checks) fails on a loaded machine: the comparator still reads 0 at R7's tick 12, so R7's freshly forced chunks
  weren't ticking yet. It failed in runs at machine load 35-80 on 14 cores (other sessions' builds and self-tests) and
  passed at lower load, **also on main's own code** (697b431, without this package: `scripts/selftest.sh 26.3 fabric
  place` at load ~80, 1184 ok, these two failed) and on the station-only baseline. Not caused by this package; a load
  flake to add to the Gotchas. As a precaution part 35 now starts at tick 21, after the early fixed-tick checks.
- A first 1.21.10 NeoForge run: part 35's cleanup threw (discarding the already-split slime again makes 1.21.10's
  `Slime.remove` split it once more and add a null child); fixed in the station (707d1e8), rerun 1219 + 75, zero.
- One 26.3 NeoForge run: part 35 counted a merged 2x drop as "of another scale" (its stack was emptied by the merge)
  and R4T's spill check counted an oak sapling from leaves decaying nearby (R4 things' area, not part 35's); the
  station now takes a drop's scale when it appears and follows only the cows' beef and leather (14536ec).
- After the move to tick 21 the part's split 1/8 slimes (monsters with home -3) lived until tick 90 and P7's check
  "natural passes fill lattice -3 up to its own cap and stop" (which counts every world monster of lattice -3 and wants
  exactly the cap) saw 4 instead of 2; the part's mobs now go right after their checks (tick 33, e6926dc).

## Open

- Turtle eggs at scale (see the breeding table): the block-target goals need their frame.
- Love mode across scales (feeding with food of another scale), recommendation above.
- Other mobs that eat or change blocks act in world units (all goals of the `MoveToBlockGoal` family and a few
  others, not framed): rabbits raiding carrots (`RaidGardenGoal`: a 1/8 rabbit nibbles a normal carrot crop's age), foxes
  eating berries, a snow golem's snow trail (a 1/8 golem leaves normal snow layers), zombies breaking doors, endermen
  taking blocks, turtles' eggs (above). Grazing (D435) shows the pattern: check and act in the frame, change only blocks
  of the mob's lattice.
- A 1/8 slime's children appear at vanilla's world offsets.
- XP orbs from scaled sources stay normal-size world bodies (8.1's table says "XP orbs of size 2^k"; the export awards
  normal orbs with the volume value, D72); a scaled orb would need client drawing, its pickup and its pull in a frame.
- Not station-checked: foxes' breeding, `AnimalMakeLove`'s distances, copper golems' shear offset, `throwItem`'s gifts,
  a player's own Q (the station uses the same `createItemStackToDrop` on mob bodies), NeoForge's captured death drops
  are covered by the constructor hook (the cow station runs on both loaders).
- Not run on a client: the drop's hop as the client draws it (the client gets the velocity in the add packet and moves
  scaled items with D292's gravity, so it should match; the R5 hands-timing scenario stations cover block drops only).
