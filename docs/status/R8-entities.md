# R8 entities: scaled boats' speed check, bullets and eyes in their frame, mobs' too-big items, leashed boats (D390–D393, self-test part 30)

Round 8, the open entity and projectile items of `R7-entities.md`. Branch `worktree-agent-ac8b11e2ccf9150fd`, based on
main cf36216. `GB/` = `src/common/java/gulliverblocks/`.

## What's built

1. **The server checks a steered scaled boat's speed** (D390, `GB/frame/VehicleCheck`, one block in
   `MixinServerGamePacketListenerVehicle`): inside the boat's frame (D142), in frame units, a move from the last good
   position may not be faster than the boat's top speed where it is: `0.054 / (1 - f)` with f the friction of water or
   air (0.9) or of the ground under it in its frame when that is slipperier (ice, blue ice), or the boat's server-side
   speed when that is higher (a push or knockback the server gave it), plus 0.02. A bucket of one frame block (refilled
   by 0.05 a move) takes bursts. A move beyond cap and bucket is cut to the allowed distance along the client's
   direction (same height), the server runs vanilla's move on the cut target, and the client gets vanilla's correction
   packet (`ClientboundMoveVehiclePacket`, world coordinates). Only boats with a home lattice; normal boats and living
   mounts are unchanged.
2. **Shulker bullets and eyes of ender** (D391):
   - a sized shulker's bullet is born at its body lattice (`ProjectileScale.added` no longer skips bullets) and flies
     its whole tick in its frame (`projectile/MixinShulkerBulletFrameR8E`): block steps, blocks it avoids, speed and
     gravity are its lattice's. Its target is found through the lattice level's lookup (falls back to the world); where
     it steers by the target (`selectNextMoveDirection`, the block check in `tick`) the target's position, half height
     and block are read in the bullet's frame. Hits go to the world as for every framed projectile (D140);
   - an eye of ender of a scaled item flies vanilla's flight in its own units (`projectile/MixinEyeOfEnderScaleR8E`):
     `signalTo` heads at most 12 x 2^k blocks towards the stronghold and 8 x 2^k up, and `updateDeltaMovement` runs on
     positions and speeds divided by 2^k, its result multiplied back. The eye collides with nothing, so this is exactly
     its frame flight without a frame (its item drop at the end stays in the world, as it was).
3. **Mobs and too-big items** (D392, `MixinLivingEntityUseR8E`, `MixinFoxEatR8E`, `MixinPandaEatR8E`, `MixinMobHeldR8E`):
   a mob doesn't start using an item more than 8 times its size (`LivingEntity.startUsingItem`: eating, drinking,
   shields, spears, any goal that calls it); a fox doesn't eat food in its mouth that is too big (`Fox.canEat`); a
   panda's eating sees no too-big held item (it doesn't start, and stops) (picking up was already D316's,
   `item/MixinMobCarryR6`; part 30 checks it for a 1/8 zombie); a skeleton's weapon goal is re-chosen when the holding
   verdict of its main-hand bow changes without its hand changing (it or its bow changed size; checked every 10 ticks
   in `Mob.serverAiStep`). Vanilla already re-chooses on every hand change (`AbstractSkeleton.onEquipItem`), so a
   too-big bow given by a command was already handled by R7's redirect; R7's open note was the size-change case.
4. **Leashed boats** (D393, `MixinBoatLeashR8E`, `Leads.onLeashData(Entity, Leashable, data)`): a boat leashed by a
   player records the lead's lattice like a mob (D377); the lead it drops carries it.

## Decisions

| # | Decision | Why |
|---|---|---|
| D390 | The server cuts a steered scaled boat's move to its frame's top speed (paddle 0.04 + current 0.014 against friction max(0.9, ground), or its server speed, + 0.02; bucket 1 frame block, +0.05 a move) and sends vanilla's correction; only boats with a home lattice | vanilla never compares the path with the boat's physics (only 10 blocks a tick and collisions), so a client without D380 moved a 1/8 boat ~2.6x (on water) to 8x too far and every move passed. A top-speed cap (not an acceleration envelope) keeps P3 rest's scripted boat (0.25 a tick from rest) and every D380 client (at most 0.4 on water) untouched; cutting instead of refusing lets an old client still move at the boat's real speed |
| D391 | A sized shulker's bullet is born at its body lattice and flies framed, its target read in frame units where it steers; a scaled eye of ender flies vanilla's flight with every length x 2^k | both steering flights were world flights (D349); the bullet needs the lattice's blocks (its steps avoid blocks), the eye touches nothing, so scaling its numbers is its frame flight without a frame's costs (no lattice-level drop and export of its item) |
| D392 | The holding law for mobs covers using (startUsingItem) and a fox's and a panda's eating (picking up: D316); a skeleton re-chooses its weapon goal when its bow's verdict changes | D376 gated weapons only; "an item bigger than that is inert" (owner, D311) is about every use |
| D393 | A boat leashed with a scaled lead keeps the lead's lattice and drops it at that scale | boats are `Leashable`; D377 only hooked `Mob.setLeashData` |

## How verified

