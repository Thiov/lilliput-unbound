# R7 entities: what mobs hold, leads, eggs, stands and effects at their scale (D375–D379, self-test part 27)

Round 7, the open entity and projectile items of `R6-entities.md`, `R6-projectiles.md` and `R6-items.md`. Branch
`worktree-agent-ac3126bb2ff1374cd`, based on main c79b264. `GB/` = `src/common/java/gulliverblocks/`.

## What's built

1. **Mobs made in a lattice carry equipment of their scale** (D375, `GB/matter/MobGear.stamp`, one line in
   `matter/Exporter.rehome`): a living body exported from lattice k gets every unstamped equipment stack (hands,
   armor, body, saddle) and its carried inventory (`InventoryCarrier`: villagers, piglins, allays) stamped k, in
   place (no equip event or sound). Equipment from the spawn (`populateDefaultEquipmentSlots`), from equipment loot
   tables (trial spawners) and from conversions inside a frame is all set before the export, so a 1/8 skeleton from
   a 1/8 spawner or natural spawn holds a 1/8 bow, shoots 1/8 arrows (its ammo follows the weapon, D345) and drops
   its 1/8 bow. Stacks that already carry a scale keep it.
2. **The holding law for mobs** (D376, `MobGear`, `MixinLivingEntityHoldingR7E`, `MixinMobHoldingR7E`,
   `MixinAbstractSkeletonHoldingR7E`, `MixinDrownedTridentGoalR7E`, `projectile/MixinProjectileHoldingR7E`): an item
   more than 8 times a (non-player) mob is inert in its hands, as for players (D311): `getWeaponItem` is empty (no
   enchantments, mace bonus, wear, on-hit effects), `Mob.doHurtTarget`'s damage is the attack attribute without the
   main-hand item's own modifiers (a detached copy of the attribute, nothing on the mob changes), `isHolding` doesn't
   see it (bow and crossbow goals, pillagers, piglins), a skeleton reassessing its weapon falls back to melee, a
   drowned's trident goal doesn't start, and a ranged shot whose weapon (an arrow's firing weapon, a trident) is too
   big for its mob owner is not added (`Projectile.spawnProjectile`, the safety net for direct calls).
3. **Leads keep their scale** (D377, `GB/matter/Leads`, `MixinMobLeashR7E`, `MixinEntityLeadDropR7E`): a leashed mob
   remembers the lead's lattice in a saved tag (`gulliver_blocks.lead.k`), set when a player leashes it (the lead in
   the player's hand, main hand first); when the leash breaks without a known lead, a scaled holder's home lattice is
   used (a 1/8 knot); the lead it drops (`Entity.spawnAtLocation`, every vanilla leash drop) carries that scale and
   the tag is used up.
4. **Small fixes** (D378):
   - a scaled spawn egg on coarser water works (`MixinSpawnEggWaterR7E`): in the egg's frame (D340) a world water
     block is a cover holding water; `SpawnEggItem.use`'s `LiquidBlock` test sees the fluid's source block there;
   - a scaled armor stand drops what it wore (and, broken by a player, its own item) at its own position with
     vanilla's offsets from its block in its units (`EntityItems.popAtScale`; `MixinScaledArmorStandDropsR6E` now
     redirects both `popResource` calls);
   - a scaled pearl's endermite is of the pearl's lattice (`Exporter.bodyOfLattice`: home tag, Gulliver resize or
     the self-test size) and its teleport damage is 5 x min(1, sqrt(pearl / owner)) (`MixinThrownEnderpearlScaleR7E`);
   - the knockback of a hit by a scaled projectile is Gulliver's knockback rule with the projectile in the attacker's
     place, clamp(projectile / target, 1/8, 8) (with Gulliver and a living shooter: the correction from Gulliver's
     shooter ratio to it), and an arrow's Punch push by the same factor (`MixinProjectileKnockbackR7E`,
     `MixinAbstractArrowPunchR7E`);
   - a scaled loyal trident's pull home is vanilla's in its frame: 0.05 x loyalty x 2^k in world units
     (`MixinThrownTridentLoyaltyR7E`; the return is set in world units before the trident's framed flight).
5. **Particles at size** (D379, client, `GB/projectile/ScaledEffects`, `GB/client/ScaledParticles`):
   - server: a scaled explosion (source of matter lattice k: 1/8 TNT, crystal, fireball, wind charge; and the world
     pass of an explosion that started in lattice k, `Explosions.after`) sends vanilla's explode packet inside
     `ProjectilePayloads.Effect` (the lattice); vanilla's choice of the small or the big emitter is made by the radius
     in the explosion's own units. A scaled thrown potion's splash level events (2002, 2007) go out the same way with
     the potion's exact position (`MixinServerLevelScaledEffectsR7E`, `MixinAbstractThrownPotionEffectsR7E`). A
     scaled lingering cloud's lattice is sent at pairing (`MixinServerEntityScaleR6P`, `ProjectilePayloads.Scale`).
     Players without the channel get vanilla's packets;
   - client: while an effect of size s is made, every particle entering the engine is taken into its frame: offset
     from the anchor (vanilla's centre, moved to the effect's position), speed and gravity x s, size x s
     (`MixinParticleEngineScaledR7E`, `MixinParticleScaledR7E`); such a particle keeps s and what it makes in its own
     tick is anchored at it (`MixinParticleGroupScaledR7E`: the big emitter's puffs, a firework's sparks and trails);
     explosion block particles run in a tracker of their size (`MixinClientExplosionTrackerR7E`); a firework's entity
     event 17 (and any entity event of a scaled projectile) opens such a frame at the projectile
     (`MixinClientPacketListenerProjectileR6P`); a scaled cloud's client tick too (`MixinAreaEffectCloudParticlesR7E`).
6. **Steering prediction for scaled vehicles** (D380, client; built after the merge on the owner's request, following
   the design below): `ScaleFrame.ClientHook.predictsVehicle` (implemented in `client/ClientFrames`): a vehicle whose
   controlling passenger is the local player, on a connection whose server said Rules of our version (either mode:
   the server checks every steered vehicle's move in its frame, D142, whatever `framePlayers` says), with a lattice: a
   non-living vehicle of a home lattice (synced at pairing, D343), a living mount whose size isn't 1.
   `ScaleFrame.enterBody` now also runs on the client for such a vehicle (the existing `MixinBodyTickFrame` regions on
   `AbstractBoat.tick`, which frame nothing else on the client), and `select`'s client branch accepts it (living
   mounts through the `LivingEntity` regions). The boat floats, collides and steers on the client's view in its
   frame, exactly as the server's `handleMoveVehicle` checks it. No handshake change was needed: the server side is
   unchanged, an older client keeps today's corrections, a newer client with an older server frames what that server
   already checks. Minecarts aren't steered (no controlling passenger; the client only interpolates the server's
   positions and sends no vehicle moves), so they need nothing.
   Player scenario (`client/LatticePlayerScenario`, class `Boat`): a 1/8 player seated in a 1/8 boat on 1/8 water
   and on normal water holds forward 50 ticks, then forward and left 30; it passes with zero
   `ClientboundMoveVehiclePacket` and zero player corrections (new counter `vehicleCorrections` in
   `MixinClientPacketListenerPlaytest`), the boat afloat at the surface, moved more than half a block and where the
   server has it. A baseline station steers with the prediction off (`ClientFrames.vehiclesOff`) and only logs its
   corrections.

