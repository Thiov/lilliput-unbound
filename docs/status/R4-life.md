# R4 life: the villager flake and P7 rest 2 — status

Branch `worktree-agent-ae30bb433c78f5b63` (from main 078ce65), 2026-12-08, one
short session with a hard stop. Server side, Minecraft 26.3, Fabric and
NeoForge. Decisions D190–D199, self-test part index 10 (`SelfTestP7Rest2`).

Built and verified: the villager night check no longer depends on a fixed
tick; despawn distances per lattice; farmers (sensor, harvest, sowing) and
farmland trampling at lattice scale; cats of lattice villages. Decided and
recorded, not built: bees, raids, sieges, POIs across tile seams, the
player-bound spawners (see the decisions table and "Open items").

## 1. The flaky P7 villager checks (night / morning / golem)

**What the three checks have in common.** The morning check needs
`LAST_WOKEN` and the golem check needs `LAST_SLEPT` (vanilla's
`golemSpawnConditionsMet`): both exist only if the villager really slept. So
one late sleep fails all three at once, which is the pattern reported in
round 3 (2 of 7 runs).

**Measured.** `SelfTestP7` now logs one line per run
(`selftest note P7 night: ...`) with the place ticks of four events. All runs
here were under load from the other agents' self-tests (load average 12–16):

| run | chunk entity-ticking | bed claimed | asleep |
|---|---|---|---|
| fabric place, before the fix | 11 | 24 | 52 |
| fabric place, before the fix | 11 | 17 | 89 |
| fabric place, before the fix | 11 | 16 | 84 |
| fabric, after | 11 | 23 | 51 |
| neoforge, after | 11 | 26 | 54 |
| fabric, after | 11 | 23 | 38 |

The villager is spawned at place tick 10 and the old check ran at the fixed
tick 200. Chunk loading is not the cause (my first guess: entity ticking
starts late under load; it starts at tick 11 in every run). The bed is always
claimed within 16 ticks. What varies is the time from the claim to the sleep:
15 to 72 ticks in six runs, so the total was 38 to 89 of the 190 ticks
allowed.

**Cause.** The chain "claim, walk, lie down" has random waits that are not
bounded by 190 ticks: `AcquirePoi` starts at a random tick and re-runs every
20–40 ticks, a failed path attempt to the bed blocks that bed for 40–80 ticks
(`JitteredLinearRetry`, growing with each failure), and until the home is
claimed the rest package's `RunOne` strolls the villager away
(`InsideBrownianWalk`, `GoToClosestVillage`); `SleepInBed` also refuses to
restart for 40 ticks after a stop. The villager's random source is unseeded,
so every run draws differently. A fixed check at tick 200 is therefore a
bet on the distribution's tail. **Not reproduced:** no run here reached 190
ticks (the longest was 89), so the tail itself is inferred from the code and
from the round 3 failure pattern, not observed. Server load changes wall
time per tick but not the tick counts; I found nothing in the chain that
reads wall time.

**Fix (test, D190).** The night is event-driven: it ends when the villager
has slept for 5 ticks and holds its meeting point, at the latest at place
tick 330 (was: always 200). The morning checks (get up, spawning, caps,
golem) follow 30 ticks later instead of at the fixed tick 230. In a typical
run the day now starts around tick 60–100, so the job check at tick 440 has
more day than before (about 340 ticks instead of 210); in a slow run the
night can be 130 ticks longer than before. No mod code changed for this.

If the checks fail again, the note line says which step was late (-1 = never
happened).

## 2. P7 rest 2: built

Code (`src/common/java/gulliverblocks`):

- `life/LatticeLife` (new) + `mixin/MixinMobR4Life` — **despawn distances per
  lattice** (D191). In `Mob.checkDespawn` the squared distance to the nearest
  player is divided by 4^k for a mob whose home is lattice k (`Exporter.home`,
  the tag every exported mob carries). Vanilla's 128 (gone at once) and 32
  (may vanish when idle; nearer resets the idle timer) are then 16 and 4
  world blocks at 1/8, 256 and 64 at 2x. `LatticeSpawner.allowed` uses the
  same scale for its "don't spawn only to vanish" limit (it was the world
  distance, which stopped 8x lattices from spawning anything).
- `life/FrameBehaviors` + `mixin/MixinSensorR4Life` — **farmers** (D192).
  `SecondaryPoiSensor` runs in the villager's frame, so a farmer's
  `SECONDARY_JOB_SITE` list holds the farmland of its lattice as positions of
  the lattice level; `HarvestFarmland` and `UseBonemeal` (class behaviours)
  and `StrollToPoiList` (declarative) run in the frame like `WorkAtPoi` does.
  Vanilla's code then breaks the ripe crop in the lattice level (the drops
  are exported to the world as any lattice drop) and sows on the lattice's
  farmland, with its reach of one block counted in frame blocks.
- **Farmland trampling** (D193) needed no code: a framed body's movement
  already runs in its frame, so `FarmlandBlock.fallOn` is called in the
  lattice level with the frame fall distance and the frame bounding box.
  Covered by the self-test now.
