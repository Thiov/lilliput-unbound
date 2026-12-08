# R4 Gulliver: the ScaleFrame API in Gulliver — status

Branch `r4-gulliver-api` (from main 372ff99), 2026-12-08. Gulliver's side is
on branch `scaleframe-api` of the Gulliver repository (from its main 51e9e42
= release 1.6.0; not released, not pushed). Server side, Minecraft 26.3,
Fabric and NeoForge. Decisions D230-D239; self-test part index 13
(`debug/SelfTestGulliver`).

This closes the contract of `docs/status/P3.md` ("Contract for Gulliver 1.4
(`gulliver.api.ScaleFrame`, DESIGN.md 16.1)") and D48: with a Gulliver that
has the API, Gulliver bodies move in Scale Frames.

## What Gulliver does now

- `gulliver.api.ScaleFrame` exactly as the contract says: `interface
  Provider { float frameScale(Entity) }`, `setProvider(Provider)` (null
  removes it; plus `getProvider()`), `frameScale(Entity)` (the provider's
  answer; 1 without a provider or for an answer that is not positive and
  finite), `residualSize(Entity)` = `getSizeMultiplier() / frameScale`.
  Version-independent code in Gulliver's `src/common`, so all 18 jars have it.
- `gulliver.common.Kinematics`: the size as movement rules see it
  (`size`, `root`, `movement`, `tiny`, `extraTiny`, `huge`), all from the
  residual size. Without a provider every method returns what the entity's
  own method returns, so Gulliver alone behaves as 1.6.0 (D232).
- Every kinematic rule reads `Kinematics`, every body rule keeps
  `IResizeableEntity` (table below).
- Gulliver has no size-proportional kinematic attribute modifiers: its
  permanent size modifiers are reach (entity and block interaction range),
  max health and armor, all body rules. Step height, speed, jump and the
  terminal velocity are computed at call time in mixins (`maxUpStep`,
  `moveRelative`, `getJumpPower`, `aiStep`), so reading the residual size
  there is the whole fix and nothing stays on the entity that would scale
  inside a frame (D233).
- Dimensions stay the real size (`getDimensions` x size); Gulliver Blocks
  divides by 2^k inside frames. The two scalings commute (a power of two is
  exact), so the order of the two mods' RETURN injections doesn't matter.

## Classification of Gulliver's size rules (D234)

Kinematic (read the residual size inside a frame):

| Rule | Where in Gulliver |
|---|---|
| walk, fly and swim speed (`moveRelative` amount x sqrt(size), linear when weighted) | `MixinEntity.gulliver$scaleMoveSpeed` |
| step height (power-of-two curve) | `MixinEntity.gulliver$scaleStepHeight`, `MixinLivingEntityStep` |
| jump power, sneak jump, Jump Boost share (also horse and rabbit before 1.20.5) | `Movement.scaledJump` |
| sprint-jump boost | `MixinLivingEntityMovement.gulliver$scaleSprintBoost` |
| terminal fall speed of bodies under size 1 | `MixinLivingEntityTinyEffects` (part 1) |
| updraft over heat sources (gate "tiny" and strength) | `MixinLivingEntityTinyEffects` (part 2), `GulliverEnvoy.getRisingUpdraft` |
| tiny wall climbing: the gate "tiny", climb speed cap, ground push | `MixinLivingEntityTinyClimb` |
| rope (string/lead) climbing speed cap | `MixinLivingEntityClimbRope` |
| gliding sink rate | `MixinLivingEntityGlide` |
| rafting: the snap band and how deep the body sits | `MixinLivingEntityRaft` |
| block speed factor: soul sand (tiny/huge), snow and carpet wading (extra tiny) | `MixinEntityBlockSpeed` |
| a ridden small animal's hop and jump | `MixinLivingEntityTinyMount` |

Body rules (the real size, also inside a frame):

| Rule | Where in Gulliver |
|---|---|
| dimensions, eye height, riding offsets | `MixinEntity`, `MixinLivingEntity`, legacy dimension mixins |
| damage dealt and taken, creeper blast, projectile power (bow, crossbow, trident) | `MixinLivingEntityDamage`, `MixinCreeperExplosion`, item mixins |
| fall damage and its threshold (uses the real size's step height: `Kinematics.realStepHeight`), a giant's impact crater and shockwave | `MixinLivingEntityFallDamage`, `MixinLivingEntityHugeFall` |
| knockback received, wind burst, entity pushing, fishing-rod pulls and grapple | `MixinLivingEntityKnockback`, `MixinServerExplosionWind`, `MixinEntityPush`, `MixinFishingHook`, `Grapple` |
| max health, armor, reach (attribute modifiers), healing | `SizeAttributes`, `MixinLivingEntityHeal` |
| hunger, eating, use durations, lung size (max air), rain drowning | `MixinFoodDataEat`, `MixinItemStackUseDuration`, `MixinEntityAir`, `MixinLivingEntityTinyEffects` (part 3) |
| which state a body is in: sticky, gliding, rafting, umbrella, holding a rope | `MixinLivingEntity.isSticky`, `GulliverEnvoy.updateResizingFlags` |
| collision shapes per size (carpet, snow layers, tiny-solid blocks), webs, cactus, pressure plates, tripwire, farmland, TNT, item pickup | block mixins |
| carrying, mounts (who may ride whom), trampling, stepping on smaller bodies, footprints, breath gust, boss bars, targeting (tinies hide) | `ShoulderHelper`, `TinyMounts`, `GulliverEnvoy`, ... |
| sounds, particles, walk animation, rendering, the size tween, saving and syncing | client and sound mixins |

## Decisions

| # | Decision | Why |
|---|---|---|
| D230 | Gulliver ships `gulliver.api.ScaleFrame` as the P3 contract wrote it; one provider, last call wins, `setProvider(null)` removes it. | Gulliver Blocks' `GulliverFrames` installs by reflection and needs exactly these names. |
| D231 | Gulliver Blocks' provider answers `2^k` for a body whose size is Gulliver's, and `2^k * external / size` for a body Gulliver Blocks sized itself (self-test sizes, matter): Gulliver's residual is then always `Bodies.size / 2^k`. | With Gulliver loaded, a self-test pig of test size 2^k has Gulliver size 1; answering 2^k made Gulliver move it at residual 2^-k inside its frame. |
| D232 | In Gulliver the residual size is read only while a provider is installed; without one each kinematic helper returns the entity's own value. | Without Gulliver Blocks, Gulliver must behave exactly as 1.6.0. |
| D233 | No attribute rewriting: Gulliver has no size-proportional kinematic attribute modifiers, all its kinematic size rules are computed at call time. | Least invasive correct way; nothing to recompute on frame entry and exit. |
| D234 | The classification above. Rule of thumb: a velocity, speed, height or distance Gulliver feeds into the body's own movement inside its tick is kinematic; what a body is, takes, deals or may do is a body rule. | Contract rules 1 and 2. |
| D235 | Brackets used by movement code ("tiny" climbs soft walls, updraft lifts tinies, soul sand and snow wading) follow the residual size: a 1/8 body in its 1/8 frame is a size-1 body among size-1 blocks there and doesn't climb them. State flags set outside the movement code (gliding, rafting, sticky) keep the real size; the velocities they apply are residual. | Bit-identity with a size-1 body in the frame (7.4); the flags are the body's state. |
| D236 | Fall damage in Gulliver measures its threshold against the real size's step height (`Kinematics.realStepHeight`), whatever frame is active. | The threshold is a body rule; `maxUpStep()` itself is kinematic now. |
| D237 | Lung size stays a body rule: a Gulliver tiny has `300 x size` air, so `SelfTestGulliver` doesn't compare air supplies of the pair. | Contract rule 2 (breath); the difference is Gulliver's, not the frame's. |
| D238 | The Gulliver jar is an optional dev-runtime dependency of the two 26.3 builds (`-PgulliverJar=/abs/path.jar`; `GB_SELFTEST_GULLIVER_JAR` for `scripts/selftest.sh`), off by default. No compile dependency: Gulliver Blocks keeps talking to Gulliver by reflection. | Normal builds and self-tests are unchanged; Gulliver stays optional. |
| D239 | `SelfTestGulliver` (index 13) runs only when Gulliver is loaded and adds no checks otherwise. | The default self-test stays 800 + 58. |

## Done in Gulliver Blocks

- `frame/GulliverFrames.frameScale` (D231): Gulliver's share of the frame for
  bodies Gulliver Blocks sized itself. Everything else of the bridge existed
  (provider by reflection, `Bodies.external`, `ScaleFrame.select` gated on
  `GulliverFrames.installed()`).
- `debug/SelfTestGulliver` (index 13, registered in `SelfTestPart.ALL`): 37
  checks in the place phase, none without Gulliver.
  - the provider is installed (`GulliverFrames.installed()`);
  - 8 pairs, walk / fall / jump / swim at Gulliver sizes 1/8 (lattice -3) and
    2 (lattice 1): pig A of size 1 in the world, pig B resized with
    `IResizeableLiving.setBaseSize` (no test size) in the lattice's region.
    For 60 ticks B's frame position equals A's position bit for bit, its
    velocity / 2^k A's velocity, and the ground, collision, water and fall
    distance values agree (the P3 comparison, minus the air supply, D237);
  - on every tick of B, inside its physics (the `TestDrive` driver),
    `ScaleFrame.activeFrame(B)` is lattice k's frame, the provider answers
    2^k and `gulliver.api.ScaleFrame.residualSize(B)` is 1; outside it is
    the real size again;
  - a body rule: the 2x body falls 4 frame blocks = 8 world blocks and takes
    7, exactly what Gulliver's fall rule gives an unframed 2x body for 8
    blocks (a control pig asked directly); vanilla would give 1 in the frame
    and 5 in the world. The 1/8 body takes nothing.
- Build: `-PgulliverJar=/abs/path.jar` adds that jar as `runtimeOnly` to
  `versions/26.3/fabric` and `versions/26.3/neoforge` (D238);
  `scripts/selftest.sh` passes it from `GB_SELFTEST_GULLIVER_JAR` (one
  changed line plus a header comment).

## A second fix in Gulliver: pressure plates

The first run with Gulliver on the runtime failed five existing checks ("P3
rest pressure plate at lattice k: ... the lattice one lost its body at tick
21 (the scheduled re-check)"). Gulliver replaced
`BasePressurePlateBlock.getEntityCount` at HEAD with its own query (to leave
tinies out), so Gulliver Blocks' redirect inside that method
(`MixinPressurePlateDetect`, D145) never ran. Gulliver now lets vanilla's
count run and takes the tinies off at RETURN: the same result on its own,
and other mods' changes to the query stay in effect. In a lattice level
Gulliver's own second query finds no bodies, so a Gulliver 1/8 body presses
a 1/8 plate there, as a size-1 body presses a size-1 plate. Separate commit
on Gulliver's branch.

## Verified (2026-12-08)

Gulliver, branch `scaleframe-api` (commits 13d7f38 API, eaad5fc plates):

| Check | Result |
|---|---|
| `scripts/quickcheck.sh` (build + static mixin checker; 26.3/fabric, 26.2/fabric, 26.1.2/neoforge, 1.21.11/forge, 1.21.10/fabric, 1.21.1/neoforge, 1.20.1/forge, 1.20.1/neoforge) | 8 x OK |
| `scripts/selftest.sh 26.3 fabric server` | PASS, 187 ok, 0 FAIL (10 new "scale frame" checks) |
| `scripts/selftest.sh 26.3 neoforge server` | PASS, 187 ok, 0 FAIL (10 new) |
| `scripts/selftest.sh 1.20.1 fabric server` | PASS, 181 ok, 0 FAIL (9 new; the jump check needs 1.21.2) |

Gulliver's new self-test part (`debug/SelfTestScaleFrame`) installs a test
provider that frames one 1/8 zombie at 1/8 and one 8x zombie at 8: residual
size 1 for both, step height, walking speed (`moveRelative`), movement
brackets and jump power equal a size-1 zombie's, an unframed 1/8 zombie
keeps its own; size, brackets, reach, dimensions and fall damage stay real;
an unusable answer (NaN) counts as no frame; with the provider removed
everything is as before. No client runs.

Gulliver Blocks, branch `r4-gulliver-api`, Minecraft 26.3:

| Run | place | verify |
|---|---|---|
| `scripts/quickcheck.sh` | OK 26.3/fabric, OK 26.3/neoforge | |
| `scripts/selftest.sh 26.3 fabric` (default, no Gulliver) | 800 ok, 0 FAIL | 58 ok, 0 FAIL |
| `scripts/selftest.sh 26.3 neoforge` (default) | 800 ok, 0 FAIL | 58 ok, 0 FAIL |
| the same with `GB_SELFTEST_GULLIVER_JAR=.../gulliver-1.6.0+fabric-26.3.jar` | 837 ok, 0 FAIL | 58 ok, 0 FAIL |
| the same with `GB_SELFTEST_GULLIVER_JAR=.../gulliver-1.6.0+neoforge-26.3.jar` | 837 ok, 0 FAIL | 58 ok, 0 FAIL |

With Gulliver loaded every existing check passes too (the 800 + 58 of P1 to
P8 run with Gulliver's mixins in the game), after D231 and the plate fix.
The jars are built from Gulliver's branch
(`versions/26.3/<loader>/build/libs/` in the Gulliver checkout); their
version string is still 1.6.0 (no version bump, not released).

## Open items

- **Release**: Gulliver's branch is neither merged nor released. Gulliver
  Blocks needs the first Gulliver release that has `gulliver.api.ScaleFrame`
  (the contract says 1.4; it will be the release after 1.6.0). With an older
  Gulliver nothing changes: no provider, no frames for Gulliver bodies (D48).
- **Players**: the self-test uses mobs. A Gulliver-sized server player in a
  frame (P3 gaps' player path) and the client's own prediction with the
  residual size are untested; Gulliver's client code reads the same
  `Kinematics`, but the client has no Gulliver Blocks provider state unless
  frames are active there too.
- **Sizes between lattices**: a body of size 0.2 moves in lattice -2 with
  residual 0.8; only exact powers of two are tested (residual 1).
- **State flags in frames** (D235): gliding, rafting, sticky and the rope
  check are set from the real size, in part with world lengths
  (`isOverWaterShortRange`, `Climb.reach` from the body width); inside a
  frame the body width is already the frame's. Not tested with Gulliver's
  items (paper, lily pad, slime ball, string).
- **Collision shapes per size** (carpets, snow layers, tiny-solid blocks)
  stay Gulliver body rules of the real size, also for queries made inside a
  frame: a 1/8 body on a 1/8 carpet still gets Gulliver's extra-tiny carpet
  shape. To be decided with P3 (7.4) whether these should follow the
  residual size.
- **`frame.gulliverFalling`** (contract rule 4) is still not built: inside a
  frame Gulliver's low terminal velocity for small bodies uses the residual
  size, so a framed 1/8 body falls like a size-1 body in its frame (world
  speed 1/8), which is 7.4's default.
- **Air supply**: lung size follows the real size (D237); the pair
  comparison in `SelfTestGulliver` leaves it out.
- `docs/status/README.md` (decision ranges, part indexes) is not edited
  here; the integrator adds "R4 Gulliver D230-D239, index 13".
- Other Gulliver mixins that replace a vanilla method at HEAD may hide
  Gulliver Blocks redirects the way the pressure plate did; only the
  self-test's paths are covered.
