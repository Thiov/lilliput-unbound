# R12 boats: ride only your size or bigger, scaled boats you can walk up to and stand on (D438–D441, self-test part 36)

Round 12, play-test 8's boat findings (`PLAYTEST-8.md`). Branch `worktree-agent-ad5f743ac8d5f6f4b`, based on main
697b431. `GB/` = `src/common/java/gulliverblocks/`.

## What was wrong, and why

1. **Boats by size (owner rule).** Nothing compared a rider with its vehicle: a normal player boarded a 1/8 boat, a 1/8
   minecart, a 1/8 pig; a 2x (Gulliver) player boarded a normal boat (Gulliver itself refuses only riders more than twice
   their vehicle, and counts every boat and cart as size 1). Boats took aboard any mob that fit their *width*, so a 1/2
   boat took a normal zombie and a normal boat a 2x one; a minecart takes any mob in its way. Clicking a 1/8 chest boat
   seated a normal player instead of opening its chest.
2. **A 1/8 minecart never picked anything up.** `MixinMinecartBehaviorFrame` (P3) ran the whole pickup outside the
   cart's frame, so its zone (0.2) and the speed it needs (0.1 a tick) were world units: eight times its top speed.
3. **"You can't get close to a scaled boat, its push box is bigger than it looks."** A boat pushes the bodies within 0.2
   blocks of its box. The server's scaled boat ticks in its frame (0.2 of its blocks), but the client frames a boat only
   while its own player steers it (D380): an unsteered 1/8 boat pushed the local player from 0.2 *world* blocks off,
   more than its own width (1.375/8). On top of that the push is `Entity.push`'s 0.05 world blocks a tick and Gulliver's
   size rule for pushes reads Gulliver's sizes, where every boat is size 1: a 1/8 boat shoved a 1/8 player about three
   times as hard as an equal body would, couldn't be moved by it, and a 1/8 player beside a *normal* boat was thrown out
   of reach before it could click it.