- `LatticeLife.cat` / `tickWorld` — **cats of lattice villages** (D194, D195).
  Vanilla's `CatSpawner` rule per lattice, every 1200 ticks around a random
  player of the world: a column 8–31 lattice blocks from the player on each
  axis, on top of the lattice's own blocks there, near a village of the
  lattice (`isCloseToVillage` of the lattice level) with more than four
  claimed beds within 48 lattice blocks and fewer than five cats of that
  lattice around (counted in the world by home tag). Called from
  `LatticeSpawner.tick`, so it has the same switches (config
  `latticeSpawning`, frames installed or self-test, players present).
- `debug/SelfTestP7Rest2` (area index 10), registered in `SelfTestPart.ALL`.
- `debug/SelfTestP7`: the event-driven night (section 1).

## Decisions

| # | Decision | Reason |
|---|---|---|
| D190 | The P7 self-test's night ends when the villager has slept 5 ticks and has its meeting point, at the latest at place tick 330; the morning checks run 30 ticks after | the claim-walk-sleep chain has unseeded random waits (AcquirePoi schedule and retry delays, strolls) with no bound near 190 ticks; a fixed tick fails in the tail. Event-driven also leaves more day for the job check |
| D191 | A mob whose home is lattice k despawns by vanilla's distances in lattice blocks (world distance / 2^k); the spawner's own "would vanish at once" limit uses the same scale. Mobs without a home tag keep world distances whatever their size | the counterpart of D130: a mob spawned 24–128 lattice blocks from a player must not be judged by 128 world blocks (a 1/8 mob would stay until its player is 128 blocks away, 8x its spawn range; a 2x mob spawned at 200 world blocks would vanish in the same tick). Home, not body size: the home tag is what says "this mob belongs to that lattice" and is saved; a Gulliver-resized world mob is Gulliver's to judge (7.6). Supersedes D130's "in addition nothing is spawned farther than the category's despawn distance in world blocks" |
| D192 | A farmer's farmland sensor and its harvest, bone meal and field stroll behaviours run in its frame (the POI bridge's rule, D135) | they are about blocks: the farmland of a 1/8 farmer is 1/8 farmland, which a world position cannot name; in the frame vanilla's scan (4 blocks), reach (1 block) and block changes are right as they are |
| D193 | Farmland is trampled by a body of its own lattice by vanilla's rule (fall distance and body volume in frame units); bodies of another scale don't trample it | the fall is handled where the body moves: a framed body lands on the lattice's farmland block, a body of another scale lands on the cover or split marker, which has no trample rule. For a smaller body this equals vanilla's size threshold (a normal zombie is 0.09 block volumes at 2x, under 0.512); a much larger body flattening fine farmland would be an effect across scales, which belongs with the other cross-scale effects (explosions, D75), not here |
| D194 | Of vanilla's custom spawners, the one bound to a place runs per lattice (cats: a lattice village with claimed beds); the ones bound to a player stay the world's and are not run per lattice: phantoms (above a player who hasn't slept), pillager patrols (24–48 blocks around a random player, on the world's surface), the wandering trader (at the player or a meeting point near it) | a lattice is content at a place; phantoms, patrols and the trader come to a player, whose scale is Gulliver's business, and the world already sends them. Running them once per lattice would multiply them by the number of lattices around a player |
| D195 | A lattice cat spawns on top of the lattice's own blocks in the chosen column, not at the player's y | vanilla takes the player's y because player and village share a scale; a player's y names one row out of 2^-k for a fine lattice, so a 1/8 village would practically never get a cat. D131's rule (a lattice grows mobs on its own blocks) gives the row |
| D196 | Zombie sieges per lattice are not built this round | same class as cats (bound to a village, D194) and the same recipe would work (vanilla's `VillageSiege` state per lattice level, the player test answered by the world, spawn spots on the lattice's own blocks), but it needs a dark lattice surface at night to test and there was no time left to verify it; nothing unverified is merged |
| D197 | Raids at a lattice village are out of scope for the lattice as it stands | a vanilla `Raid` lives in one `ServerLevel` and assumes its players, raiders and village share that level: the boss bar and heroes come from `level.getPlayers`, raiders find their raid through `level.getRaidAt(blockPosition())` and are saved by raid id in that level, and their goals walk to the raid centre as a world position. Lattice levels hold no players and no entities (D46, D78). A raid at a 1/8 village needs its own design: the raid kept in the world with a mapped centre, the village tests answered by the lattice, raiders exported at lattice size with framed raid goals |
| D198 | Bees are not bridged this round | a bee's hive and flower logic is ten goal classes inside `Bee` plus methods called from `aiStep` (`isHiveValid`, which forgets the hive every 20 ticks when the world has no hive at that position), raw `moveControl.setWantedPosition` targets, flying navigation and entering the hive (the bee is discarded inside the block entity's call). Each needs its own frame handling and a flying test over hundreds of ticks; that does not fit this session. What already works by export: a bee released by a hive of lattice k appears in the world at the lattice's size (not covered by a test) |
| D199 | POIs across a tile seam are not built this round; a framed mob keeps using only the POI manager of the tile it stands in | read from the code, not tested: band copies of a neighbour tile's beds are written with `setBlock`, so they are POIs of this tile's manager too and a villager can find and claim the copy, but the claim is not shared with the owning tile (two villagers on the two sides can claim the same bed) and the memory names the first tile's dimension, so vanilla's dimension checks stop the villager using it once it has crossed. The fix needs claim forwarding between a POI and its band copies and re-basing a mob's position memories when its frame's tile changes. The seam is at world x/z = ±2,097,152·n at 1/8 (4.2 M at 1/4, 8.4 M at 1/2), so the gap is real but far out. POIs next to or across a coarser cell are not a seam: one tile's POI manager holds them, and paths already cross covers (P7's room and village) |