## Decisions

| # | Decision | Why |
|---|---|---|
| D375 | A living body exported from lattice k leaves with its equipment and carried inventory stamped k (unstamped stacks only, in place) | items inside a lattice carry no scale (D29); its gear is matter of that lattice like the body. A 1/8 skeleton held a normal bow and so shot normal arrows (R6 projectiles' open item) |
| D376 | The holding law (D310) holds for mobs: an item more than 8 times a mob is inert in its hands (no weapon item, attack attribute without the item's modifiers, not seen by `isHolding`, no ranged goal, a refused shot), as D311 for players | owner: "take that as a general rule for everything"; the attribute copy removes exactly the item's part (a mob's strength effect stays) |
| D377 | A leash is the lead it was made of: the leashed mob keeps the lead's lattice in a saved tag (from the leashing player's lead; else from a scaled holder when it breaks), the dropped lead carries it | a leash holds no item, so a 1/8 lead came back normal (matter x512) |
| D378 | Small scale fixes: a scaled spawn egg sees coarser water as the source block its fluid is; a scaled stand drops at its own position (vanilla's offsets in its units); a pearl's endermite is of its lattice, its damage 5 x min(1, sqrt(pearl / owner)); a scaled projectile's knockback and Punch by clamp(projectile / target, 1/8, 8); a loyal trident's pull x 2^k | each is vanilla's rule in the thing's own frame; the pearl's damage follows D347's law for smaller pearls and never exceeds vanilla for bigger ones (a tiny's falls count world distance, D47; a normal pearl's teleport is a normal-size trip) |
| D379 | Effects of a scaled source are drawn at its size: the server marks a scaled explosion's packet and a scaled splash's level events with the lattice (and the exact position), and a cloud's lattice at pairing; the client scales offsets from the effect's anchor, speeds, gravity and size of every particle the effect makes, and what those particles make in turn; block particles of an explosion run in a tracker of its size | the radius was already scaled (D142, D346), the particles weren't; one client mechanism covers vanilla's emitters (explosion seed, firework starter, sparks) without knowing each particle type |
| D380 | The client moves a vehicle its player steers in the vehicle's frame, with the server's frame code, when the vehicle has a lattice (home lattice, or a living mount's size) and the server said Rules of our version; no new handshake bit (D380 is provisional: the next number after this package's D375–D379, renumber at integration if taken) | the server already checks steered vehicles in their frames (D142); the client moved them with world physics, so every tick disagreed (the owner's boats). One frame code on both sides, as for the local player (D250) |

## How verified

- `scripts/quickcheck.sh`: OK on both loaders (build, JUnit — `LatticePayloadsTest` counts 15 clientbound packets
  —, static mixin checker) after each increment.
- Self-test part 27 (`debug/SelfTestEntitiesR7`, index 27, starts at tick 20, its stations at the first tick from 30 on when the area's entities are loaded; place phase only, 16 checks): a
  skeleton made in a 1/8 lattice (spawner reason, `finalizeSpawn` there) holds a 1/8 bow in the world and is 1/8;
  its shot is one 1/8 arrow (home -3, 1/8 pickup); killed, it drops its 1/8 bow and only 1/8 items; a 1/8 skeleton
  with a 2x bow has no weapon item, doesn't hold a bow, has the melee goal and no bow goal, and shoots nothing; a 1/8
  skeleton with a normal bow (8x) holds and shoots it; a 1/8 drowned throws no 2x trident; a 1/8 zombie with a 2x iron
  sword hits a pig for its fist's 3.0, with a normal sword for 8.0; a knot on a 1/8 fence is a 1/8 knot in the world
  and a leash broken from it drops a 1/8 lead; a 1/8 lead tied to a mob by a 1/8 player comes back 1/8, a normal one
  normal; a 1/8 body's 1/8 pig egg on normal water makes a 1/8 pig; a 1/8 armor stand hit by an explosion drops its
  1/8 helmet 0.17 above its feet instead of 1.4 above them.

| Run | Place (ok / FAIL) | Verify (ok / FAIL) | Result |
|---|---|---|---|
| `scripts/selftest.sh 26.3 fabric` (1e7975f) | 1057 / 0 | 71 / 0 | PASS, PASS; all 15 part-27 checks on the first run |
| `scripts/selftest.sh 26.3 neoforge` (1e7975f) | 1057 / 0 | 71 / 0 | PASS, PASS; all 15 part-27 checks |
| `GB_SELFTEST_GULLIVER_JAR=.../gulliver-1.6.0+fabric-26.3.jar scripts/selftest.sh 26.3 fabric` (1e7975f) | 1091 / 8 | 71 / 0 | every part-27 station that looks up what it made found nothing (arrows, drops, the egg's pig); the direct checks passed. The forced chunks' entities were not yet loaded at tick 30 on the loaded machine |
| the same with Gulliver, final (part 27 now waits until the area's entities are loaded and ticking, at most until tick 200; one more check) | 1100 / 0 | 71 / 0 | PASS, PASS: all 16 part-27 checks (ready at tick 30 this time); the zombie numbers are the same with Gulliver (test-size bodies are Gulliver size 1) |

The plain Fabric and NeoForge runs were not repeated after the readiness gate (it adds one check and only delays
the stations; quickcheck OK on both loaders after it).

- Not run (integrator, one client at a time): the particles at size (D379) on a client; no client scenario station
  was added.

### Steering prediction (D380), verification

- `scripts/quickcheck.sh`: OK on both loaders.
- `scripts/selftest.sh 26.3 fabric` (on main ca166b5 + D380, ed5a02d): place 1079 / 0, verify 71 / 0, PASS, PASS
  (the server side of D380 is unchanged; the run proves nothing regressed).
- The player scenario with Gulliver (`GB_PLAYTEST_ONLY=boat`):
  - 5e5795e: the stations seated the player in the same tick the boat was added (the client dropped the passenger
    packet); fixed in ed5a02d (boarding after the settle).
  - The integrator's run of a43aa07 and two diagnostic runs here: the boat never moved, even unpredicted, and the
    client lost its rider every couple of ticks. The trace showed the client's boat object replaced by a fresh copy
    (new identity, tick count 1) again and again: **a real server bug for every steered scaled vehicle**. Vanilla's
    `handleMoveVehicle` ends with `getChunkSource().move(player)`, which re-evaluates the rider's view of every
    tracked entity; it ran inside the vehicle's frame (D142), where the boat stands at its lattice position, out of
    range, so the tracker removed the boat from its own rider and added it again next tick. Fixed in 76da65c
    (`MixinServerGamePacketListenerVehicle.gb$p3cTrackRider`: the tracking update runs after the vehicle's frame).
  - 76da65c (third run): **PASS**, 3 checks. 1/8 boat on 1/8 water and on normal water: predicted 81 ticks, 0 vehicle
    and 0 player corrections, moved 2.92 blocks (the same trajectory on both waters: the frame physics), afloat
    (y 100.0650..100.0655 under the 1/8 surface 100.125; 100.9401..100.9423 on normal water), client-server 0.006
    (a tick of lag at ~0.04 blocks a tick), width 0.1719. The unpredicted baseline: 0 corrections but moved 7.54
    blocks (world physics, 2.6x the frame's distance); its client-server number (11.8 million) was a read of the
    server boat from the client thread while the server had it framed, now read on the server thread.
- `scripts/selftest.sh 26.3 fabric` after the fix: the first run had 12 failures, all part 22 stations finding
  nothing they made (the same not-yet-loaded entity sections part 27 met, D380's change is not involved: it touches
  only connected players' vehicle moves); part 22 now waits for its area's entities like part 27; rerun: place
  1103 / 0, verify 72 / 0, PASS, PASS.

## Open

- **D380**: not run in the full scenario or on NeoForge; living mounts (a Gulliver-sized horse) are framed by the same
  rule but have no station. The unpredicted baseline gets no corrections either: the server's frame check accepts
  its too-fast world path (an older client steering a scaled boat moves it at world speed).

- **Shulker bullets and eyes of ender** still fly their world flight (D349): a bullet steers by world block steps
  towards its target (`ShulkerBullet.selectNextMoveDirection` reads block positions of itself and the target), an
  eye flies towards a world stronghold position. Design: frame them like other matter (D140) and map their targets
  into the frame: the bullet's `finalTarget` position through `Exporter.toLevel` of its frame level when it picks a
  direction (`selectNextMoveDirection` HEAD/RETURN with the target's position swapped by the frame), the eye's
  `target` (set in `signalTo`) converted once at birth (`EyeOfEnder.signalTo` with the frame's mapping) and kept
  in frame units; a scaled bullet is born at its shulker's body lattice (`ProjectileScale.added` skips bullets now).
- A skeleton re-chooses its weapon goal only when vanilla calls `reassessWeaponGoal` (spawn, load); a too-big bow
  given later (a command) leaves it without an attack goal (the bow goal never runs) instead of switching to melee.
- Mobs' use of other too-big items (eating, shields raised by mobs, a panda's or fox's held food) is not gated.
- A pearl's endermite and damage, projectile knockback and trident loyalty are built without a self-test station.
- Leads: boats leashed with a scaled lead (boats are `Leashable` too) don't record the lead (only `Mob.setLeashData`).
- D379's particles: the splash particles' `setPower` lift (`yd = (yd - 0.1) x power + 0.1`) is applied after the
  speed scaling, so their rise is not exactly x s; a scaled cloud makes vanilla's particle count for its (smaller)
  area; not run on a client.

## Design: steering prediction for scaled vehicles (built as D380, item 6 above; kept as the reasoning)

**The disagreement.** A boat (or a Gulliver-sized living vehicle: horse, pig, strider, camel, happy ghast) whose
controlling passenger is the local player is simulated by the client (`Entity.isLocalInstanceAuthoritative`:
`getControllingPassenger().isLocalClientAuthoritative()`); the client sends `ServerboundMoveVehiclePacket` with its
world position every tick (`LocalPlayer.tick`, line ~277). The server runs `handleMoveVehicle` in the vehicle's
Scale Frame (`MixinServerGamePacketListenerVehicle`, D142): speed check, its own `move` along the client's path,
"moved wrongly" (0.0625) all in frame units. The client moved the 1/8 boat with vanilla's world physics (8x too fast
in frame units, floating on world water at the world surface), so the server's move disagrees and it sends
`ClientboundMoveVehiclePacket`. Minecarts are not passenger-controlled in vanilla (no controlling passenger; the
client only interpolates server positions), so a 1/8 cart should already show no corrections; the station below
checks it.

**The fix: frame the controlled vehicle on the client with the same code**, as R5 frames did for the local player
(D250):

1. *Who*: a client vehicle whose controlling passenger is the local player, whose client predicts frames (Rules
   received, `ClientFrames.predicts`), and that has a lattice: a non-living vehicle with its home lattice (synced at
   pairing, D343: `EntityItems.applyHome` sets the tag, `Matter.lattice` reads it on the client), a living vehicle
   whose `Bodies.size` isn't 1 (Gulliver).
2. *`ScaleFrame`*: `enterBody` refuses client levels (`!(e.level() instanceof ServerLevel)`). Add
   `ScaleFrame.enterClientVehicle(e)`: the same dimension refresh as `enterBody`, then `enter(e)`, allowed only when
   `client.predictsVehicle(e)` (new `ClientHook` method, implemented in `ClientFrames` from item 1). `select` already
   returns the matter lattice for non-living bodies before its client check; for a living vehicle extend the client
   branch of `select`: `h.predicts(e) || h.predictsVehicle(e)`.
3. *Regions*: non-living vehicle: a client mixin on `AbstractBoat.tick` HEAD/RETURN calling
   `enterClientVehicle`/`exit` when `isLocalInstanceAuthoritative()` (a remote boat keeps interpolating world
   positions unframed). Living vehicle: the existing `MixinLivingEntityFrame` regions (base tick, `aiStep`) frame it
   once `select` says so. The frame's level swap goes to the `ClientLatticeLevel` of the vehicle's lattice and tile
   (`ClientLattices.getOrCreate`, D251); the view (`ClientLatticeLevel.getBlockState/getFluidState/
   getChunkForCollisions`) already answers for whatever body `framedInClient` names, so the boat floats on slices of
   world water exactly as the server's `viewState` presents them (D257's fluid scan covers boats too).
4. *Ordering*: `currentClient` is one slot. The root vehicle ticks before its passengers (`ClientLevel.tickNonPassenger`
   then `tickPassenger` → `rideTick`), so the boat's frame is closed when the player's `aiStep` frame opens; nothing
   nests. `MixinBoatFrame`'s outside-the-frame redirects (boarding, pushing) and the Entity Window work on the
   client unchanged. The seat (`MixinBoatRiderR6E`) is positioned from the boat's world position after its frame.
5. *Packets*: the client's `ServerboundMoveVehiclePacket.fromEntity(vehicle)` reads the world position after the
   frame closed; the server converts it back with the same code (aliases, precision carry D41), so both sides run
   the same frame physics on the same numbers.
6. *Handshake*: Hello gains a capability bit (or `FrameHandshake.VERSION` 2 with the server still accepting 1): the
   server needs nothing new (it frames `handleMoveVehicle` for every controlled scaled vehicle already); a client
   without the bit keeps today's corrections.
7. *Check*: stations in `client/LatticePlayerScenario` with a counter for `ClientboundMoveVehiclePacket` (next to the
   player-position counter of `MixinClientPacketListenerPlaytest`): a 1/8 player steering a 1/8 boat on 1/8 water
   and on normal water (forward 60 ticks, turn 30), a 1/8 cart on 1/8 rails pushed forward; pass = zero vehicle
   corrections, the boat afloat (y at the surface the server's view gives), the boat moved at 1/8 of the size-1
   control's distance in the same ticks. Baseline before the fix: the boat stations count corrections every few
   ticks.

## Files

New: `matter/MobGear.java`, `matter/Leads.java`, `projectile/ScaledEffects.java`, `client/ScaledParticles.java`,
`debug/SelfTestEntitiesR7.java`; mixins `MixinLivingEntityHoldingR7E`, `MixinMobHoldingR7E`,
`MixinAbstractSkeletonHoldingR7E`, `MixinDrownedTridentGoalR7E` (string target, inner class), `MixinMobLeashR7E`,
`MixinEntityLeadDropR7E`, `MixinSpawnEggWaterR7E`, `projectile/MixinProjectileHoldingR7E`,
`projectile/MixinProjectileKnockbackR7E`, `projectile/MixinAbstractArrowPunchR7E`,
`projectile/MixinThrownEnderpearlScaleR7E`, `projectile/MixinThrownTridentLoyaltyR7E`,
`projectile/MixinServerLevelScaledEffectsR7E`, `projectile/MixinAbstractThrownPotionEffectsR7E`,
`client/MixinParticleScaledR7E`, `client/MixinParticleEngineScaledR7E`, `client/MixinParticleGroupScaledR7E`,
`client/MixinClientExplosionTrackerR7E`, `client/MixinAreaEffectCloudParticlesR7E`.
Shared files touched: `matter/Exporter.java` (one stamping line, `bodyOfLattice`), `matter/EntityItems.java`
(`popAtScale`), `matter/Explosions.java` (one line before the world pass), `projectile/ProjectileScale.java`
(knockback, pearl, loyalty helpers), `network/ProjectilePayloads.java` (`Effect`), `network/GBNetwork.java` (one
CLIENTBOUND line), `client/ClientLattices.java` (one dispatch line), `debug/SelfTestPart.java` (one line),
`src/test/.../LatticePayloadsTest.java` (count 15), `mixin/MixinScaledArmorStandDropsR6E.java` (ModifyArg became
two Redirects), `mixin/projectile/MixinServerEntityScaleR6P.java` (clouds),
`mixin/client/MixinClientPacketListenerProjectileR6P.java` (the effect frame around entity events).
