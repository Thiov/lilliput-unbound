# R13 client — the held-item look, the fishing line before 1.21.2, refused mounts, the wand on 1.21.1; the client checks on every Fabric version (D466–D469)

Branch `r13-client` (from `integ-r13`, with the finished 1.20.1 port merged in). `GB/` = `src/common/java/gulliverblocks/`.
Gulliver is the 1.7.1 build of each version and loader (`gulliver-fabric-main/versions/<mc>/<loader>/build/libs`), unchanged.

## What changed

- **Fishing line before 1.21.2 (D466).** `ScaledItems.lineShift` works out what moves the line's start for every version.
  1.21.1 computes the start in `getPlayerHandPos` as the newer versions do, so `MixinFishingHookRendererR12F` now serves it
  too; 1.20.1 computes it inside `render` (`MixinFishingHookRendererClassic`). Both tie the line to the top of the bobber as
  it is drawn (D444). Gulliver has no line of its own on 1.20.1, so the body's part is done here there
  (`ScaledFishingLine.thirdPersonWhole`).
- **Gulliver's third-person item factor is undone before 1.21.2.** Only the render-state versions did it: on 1.21.1 a 1/8
  player's 1/8 sword was drawn 2.83 times too big in third person (`ScaledItems.thirdPersonUndo(context, holder)`).
- **Gulliver's "proportional" held-item look is followed (D467)**: `ScaledItems.factor`, `ItemDrawLaw.heldTrueSize`. The option
  is read by the reflection that already read it; without Gulliver the look is the classic one.
- **Refused living mounts (D468)**: `Mixin{Pig,Strider,Horse,Camel,HappyGhast,Nautilus}RidingR13C`.
- **The wand's extra models on 1.21.1**: confirmed, nobody registered them on Fabric and NeoForge (the 1.21.1 branch sat in a
  block active from 1.21.2 on). Both do now. Forge 1.21.1 was right.
- **Dropped items on 1.21.10 and 1.21.11 were scaled twice** (found by the item check's picture): a 2x drop was drawn at 4x, a
  1/2 drop at 1/4, a 1/8 drop at 1/64. Those versions fill the drop's item state without its owner, so the item got its own
  scale on top of the drop's (`MixinItemEntityRendererR5`).
- **A 1/8 player fell through a bobbing normal boat** (found by the player scenario on 1.21.1; D469): `Riding.standOnBoats` and
  `rise`, `MixinEntityStandR12B`.

Checks and harness: the proportional stations, the rod's drawn size at each fishing station, the wand-model checks
(`ItemCheck`); the mount stations (`LatticePlayerScenario.Mount`); the fishing probes and the side camera on 1.20.1–1.21.11;
Forge 1.21.1 opens the item check's world from the title screen (quick play runs before its event bus starts: no commands, no
loot modifiers). These expectations were wrong and now say what vanilla or our own rule does:

- the 1/8 boat on normal water floats at that water's surface, 8/9 of the block (D422 changed it; R12-water.md says this
  station was not rerun then), not at the full block;
- with Gulliver, a 1/8 body's water height is 0.125 less 0.001 on 1.21.1–1.21.11 too (vanilla's box), as 1.20.1's station had it;
- with Gulliver, 1.21.1 counts a fall without its landing move, as 1.20.1 (D452).
- the stuck-arrow stations: before 1.21.2 the knockback attribute is `generic.knockback_resistance`, so the command that keeps the
  body in place failed unseen and the first arrow threw a 1/8 player off the platform; and the shot starts 1.45 blocks away
  instead of 1.5 (vanilla 1.21.10's blind strip, see "Open");
- standing on a boat on water: the player's height may change by as much as the boat's own does (on 1.21.1 the boats are still
  settling while the station measures).

## Decisions

| # | Decision | Why |
|---|---|---|
| D466 | **D442–D444 hold on every version**: 1.21.1 shares the newer versions' mixin, 1.20.1 has the same shifts inside `render`. On 1.20.1 Lilliput also does the body's part of the line, which D443 leaves to Gulliver | Gulliver's line (#37) exists from 1.20.5 on; on 1.20.1 it leaves vanilla's start, 6.5 body lengths off the rod of a 1/8 player. If Gulliver ever adds it there, `lineShift`'s 1.20.1 branch must go back to the rod's part alone |
| D467 | **With Gulliver's `client.heldItemScaling = proportional` a held item is drawn at its true size next to the body** (item size / body size, D260's law), first and third person, without limits; `classic`, and no Gulliver, stay D285's square root. The fishing line follows by itself (`onLook`) | one option for both mods: the player who asks Gulliver for true proportions gets them for scaled items too. No limit is needed: an item more than 8 times its holder isn't held (D310) |
| D468 | **A click on a living mount too small for you does nothing, on both sides.** Pigs and striders answer it as a sneaking click; horses, camels, happy ghasts and nautiluses pass at the point where they would seat you, so food, gear and inventories (asked before) keep working | the client answered `SUCCESS` and swung the arm for a ride the server refuses (D438); boats and carts already refuse on both sides. Sneaking can't stand in for the horse family: it opens their inventory |
| D469 | **A body of another size than 1 stands on any boat, and a boat that rises under its feet carries it up** (by up to 0.008 of a block a tick). A size-1 body on a normal boat stays vanilla's | vanilla ignores a box the feet are already inside, so a boat that bobs up by a hair lets the body through; D440's tolerance covered scaled boats only. A tolerance alone isn't enough (tried: it held for one tracking step, then the body fell): the feet have to follow the top |