4. **"Jumping onto a scaled boat jitters and gets stuck on it."** Three causes, each reproduced:
   - the tracker sends an entity's position only when it moved 0.0028 world blocks (else every 60 ticks): a 1/8 boat
     coming to rest on 1/8 water reached the client seconds late in one step (a 1/8 body standing on it hopped);
   - the moves it does send are quantized (1/4096 block): a 2x boat aground in normal water was drawn 0.0001 lower than
     the server had it, a player landing on that top stood inside the server's box, the server sent it back up, it fell
     again: **20 corrections in 40 ticks**, the camera bouncing (the owner's jitter);
   - a boat's box that rises by even a millionth of a block into a body standing on it is ignored by vanilla's collision:
     the body falls through it (with exact positions, a 1/8 boat still settling on 1/8 water dropped a 1/8 player into
     the pond).

## What's built

- **The size rule** (D438, D439; `GB/frame/Riding`, `mixin/MixinEntityRidingR12B`, `MixinBoatRidingR12B`,
  `MixinMinecartRidingR12B`, `MixinBoatFrame`): `Riding.fits(rider, vehicle)`: rider size ≤ 2^½ × vehicle size, sizes by
  `Bodies.size` (a boat's or cart's is its home lattice's, a living mount's its body size). Every non-forced
  `Entity.startRiding` asks (players on boats, rafts, chest boats, carts, horses, pigs, striders, camels, happy ghasts...;
  boats and carts picking up mobs; mobs mounting mobs). A click on a boat or cart too small for you is refused on both
  sides (the boarding branch sees it as a sneak-click: nothing, or a chest boat's chest, `AbstractBoat.canAddPassenger`
  answers no), so the client never shows you seated. A boat treats a mob too big for it as one too wide for it (pushes
  it); a cart pushes it as it pushes a player or a golem. Forced rides (`/ride`, rides loaded with their chunk, the
  client seating what the server sent, exports) are left alone; a rider that outgrows its vehicle is put off on the
  server unless its ride was forced.
- **Carts touch bodies in their frame** (D441, `MixinMinecartBehaviorFrame`): the pickup zone and the pickup speed are
  the frame's; only `startRiding` and `push` run outside it, as for boats (D112).
- **A boat's contact at the smaller body's scale** (D440, `MixinBoatRidingR12B`, `Riding.pushAtScale`, `contactUnit`):
  the client's unsteered scaled boat widens its box by 0.2 of *its* blocks for the push/pickup query, as the server's
  framed boat does; a boat and a body of other sizes push each other only within 0.2 of the smaller size's blocks of the
  box, with vanilla's falloff and 0.05 of those blocks a tick, each side's share by Gulliver's push rule on Lilliput's
  sizes (vanilla's equal shares without Gulliver). Two bodies of size 1 keep vanilla's (and Gulliver's) own push.
- **Exact platforms** (D440, `MixinBoatRidingR12B`, `mixin/MixinServerEntityPrecisionR12B`, `mixin/MixinEntityStandR12B`,
  `Riding.standOnBoats`): a scaled boat asks for exact position packets (`setRequiresPrecisePosition`, as vanilla's happy
  ghast does while it stands still); other things of a finer lattice are sent at vanilla's move threshold in their own
  blocks; a body whose feet are inside a scaled boat's top by at most a thousandth of its size stands on that top (the
  boat's box counts with its top at the body's feet), on both sides.

## Decisions

| # | Decision | Why |
|---|---|---|
| D438 | **A body rides only a vehicle of its own size or bigger** (owner, play-test 8): a non-forced ride needs rider size ≤ 2^½ × vehicle size, sizes by `Bodies.size` (a boat's or cart's is its home lattice's, a living mount's its body size). It applies to every non-forced `startRiding`: players boarding boats, rafts, chest boats, carts and living mounts; boats and carts picking up mobs (a mob led to a boat on a lead is the boat's pickup); mobs mounting mobs. A click on a boat or cart too small for you does what a click on a full one does, on both sides (a chest boat opens its chest), so the client never shows a boarding the server refuses; a mob a boat or cart may not take is pushed like one too wide for it | "Own size" is the body's own lattice, the window armor fits in (D313): sizes are continuous, boats come in lattice sizes, and a strict ratio of 1 would leave a size-1.2 Gulliver body no boat to use. Vanilla's width check stays (a normal spider still doesn't fit a normal boat). Gulliver's own riding rules apply on top (they are looser: a rider up to twice its vehicle) |
| D439 | Forced rides are the operator's: `/ride`, rides loaded with their chunk, the client seating a passenger the server sent, things exported with their riders. A rider that outgrows its vehicle (Gulliver's growth, the wand) is put off on the server unless its ride was forced | vanilla's `force` means "ignore the vehicle's rules"; Gulliver's TinyMounts exempts forced rides and puts outgrown riders off the same way; without it a grown player sat on in a toy boat |
| D440 | **A boat touches a body of another size at the smaller one's scale**: the client's unsteered scaled boat queries its push/pickup zone in its own blocks, as the server's framed boat does; a body is pushed only within 0.2 of the smaller size's blocks of the box, by 0.05 of those blocks a tick with vanilla's falloff, each side's share by Gulliver's push rule on Lilliput's sizes. A scaled boat is an exact platform: its position reaches clients exactly (as vanilla's still happy ghast), smaller scaled things at vanilla's move threshold in their own blocks, and a body whose feet are inside its top by at most a thousandth of the body's size stands on that top | play-test 8: a 1/8 boat pushed players from 0.2 world blocks off (more than its width); Gulliver counted it as size 1 (a tiny was thrown three times as hard and could not move it); a tiny was pushed out of reach of a normal boat. Standing: quantized and thresholded positions put a scaled boat's box up to 0.0028 blocks off on the client (a correction loop when landing on it, 20 corrections in 40 ticks), and an exact box that rises by a hair drops a body standing on it (vanilla ignores boxes it is inside) |
| D441 | A minecart's pickup zone and the speed it needs to pick a body up are measured in its frame; only the pickup and the push run outside it, as a boat's do | run wholly outside its frame (P3), a 1/8 cart needed eight times its top speed: it never picked anything up |

## Stations

Self-test part 36 (`GB/debug/SelfTestR12Boats`, area origin 4096 + 2048 × 36), 37 place checks + 1 verify check:
players of test size 1, 1/8 and 2 clicking boats of 1/8, 1/2, 1 and 2 (board or stay out, the click's result), a 1/8
chest boat (its chest opens), 1/8 and normal minecarts; a living mount by its body size (1/8 pig, normal pig, 3/4 pig);
a forced ride and `/ride` (kept 20 ticks, and after the restart); a 1/8 zombie that grows in its 1/8 boat is put off;
seven boat pickups (1/2 boat and normal zombie, normal boat and 2x zombie: vanilla would take them) and four cart
pickups (a 1/8 cart picks up a 1/8 zombie); a 1/8 boat doesn't push a normal iron golem 0.1 off, a normal boat does;
a scaled boat's watchers get exact positions.

Player scenario (`GB/client/LatticePlayerScenario`, classes `Board`, `Near`, `OnTop`, lanes z = 264..356), 25 stations:
size 1: click a 1/8 boat (stay out), a normal and a 2x boat (board), a 1/8 and a normal minecart; stand 0.1 from a 1/8
boat (not pushed); walk into a 1/8 boat on land and on water (up to its drawn box); get onto a normal boat (vanilla
reference) and jump onto a 2x boat and stand 40 ticks; stand on a normal (reference) and a 2x boat on water. 2x
(Gulliver): click a normal boat (stay out), a 2x boat (board). 1/8 (Gulliver): click a normal and a 1/8 boat (board);
stand 0.1 from a 1/8 and a normal boat (not pushed); walk into a 1/8 and a normal boat; get onto a 1/8 boat; stand on a
normal boat, on a 1/8 boat on 1/8 water, on a normal boat on water.

## Verification

Each station was run on the unfixed code first (the stations' commits, then the final stations on a tree with the fix
removed: `MixinBoatFrame` and `MixinMinecartBehaviorFrame` as on main, the five new mixins deleted).

| Run | Place | Verify | Result |
|---|---|---|---|
| Unfixed, part 36 (final stations), `selftest.sh 26.3 fabric place` | 1208 ok / 15 FAIL | | FAIL: every rule station (normal player into a 1/8 and a 1/2 boat, 2x player into a normal boat, the 1/8 chest boat seats instead of opening, 1/8 cart, 1/8 pig, the outgrown zombie stays, 1/2 boat and normal boat take normal/2x zombies, normal cart takes a 2x zombie, a 1/8 cart picks up nothing, the 1/8 boat's packets aren't exact) |
| Unfixed, player scenario boat stations (`GB_PLAYTEST_ONLY=boat,minecart`, Gulliver c288869, Fabric) | | | FAIL, 27 checks, 14 failed: boarding (normal into 1/8 boat and cart, 2x into normal boat); size 1 stood 0.1 from a 1/8 boat: pushed 0.18 away; walking into a 1/8 boat on water: stopped 0.086 short of it; standing on a 2x boat on water: **20 corrections in 40 ticks**, bouncing 0.015; 1/8: pushed 0.36 from a 1/8 boat and 0.38 from a normal one, out of reach to click either (crosshair MISS), stopped 0.23 and 0.20 short walking into them; standing on a 1/8 boat on 1/8 water: a 0.002 hop |
| Fixed, the same boat stations | | | **PASS 27/27**, 0 corrections in every station |
| Fixed, `selftest.sh 26.3 fabric` (before the contact checks and the spill fix) | 1219 ok / 1 FAIL | 75 / 0 | the one failure: R4 things' spill station counted an oak sapling (in the unfixed run too; passes on main): now ignored |
| Fixed, whole player scenario, Fabric, Gulliver c288869 (d4b018a) | | | 69 checks, 2 failed: "1/8: swim up in normal water" (client-server 0.0068; passes on rerun) and "size 1: shoot a 1/8 bow" (client-server height 0.19): **fails on main 697b431 too** with this Gulliver jar on Fabric (0.31), passes on NeoForge; every boat station passes |
| Fixed, whole player scenario, **NeoForge**, Gulliver c288869 neoforge jar (4d881c4) | | | **PASS, 69 checks, 0 failed** |
| `scripts/quickcheck.sh` (all ten targets; 4d881c4, the later targets built with the final stations) | | | **OK** on 26.3, 26.2, 26.1.2, 1.21.11, 1.21.10, Fabric and NeoForge (build, JUnit, mixin checker, remapped-jar check) |
| Final 65ee695, `selftest.sh 26.3 fabric` | **1223 / 0** | **75 / 0** | **PASS, PASS** (baseline 1186 + 74 on main in this round's runs; part 36 adds 37 + 1) |
| Final, `GB_SELFTEST_GULLIVER_JAR=…c288869…fabric-26.3.jar selftest.sh 26.3 fabric` | 1262 / 3 | 75 / 0 | every R12 check passes; the three failures are other parts under a machine load of ~70 (the server logged 10 000 ticks behind): R7 redstone's two comparator stations (its normal comparator still read 0 before the side input at tick 12: part 26 forces its chunks at tick 1 and builds at tick 2, and under this load its block ticks hadn't run) and R6's 1/8 bobber (0 of 20 ticks in water) |
| the same, rerun | **1265 / 0** | **75 / 0** | **PASS, PASS** |
| Final, `selftest.sh 1.21.11 fabric` | 1221 / 2 | 75 / 0 | every R12 check passes; the same two R7 comparator stations |
| the same, rerun | **1223 / 0** | **75 / 0** | **PASS, PASS** |
| Final, `selftest.sh 1.21.10 neoforge` | **1223 / 0** | **75 / 0** | **PASS, PASS** |
| Final, `selftest.sh 26.3 neoforge` | 1221 / 2 | 75 / 0 | every R12 check passes; the same two R7 comparator stations (load ~94) |
| the same, rerun | **1223 / 0** | **75 / 0** | **PASS, PASS** |

Final code for every self-test row: 65ee695 (the commits after it are this note). Gulliver jar for every Gulliver row:
`_built-jars/lilliput-unbound/gulliver-1.6.0+scaleframe-c288869+{fabric,neoforge}-26.3.jar`. The whole player
scenario ran at d4b018a (Fabric) and 4d881c4 (NeoForge); the commits after them change only part 36's stations.

## Open

- **Living mounts on the client**: a click on a mount too small for you is refused by the server and the client never
  shows you seated, but the client still answers the click with an arm swing (pigs, horses, striders, camels, happy
  ghasts answer `SUCCESS` before the server decides; only boats and minecarts got the client-side refusal).
- **Boats Gulliver resized** (a Gulliver size on a boat, no home lattice) keep vanilla's contact zone on the client,
  vanilla's tracking and no standing tolerance; the server frames them by their size. Only lattice boats are covered.
- **Framed bodies** (mobs moving in their Scale Frame) standing on a scaled boat get no standing tolerance (their
  collision boxes are frame boxes); none of the stations has a framed mob on a boat.
- **Vanilla boats keep vanilla's quantized tracking**: a player landing on a normal boat whose drawn top rounds below
  the server's can meet the same correction loop as the 2x boat did; not seen in the stations (the reference stations
  pass), and left as vanilla's.
- A scaled boat sends a full-precision position each update interval even at rest (as vanilla's still happy ghast);
  Gulliver-sized mobs are tracked at vanilla's threshold (the threshold change covers matter of a finer lattice: items,
  falling blocks, carts).
- A mob led to a boat on a lead is the boat's ordinary pickup (covered by the rule) but has no station of its own.
- For station writers: a cart that bumps into a mob stops (carts collide with pushable bodies, and the move zeroes the
  speed the pickup needs), so a cart that reaches its mob within one tick's travel never picks it up, in vanilla too;
  part 36's carts roll at 0.18 of their blocks a tick, slower than their pickup zone is wide (0.2). An earlier version
  that put the mob inside the zone at the start failed this way with and without Gulliver.
- Every run of this round's self-tests ran under a machine load of 30 to 95 (other agents); R7 redstone's comparator
  stations (part 26, built one tick after forcing its chunks) failed in four runs and passed on rerun; worth a longer
  margin there.
- The R4 things spill station ("the destroyed box items spilled ...") counted an oak sapling from decaying leaves in its
  area in both runs with part 36 (a changed random sequence) and never on main: it now ignores saplings, sticks and
  apples (`SelfTestP6Rest.spilled`, another package's file).
