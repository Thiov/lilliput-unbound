# R13 life: feeding across scales, turtles' eggs, mobs that change blocks, slimes' children, a quieter self-test (D515–D519, self-test part 37)

Round 13, the open items of `R12-life.md`. Branch `r13-life`, based on 947694e (`integ-r13`: main, the 1.20.1 port, Forge
for 1.21.1–26.3). `GB/` = `src/common/java/gulliverblocks/`.

## What was wrong, the cause, the fix

| Finding | Cause | Fix |
|---|---|---|
| A 1/8 wheat crumb put a normal cow in love, grew a normal calf by a tenth, a 1/8 bone could tame a wolf, 1/8 beef healed a dog by 16 | `mobInteract` and `isFood` look at the item, never at its scale | D515: `GB/life/Feeding`; the call of `mobInteract` in `Mob.interact` (one place for every animal, run by client and server) answers "pass" for food smaller than the animal (`MixinMobFeedR13L`): nothing is eaten, no arm swings, and nothing else happens either (a crumb doesn't make a dog sit or mount a horse). Such food doesn't lure (`MixinTemptGoalR13L`, `MixinTemptingSensorR13L`) |
| A 1/8 turtle laid a normal egg on normal sand and found no 1/8 sand; a 2x turtle the same | `TurtleLayEggGoal` searches and lays in world units | D516: the goal runs in the turtle's frame (D517); `TurtleEggBlock.isSand` reads the real block behind a marker (`MixinTurtleEggSandR13L`, as D350), so 1/8 eggs lie and hatch on normal sand |
| A 1/8 turtle "was home" up to 7 world blocks (56 of its own) from its home, and vanilla's steps towards home are up to 16 world blocks long | `TurtleGoHomeGoal`'s distances are world blocks | D516: 7, 9, 16 and 64 count in its size (`MixinTurtleGoHomeR13L`, `MixinTurtleLayEggR13L`); a small turtle walks straight for its last 16 world blocks and then stays |
| A turtle hatched from 1/8 eggs had its home at x = -7,749,613 | the egg block names its own position, a block of the lattice level | D516: the export turns it into the world's (`GB/life/Turtles.exported`) |
| A 1/8 rabbit nibbled a normal carrot crop, a 1/8 fox emptied a normal berry bush, a 1/8 zombie broke a normal door, a 1/8 enderman carried off a normal block (a 1/8 block in its hands after that), a 1/8 silverfish infested a normal stone; none of them used blocks of its own scale | their goals run in world units | D517: one hook, `MixinWrappedGoalR13L`: every goal about blocks runs in its mob's frame from check to end (`GB/life/BlockGoals`) |
| A 1/8 snow golem left normal snow layers | its trail is in `aiStep`, in world units | D517: the trail in its frame (`MixinSnowGolemTrailR13L`) |
| A 1/8 slime's children appeared 4 of its blocks above it | vanilla's fixed half block (before 1.20.5 also a quarter block per size step aside) | D518: `GB/life/CubeSplit`, where entities enter the world while a slime or magma cube splits |
| P5 failed once on 26.3 Forge: an exported entity at the right place, but not found by its id | see "The self-test's clock" | D519 |

## Decisions

| # | Decision | Why |
|---|---|---|
| D515 | An animal takes food of its own size or bigger; smaller food is no food to it: nothing happens, nothing is used up (love, growing, taming, healing; also parrots, dolphins, tadpoles, the golden apple of a zombie villager, a mooshroom's flower). "Smaller" = the item's 2^k is below the animal's size and k below the lattice of that size; an animal of a size between lattices (Gulliver's) counts as lattice 0, as its loot does (D341) | The owner's request and the recommendation of `R12-life.md`: a crumb isn't a meal, bigger food is plenty. Both sides know the animal's size and the item's scale, so the client can predict the refusal. A Gulliver animal of size 1.1 or 3, whose produce is normal, goes on eating normal food |
| D516 | Turtles lay eggs of their own lattice, on sand of it or on coarser sand; home distances count in their size. A bigger turtle lays only on cells of its lattice (its egg is its matter), never a normal egg | As D434/D435: their kind at their size, in vanilla's own distances. Normal beaches are where a start-tiny world's turtles live, so coarser sand must do |
| D517 | Goals about blocks run in the mob's frame: `MoveToBlockGoal` and every subclass (modded ones, too), the door goals (breaking and opening), an enderman's two, a silverfish's two; a snow golem's trail. They see blocks of their lattice; a block of another scale is a marker there and is left alone, only the ground is read through markers (a 1/8 crop's normal farmland, a turtle's sand). Two cases look in the world when the frame has nothing: a bigger mob, as D435's bigger grazers (its frame shows normal blocks as split cells), except endermen, silverfish and turtles, which would turn one scale's matter into another's; and goals that only go to a block (cats' beds and chests, striders' lava, turtles' water), which change nothing. A drowned's way to the beach stays in world units (it compares its height with the sea level). What a fox takes into its mouth is stamped with its bush's lattice. A goal whose mob changes size ends | One rule in one place instead of a fix per animal: the goal selector is the one caller of all of them, and inside a frame vanilla's code, its distances and its path search are right as they are (D136). A path asked for by such a goal ends in the named cell, not "within one block" of it (the frame's path follower aims at cell centres and would stop out of vanilla's reach of 1) |
| D518 | A splitting slime's children appear at vanilla's offsets in the slime's units | As D436's fixed offsets |
| D519 | The self-test's place phase starts when the world is quiet: the parts' areas are forced first (`GB/debug/SelfTestWarmUp`), place tick 0 comes once all of them tick their entities and no block or fluid tick in them is overdue; not ready after 1200 ticks is a failure. P5 waits, besides, for its own chunks (a failure after 200 ticks) | D460's cause (worldgen's tick backlog, chunks that don't tick yet) hit every station with a fixed wait; waiting once for the condition all of them assume changes no station and no claim |