- `scripts/quickcheck.sh`: OK on both loaders after each increment (a372319, af8d08c, cc42a66).
- Self-test part 30 (`debug/SelfTestEntitiesR8`, index 30, starts at tick 20, stations at the first tick from 30 on
  when the area's entities are loaded): a connectionless rider steers a 1/8 boat (home -3) and a normal boat over a
  stone floor: 10 moves of 0.3 frame blocks are taken exactly (none cut), then 20 moves of 1.0 frame block (a
  world-physics client) are cut (at most cap + refill a move plus the bucket), the normal boat's 0.125-block moves are
  untouched; a 1/8 shulker's bullet is home -3, starts at 1/8 speed and gives a normal pig 1.5 blocks away
  levitation; a 1/8 eye of ender's displacement after 20 ticks is a normal eye's / 8; a 1/8 zombie doesn't raise a
  2x shield but raises a normal one, doesn't pick up a 2x sword but picks up a normal one; a size-1 skeleton with a
  normal bow shrunk to 1/16 has the melee goal and no bow goal; a boat leashed with a 1/8 lead by a 1/8 player drops
  a 1/8 lead.

| Run | Place (ok / FAIL) | Verify (ok / FAIL) | Result |
|---|---|---|---|
| `scripts/selftest.sh 26.3 fabric` (cc42a66) | no result | | the server didn't start: D392's pickup redirect collided with D316's `item/MixinMobCarryR6` on the same call (the static checker doesn't see two redirects of one call); dropped in aa2a966 (D316 already gates pickups) |
| `scripts/selftest.sh 26.3 fabric` (aa2a966) | 1114 / 0 | 72 / 0 | PASS, PASS; all 11 part-30 checks (boats: 0 of 10 slow moves cut, 18 of 20 fast moves cut, 13.15 frame blocks in 20 ticks; bullet hit at tick 69) |
| `scripts/selftest.sh 26.3 neoforge` (aa2a966, verify worktree) | 1114 / 0 | 72 / 0 | PASS, PASS; all 11 part-30 checks |
| `GB_SELFTEST_GULLIVER_JAR=.../gulliver-1.6.0+fabric-26.3.jar scripts/selftest.sh 26.3 fabric` (aa2a966, verify worktree) | 1156 / 0 | 72 / 0 | PASS, PASS; all 11 part-30 checks; parts 22, 24, 27 green |
| player scenario `GB_PLAYTEST_ONLY=boat` with Gulliver (Fabric), aa2a966 | | | NO RESULT: the server disconnected the client ("Invalid move vehicle packet"): vanilla's `getGroundFriction` is 0/0 = NaN with nothing under the boat (water), `max(0.9, NaN)` is NaN, the cut target was NaN. Part 30's boats run on stone and didn't see it. Fixed in 4c2d39b |
| the same, 4c2d39b | | | FAIL: the unpredicted baseline is now cut (78 vehicle corrections, moved 6.32 blocks instead of R7's 7.54: D390 works); the two predicted (D380) stations moved exactly as in R7 (2.9206, afloat, client-server 0.000/0.006) but got **1 vehicle correction each**: the check ran before vanilla's guards, so the first packet after boarding (before the listener's tick set `lastVehicle`, its last good position still the previous boat's) was measured from far away and cut. Fixed in the next commit: only moves vanilla processes (`vehicle == lastVehicle`, no unanswered teleport) are checked |

## Open

- **Rerun the boat scenario once** (`GB_PLAYTEST_ONLY=boat GB_GULLIVER_JAR=... scripts/playtest.sh 26.3 fabric`) on
  this branch's head: the last fix (checking only moves vanilla processes) is quickcheck-green but its client run was
  not made (the integrator allowed one client run; two were used finding the NaN and the boarding packet). Expected:
  both predicted stations 0 vehicle corrections, the baseline cut. The server self-tests ran at aa2a966, before the
  NaN guard and the guard on vanilla's conditions (both only narrow when D390 acts; part 30's rider ticks its listener
  before each move, so its boat is `lastVehicle`).

- **Living mounts** (a Gulliver-sized horse, pig, strider, camel, happy ghast) have no speed check (D390 is boats
  only). Design: the same cap from the mount's own top speed in its frame: on ground `speed x 0.216 / f^3 x f / (1-f)`
  with f = block friction x 0.91 (the ridden speed attribute, `getRiddenSpeed`), in air vanilla's flying speed, plus
  the jump impulses (`AbstractHorse.executeRidersJump`: 0.4 x jump strength forward, a camel's dash) granted for the
  tick they happen (the server sees the jump packet), the bucket as for boats. No station drives a living mount yet:
  the server self-test can feed `handleMoveVehicle` for a saddled test-size horse with a connectionless rider as part
  30 does for boats; the D380 client prediction for living mounts needs a player-scenario station (a 1/8 Gulliver
  player on a 1/8 horse, zero vehicle corrections), not run.
- **Self-test stations not written** (budget): a pearl's endermite size and teleport damage (the endermite needs a
  player whose connection accepts messages and a forced 5 % roll: a `Connection` subclass that reports connected and
  drops packets, and seeding the pearl's random so its draw after the 32 particle draws is below 0.05), a scaled
  projectile's knockback (a 1/8 arrow into a normal pig against a normal arrow: horizontal push x 1/8), a loyal
  trident's return (a 1/8 loyalty-3 trident stuck in a block: pull 0.15 x 1/8 a tick towards its owner).
- Fox and panda eating gates have no station (the fox waits 600 ticks before eating; a panda eats only while sitting,
  at random).
- A shulker bullet born in a lattice level (a shulker made there) is exported as before; its steering was chosen in
  lattice units, which are its frame units, so it should fly right, but no station covers it.