## How verified

`scripts/quickcheck.sh` and the server self-test on both loaders. Baseline on
this branch before any change: fabric 800 + 58, zero failures. This branch
adds 12 checks to phase `place` and 1 to `verify`: **812 + 59**.

RUNS_TABLE

New checks (`P7 rest 2`), all in lattice −3 unless said:

| check | result |
|---|---|
| a field (3 farmland, ripe wheat on one, young on two), two lone farmland blocks, a 12 x 10 stone floor with five beds built with the octree; valid tree | 138 of 138 |
| a mob with home −3: `checkDespawn` 20 world blocks (160 lattice blocks) from the stand-in player / 10 world blocks (80) | gone / kept |
| a mob with home 1: 300 world blocks (150 lattice blocks) / 200 (100) | gone / kept |
| a mob of the world: 130 blocks / 20 | gone / kept |
| a 1/8 farmer's `SecondaryPoiSensor`: three sites, all positions of the lattice level, the field's farmland among them | yes |
| `HarvestFarmland` (started by the test, as P7 does with `WorkAtPoi`) on the farmer standing in the ripe wheat: the crop is gone, drops are in the world beside it | air, 2 drops |
| ... next tick it sows: wheat age 0 on the 1/8 farmland, one of its four seeds used | yes, 3 left |
| five claimed 1/8 beds: no cat while unclaimed, then one 1/8 cat per attempt up to five (8 attempts), in the world with home −3 on the village floor | 0, then 5 |
| no cat in a column without blocks of the lattice | none |
| a 1/8 zombie dropped 2.5 of its blocks onto 1/8 farmland | dirt, 9 ticks after the drop |
| a 1/8 chicken dropped the same way | still farmland |
| (verify, after the restart) the sown wheat stands on its farmland, the trampled block is dirt | yes |

Test notes: the despawn checks call `Mob.checkDespawn` on zombies that are
never added to the world, against the stand-in player of
`LatticeSpawner.TEST_PLAYERS` (the self-test server has no players; the
mixin falls back to the stand-ins only when vanilla finds no player). The
cat checks claim the beds with `PoiManager.take` instead of five villagers
and call `LatticeLife.cat` for a chosen column; the 1200-tick timer and the
random column around a player (`LatticeLife.tickWorld`) are not exercised.
No mutation check was run this session.

## Shared files touched

- `debug/SelfTestPart.java`: one line added to `ALL` (the new part, last in
  the list; it does not depend on list order).
- `debug/SelfTestP7.java`: the night's end and the morning checks are no
  longer at fixed ticks 200 / 230; the server's clock goes back to day when
  P7's villager sleeps (typically place tick 45–100, at the latest 330).
  **Other parts that rely on "night until tick 200" must not**; none on main
  does.
- `life/LatticeSpawner.java`: `own` is package-private, `tick` also calls
  `LatticeLife.tickWorld`, the despawn limit in `allowed` is in lattice
  blocks.

## Open items

- **Flake:** the >190-tick night was never reproduced here (see section 1);
  if a run still fails the three checks at the tick-330 limit, the note line
  shows which step hung, and the cause is then a real stall, not the tail.
- **Not built** (decisions above): zombie sieges per lattice (D196), raids
  (D197), bees (D198), POIs across tile seams (D199), per-lattice phantoms /
  patrols / traders (D194, by decision).
- **Not tested:** the cat timer and column choice with a real player;
  `UseBonemeal` and `StrollToPoiList` in the frame (wired, same hooks as the
  tested behaviours); a farmer's whole day driven by its own brain (the test
  starts `HarvestFarmland` itself); crops whose cell lies in an unsplit world
  cell above the farmland (the write goes through the guard's escalation,
  P5); despawning of real spawned mobs over time with a real player; coarse
  lattices for everything but the despawn arithmetic.
- **Still in world units** from the P7 rest list: baby villagers' beds
  (`NearestBedSensor`, `JumpOnBed`), `YieldJobSite` / `PoiCompetitorScan`,
  `SocializeAtBell`, raid hiding (`LocateHidingPlace`), breeding
  (`VillagerMakeLove` takes a bed from the world's POI manager), swamp hut
  cats (the structure is the world's).
- Despawning by home means a mob that was exported from a lattice and later
  resized by Gulliver still counts in its home's blocks.