## The self-test's clock (item 5)

- **P5's lookup.** An entity added to a level is found by id or box only when its section is visible, which is set when
  the chunk's promotion (`ChunkHolder.scheduleFullChunkPromotion`) arrives: a main-thread task that waits for the
  entity-ticking future of the whole neighbourhood, and each higher promotion cancels the lower one still pending. The
  call that forces a chunk and returns it says nothing about that. P5 forced its chunks and looked its exports up in the
  same tick; whether the promotion had arrived depended on what else the main thread had run in between. Read from the
  26.3 sources and fitting the failure (position right, only the lookup empty); the failure itself was not reproduced.
  The warm-up's log line says how long it takes: see the table.
- **The other stations.** With the warm-up no station meets the backlog any more; D460's own waits (parts 26 and 34)
  stay and find nothing to wait for.

## Stations (self-test part 37, `GB/debug/SelfTestR13Life`, area origin 4096 + 2048 x 37)

Driven and checked within one tick (26), the mobs gone at its end; two walking turtles after that. `*` = the case that
must not work, `v` = vanilla's control.

- **Feeding** (a player's click): wheat of 1/8*, normal and 2x for a normal cow; 1/8, 1/4 and normal for a 1/8 cow;
  normal* and 2x for a 2x cow; a calf and a 1/8 calf; a wolf's bone; a hurt dog's beef; a zombie villager's apple. Each
  refusal must answer PASS and leave the stack.
- **Turtles**: 1/8 on 1/8 sand, on normal sand, on stone*, 20 of its blocks from sand*; normal v; 2x on 2x sand; a
  hatched turtle's home; one with its own AI walks to a normal beach and lays there; one walks home. Verify phase: the
  1/8 eggs are still there.
- **Mobs**: rabbit (normal crop*, 1/8 crop on normal farmland, v, a 2x one at a normal crop), fox (normal bush*, 1/8 bush and its mouth, 1/8 glow
  berries, v), snow golem (1/8, v), zombie (normal door*, 1/8 door, v), enderman (normal dirt*, takes 1/8, places 1/8, v),
  silverfish (normal stone*, 1/8 stone, v).
- **Slimes**: the children's offsets of a normal (v) and a 1/8 slime of size 4.

## Verification

Baseline = the same stations with the fixes switched off (26.3 Fabric, place phase, not committed): **27 failures, all in
part 37**: 6 for feeding, 7 for turtles, 13 for the mobs, 1 for slimes; vanilla's controls passed.

| Station | Unfixed | Fixed |
|---|---|---|
| 1/8 wheat for a normal cow; normal wheat for a 2x cow | in love, used up | nothing, stack whole |
| 1/8 wheat for a normal calf | age -24000 → -21600 | unchanged |
| 1/8 beef for a hurt normal dog | health 2 → 18 | 2 |
| 1/8 turtle on 1/8 sand / on normal sand | no egg / a normal egg | 1/8 eggs / 1/8 eggs |
| 1/8 turtle 11.8 of its blocks from home, after 200 ticks | 11.8 | under 9.6 |
| 1/8 rabbit at a normal crop / a 1/8 crop | age 6 / 7 | 7 / 6 |
| 1/8 fox at a normal bush / a 1/8 bush | age 1 / 3, empty mouth | 3 / 1, a 1/8 berry in its mouth |
| 1/8 snow golem | normal snow | 1/8 snow |
| 1/8 zombie at a normal door / a 1/8 door | broken / whole | whole / broken |
| 1/8 enderman among normal / 1/8 dirt | carries dirt / nothing | nothing / a 1/8 dirt |
| 1/8 silverfish on normal / beside 1/8 stone | infests the normal stone | infests a 1/8 stone |
| 1/8 slime's children above it | 4.0 of its blocks | 0.5 |

The old count is 1332 + 80; part 37 adds 44 + 1. Every run: both phases, zero failures.

| Run (`scripts/selftest.sh`) | Place | Verify | Areas tick entities / quiet after |
|---|---|---|---|
| 26.3 Fabric, three in a row | 1376, 1376, 1376 | 81, 81, 81 | 4, 4, 3 / 12 ticks |
| 26.3 Fabric, NeoForge, Forge | 1376 each | 81 each | 4 / 12 |
| 26.3 Fabric with Gulliver 1.7.1 | 1418 | 81 | 5 / 12 |
| 26.2 NeoForge | 1376 | 81 | 5 / 12 |
| 1.21.1 Fabric / NeoForge | 1376 / 1376 | 81 / 81 | 23 / 25 and 21 / 22 |
| 1.20.1 Forge | 1376 | 81 | 25 / 27 |
| 26.1.2 NeoForge, 1.21.11 Fabric, 1.21.10 NeoForge | 1376 each | 81 each | 5 / 11, 4 / 12, 4 / 12 |

`scripts/quickcheck.sh` (build, JUnit, mixin checker, renamed-jar check): OK on all 21 targets. Only compiled and
checked there, not run: 26.2 Fabric and Forge, 26.1.2 Fabric and Forge, 1.21.11 NeoForge and Forge, 1.21.10 Fabric and
Forge, 1.21.1 Forge, 1.20.1 Fabric and NeoForge.

The three in a row ran before the feeding stations counted pieces exactly and before a turtle's home was read from its
field (below); the second row is the final code. 26.2 NeoForge, 1.21.1 and 1.20.1 ran before the latter only (on 26.2 the
home came from the getter, on 1.21.1 and 1.20.1 it still does).

Two things only a run found: 26.1.2 NeoForge didn't start at first (`TurtleInvokerR13L` asked for `Turtle.getHomePos`,
which 26.1.2, 1.21.11 and 1.21.10 don't have; the static mixin check passed, as it looked at `@Accessor` fields but not at
`@Invoker` methods: it does now, and names that mistake), and NeoForge's double use of a dog's meat (below).