## Each fix against the code without it

Same station, same Gulliver 1.7.1 jar; "before" is the branch with the checks but without the fix.

| Fix | Before | After |
|---|---|---|
| Fishing line, 1.21.1 Fabric (item check) | first person 161–624 px off vanilla's own offset, third person 0.38–3.9 body units off the tip | 0.0–0.1 px; 0.02–0.61, all within the station's limit; 92 ok, 0 fail (before: 67 ok, 25 fail, all items together) |
| Fishing line, 1.20.1 | 41 ok, 6 fail on Forge (the port's run) | 61 ok, 0 fail on Forge and on Fabric; with Gulliver 92 ok, 0 fail on both |
| Proportional look, 26.3 Fabric | 78 ok, 6 fail (a 1/8 player's normal sword drawn at 2.83, not 8) | 84 ok, 0 fail |
| Refused mounts (player scenario) | the arm swings: pig, strider, horse, ghast, nautilus on 26.3 (5 of 8 fail); pig, strider, horse, camel on 1.21.1 (4 of 6) | 8 of 8; 6 of 6. A camel answers without a swing on 26.3 in vanilla too |
| Wand models, 1.21.1 | none of the five models registered on Fabric; 8 checks fail | loaded on Fabric, NeoForge and Forge; hotbar, hand, ground, frame and stand looked at on all three, the hotbar beside 26.3's |
| Drops scaled once | drawn heights 1 / 20 / 447 px for 1/8, 1/2 and the two big ones together | 10 / 40 / 79 / 180 px, as on 26.x; 84 ok, 0 fail on 1.21.10 and 1.21.11 |
| Boat, 1/8 player on a normal boat | 1.21.1, "stand on a normal boat on water": fell through in three runs (one on the old code, two with a tolerance alone). 26.3, the boat rising a tracking step a tick (new station): falls in, 16 corrections | 1.21.1: rises with the boat, 0 corrections, two runs of two. 26.3: stays on top, 0 corrections. The rising-boat station is green on both (1.21.10: on top, 0 corrections, but the station then asked the boat to rise more than it can; not rerun there with the corrected limit) |

## The client checks

Gulliver 1.7.1 on the run classpath, counts are ok / failed. The frame checks, the item checks outside 1.21.10 and 1.21.11 and the
full scenarios of 26.x and 1.21.11 ran before the boat fix (D469); the 1.21.1 item checks also before 1.20.1 was merged.

| Target | `itemcheck.sh` | `framecheck.sh` | `playtest.sh`, whole scenario | stations rerun on the fixed code |
|---|---|---|---|---|
| 26.3 Fabric | **84 / 0** | **48 / 0** | 75 / 1: A | standing on boats on water, arrows, mounts: green |
| 26.2 Fabric | **84 / 0** | **48 / 0** | 75 / 1: A | none |
| 26.1.2 Fabric | **84 / 0** | **48 / 0** | 75 / 1: A | none |
| 1.21.11 Fabric | 80 / 1 (drops), fixed: **84 / 0** | **48 / 0** | 75 / 1: A | none |
| 1.21.10 Fabric | 80 / 1 (drops), fixed: **84 / 0** | **48 / 0** | 73 / 2: A, B; again 73 / 2: B, C | A, B, C: green |
| 1.21.1 Fabric | **92 / 0** | **48 / 0** | 69 / 5: A, B, D, E, F; again 67 / 7: B, D, E, F, G (two), H | A, B, F, H: green; D, E still fail; G not rerun |
| 1.21.1 NeoForge, Forge | **92 / 0** each | not run | not run | |
| 1.20.1 Fabric, Forge | **92 / 0** each; without Gulliver **61 / 0** each | not run | not run | |

- **A** "1/8: steer a 1/8 boat on normal water": the station's outdated water surface (above). The numbers of the 26.x and 1.21.11
  runs satisfy the corrected station (y 100.8293, surface 100.8889, 0 corrections); rerun on 1.21.10 and 1.21.1 only.
- **B** the stuck arrows: the stations (above), not the game.
- **C** the same boat station once lost its boat after a tick (1.21.10, two game windows, machine load 50); green before by its
  numbers and after. Cause not looked for.
- **D** "size 1: stand on a normal boat on water (vanilla, the reference)" on 1.21.1: 9 corrections of 0.018 while the boat settles.
  None of our code touches a size-1 body on a normal boat (R12-boats.md "Open": vanilla's quantized tracking).
- **E** "1/8: stand on a 1/8 boat on 1/8 water" on 1.21.1: stands on it, 0 corrections, its height changes by 0.00032, limit 0.0003:
  the boat settles and vanilla drops moves under 0.00032. Nothing to see; the limit was left as it is.
- **F** the 1/8 player fell through a normal boat: fixed (D469).
- **G** failed in the second run, not in the first: "mine a normal dirt by hand" (vanilla's reference: no hit effects seen) and
  "1/2: climb a 1/2 ladder" (the player didn't move), at a machine load of 24 to 33. Cause not looked for, not rerun.
- **H** "size 1: stand on a 2x boat on water": stood on it, 0 corrections, but the boat was still settling by more than the station
  allowed; green twice since the station allows for the boat's own movement.

Server self-tests: with Gulliver, 1.21.1 Fabric **1373 + 80**, 1 failure (a 1/8 slime's children without its Gulliver size: branch
`r13-life`'s), 1.21.10 Fabric **1374 + 80**, 0 failures, both before the boat fix. **No self-test ran on the
final code**: the integrator runs the server matrix after merging.
`scripts/quickcheck.sh` on the final code: OK on 19 of 21 targets. 26.3 Fabric and 1.21.1 Fabric were compiled and played on it, but
their quickcheck (JUnit, mixin checker, 1.21.1's remapped jar) last ran before the final boat change.

## Open

- **Not run**: `scripts/golden.sh` on Forge 1.21.10, 1.21.11, 26.1.2 and 26.2; `scripts/selftest.sh` without Gulliver (26.3
  Fabric and NeoForge, 1.21.1 Fabric); the whole player
  scenario on the final code; the client checks on NeoForge and Forge other than 1.21.1's item check; any frame check or player
  scenario on 1.20.1. The 1.20.1 changes were run in the item check only.
- **"Proportional" is big on a tiny**: a 1/8 player's normal sword fills the right third of the first-person view and is eight
  times its body's proportion in third person (`itemcheck_prop_first_k0.png`, `_third_k0.png`). That is the true size the option asks for;
  the default stays classic.
- **Vanilla 1.21.10's arrows can fly through a body at point-blank range**, of any size: it widens its targets by 0.05 blocks a tick in an
  arrow's first ticks and finds nothing when the arrow starts a tick inside the widened box. 1.21.1 has a fixed margin, 1.21.11 tests
  the box itself too. Not ours, left alone.
- **A normal boat pushed under** (by 0.01, so it bobs back fast) leaves a 1/8 player on top, but the server nudges it by 0.002 again and
  again until it moves, with or without D469 (26.3: 17 and 16 corrections): the client has the boat's height rounded. Exact
  positions, as scaled boats send them (D440), would cure it.
- Without knockback resistance a 1/8 arrow threw a 1/8 player more than 4.5 blocks on 1.21.1 (with Gulliver). Not compared with the
  other versions.
- On 1.20.1 the third-person line of a body still growing or shrinking is worked out from the drawn size alone.