## Found in NeoForge, not ours

NeoForge 26.1.2, 26.2 and 26.3 use up two pieces when a tamed animal that heals through `TamableAnimal.feed` (a hurt dog)
is fed one: their patched `feed` calls `usePlayerItem` twice, the second time next to the `EAT` game event the patch adds (read in the patched sources of 26.1.2.112, 26.2.0.88 and 26.3.0.97, seen in the self-test). NeoForge 1.21.1, 1.21.10 and
1.21.11 have no `feed`, Fabric and Forge use one. Lilliput leaves it alone. The feeding stations count pieces exactly
(a stack of eight: one used, none on a refusal); only the dog's meat on NeoForge 26.1+ must be exactly two, so the
station fails, and says so, once NeoForge fixes it.

## Open

- Other block changes by mobs, still in world units: a bee growing the crop under it (`BeeGrowCropGoal`), a ravager's
  trampled leaves and crops, a wither's and an ender dragon's destruction, the rose of a mob killed by a wither.
- Not station-checked: luring (`TemptGoal`, the brains' sensor), trampled turtle eggs (zombies' `RemoveBlockGoal`), cats',
  striders' and turtles' ways to beds, lava and water, opening doors, a hurt
  silverfish waking others, magma cubes.
- Villagers share and eat food of any scale (they aren't animals fed by hand; D375's holding law decides what they pick up).
- An iron golem takes a 1/8 ingot's repair (not food).
- A hungry player who holds a refused crumb on an animal starts eating it itself, as vanilla does with any food the animal
  doesn't want.
- Not run: a client (with Gulliver or without) (the refusal's prediction uses the same method on both sides), the wider lattice ranges
  (parts 6 and 9 are outside the warm-up and force their own areas as before).
- P5's failure on 26.3 Forge was explained from the code, not reproduced.
