# R12 redstone — a source's reach counts in its own scale (play-test 8, owner's decision; D427–D430, D460, part 34)

Round 12 package from `PLAYTEST-8.md`, "Design question" and the owner's decision below it: cross-scale power stays (a
1/8 lever may still power normal things), only its **reach** was wrong — "it should need to be right next to it, just
like a size 1 lever has to be right next to a size 1 door". `GB/` = `src/common/java/gulliverblocks/`.

## What was wrong

A 1/8 lever on a normal stone powered the whole normal stone (D330), so it opened a normal door up to a whole normal
block away, seven of its own blocks from its 1/8 block. The same for every finer source that strongly powers a block:
a 1/8 button, pressure plate, lightning rod or sculk sensor on a normal block, a 1/8 torch under one, a 1/8 repeater,
comparator or observer pointing into one, 1/8 dust lying on one or ending on one — each lit a normal lamp, opened a
door, extended a piston (also quasi-connected), switched a repeater, comparator or torch, or fed normal dust (both
evaluators) on any side of the normal block. And 1/8 things touching the normal block anywhere saw it powered too
(a 1/8 lamp on the stone's other side lit). One scale up likewise: a normal lever on a 2x stone powered all of it.

## Cause

`Seams.signal` answers a split cell's strong signal toward a block as the strongest strong signal on its face. A
coarse conductor collects its power (vanilla's `getDirectSignalTo`) from that answer without knowing who asks, so a
finer source on the split cell's face powered the whole coarse block for every consumer around it. Only the
consumer's own read (`getSignal(conductor, direction)`) knows the side it asks from, and it is SignalGetter's interface
default, which no mixin could hook.

## Fix

- `mixin/MixinServerLevelSignalR12R` adds `getSignal(BlockPos, Direction)` to `ServerLevel` (the world and every
  lattice level), overriding SignalGetter's default with the same computation done by
  `seam/SeamRedstone.signalOf`: the block's own signal, and for a conductor (Fabric: `isRedstoneConductor`;
  NeoForge: `shouldCheckWeakPower`, as each loader's default) the strong power into it. Before 26.1 the mixin declares
  `SignalGetter`, so the shipped intermediary jar renames the override (D418).
- While a conductor's power is collected, `SeamRedstone.conductorPower` keeps the read on a per-thread stack: level,
  position, the asker's direction, and the region the asker touches (null: the whole face).
- `Seams.signal` for a split cell's strong signal into a conductor being read asks `SeamRedstone.reachSignal`: each
  finer source on the face powers the cell of its own scale behind it (vanilla's `getDirectSignal` toward that cell, so
  modded sources follow too); it counts only when that cell lies on the conductor's face toward the asker and overlaps
  the asker's region (`SeamRedstone.touches`). A read that doesn't come through `getSignal` keeps the old whole-face
  answer.
- A cover's weak signal (a finer consumer reading a coarse block through one of its covers) reads the owner with that
  cover's cell as the region, so a 1/8 lamp beside a normal stone sees only the 1/8 block a 1/8 lever powers.
- Notifications are unchanged (D330, D331, D372, D373): a consumer told for nothing reads again and finds no power.

## Every cross-scale signal path, both directions

| Path | Rule now | Station |
|---|---|---|
| Finer source → coarser conductor → coarser consumer (lever, button, plate, rod, sculk sensor, torch, repeater, comparator, observer, dust on / dust into) | only where the finer powered cell lies on the conductor's face toward the consumer | part 34 A1/A2, M (11 kinds × far/edge), C, X |
| Finer source right beside a coarser consumer (in the split cell touching it) | unchanged: the split cell's face toward the consumer gives its cells' signals (weak, already local) | part 34 A3/A4; P2's 1/8 redstone block → normal wire |
| Finer source → coarser conductor → finer consumer | only the finer things touching the powered finer cell | part 34 R1 |
| Coarser source → its own block → finer consumers on any face | unchanged: a normal lever powers its whole normal block | part 34 R2; part 21 A2 (normal lever on a split cell's 1/8 roof) |
| Source on a still coarser block (normal lever on a 2x stone) | the same rule one scale up: its normal cell of the 2x stone | part 34 X |
| Consumers of every kind (door, lamp, dust of both evaluators, piston, quasi-connected piston, repeater input, comparator input, redstone torch) | all read through `getSignal`, so all follow | part 34 A, M, C |
| Dust to dust (D333), dust steps (D381) | unchanged: dust touching dust, one step of decay | parts 21, 28 |
| Comparators reading containers (D334, D335) | unchanged: the container touches the comparator, or the conductor it reads through, in the comparator's own scale | part 21 E1–E3 |
| Diode side inputs and locks (D370) | unchanged: touching sides only | part 26 |
| Observers watching across seams (D371, D382) | unchanged: watching is not power; an observer's output is a source like the others | parts 26, 28; part 34 M (observer) |
| Pressure plates (D403) | presses unchanged; their output is a source like the others | part 32; part 34 M (plate) |
| Lightning rods (D387), sculk (D385) | strikes and vibrations unchanged; their output is a source like the others | parts 29, 25; part 34 M (rod, sensor) |
| Target blocks, daylight detectors, redstone blocks | unchanged: weak power only (they power no block), local already | P2 seams |
| Pistons driven by tiny redstone (12.5) | follow the consumer rule; pushing unchanged | part 34 C (piston, quasi-connected piston); P5 |
| Experimental evaluator (D374, D384) | reads through `getSignal`, follows without its own code | part 34 C (dust), part 28 |

## Decisions

| # | Decision | Why |
|---|---|---|
| D427 | (owner, play-test 8) **A source's reach is measured in its own scale.** A source powers what vanilla says it powers, in its own blocks: the cell of its own scale it stands on, hangs under, points into (lever, button, plate, rod and sculk sensor the block under them, a torch the block above it, a diode or observer the block in front, dust the block under it and the ones it points into). Where that cell is part of a coarser block, only that part is powered: a consumer beside the coarser block sees it powered by a finer source only where the powered cell lies on the block's face toward the consumer and, for a finer consumer reading one cell of the block, only where the powered cell overlaps that cell. The coarser block's power toward a consumer is the strongest of what powers it whole (sources of its own or a coarser scale) and of those cells. Cross-scale power stays: a 1/8 lever opens a normal door it is right beside (on the floor next to it, or on a normal block's edge by the door) | Owner: "it should need to be right next to it, just like a size 1 lever has to be right next to a size 1 door". Playing at 1/8 it is vanilla's own reach in the body's frame: a lever powers its block, the block powers its six neighbours, so a 1/8 lever reaches one 1/8 block further and no more; D330 let a 1/8 lever on a normal stone reach eight of its own blocks |
| D428 | **The reach is applied where a consumer reads a conductor.** The world and every lattice level run SignalGetter's `getSignal` themselves (a mixin adds the override to `ServerLevel`, the same computation as vanilla's default with each loader's conductor test; before 26.1 the mixin declares `SignalGetter`, D418); while a conductor's strong power is collected the asker's side (and, through a cover, the cover's cell) is known, and a split cell's strong signal into the conductor counts only the finer sources whose powered cell (vanilla's `getDirectSignal` toward it) touches the asker. A read that doesn't pass `getSignal` (a direct `getDirectSignalTo`) keeps the whole face | Every consumer of vanilla and of mods reads power through `getSignal` (`hasNeighborSignal`, `hasSignal`, `getBestNeighborSignal`, diode inputs, quasi-connectivity, both dust evaluators), and only that read knows the side it asks from; the split cell's own answer can't. Using vanilla's `getDirectSignal` to find the powered cell covers modded sources without per-block code. The notifications (D330, D331, D372, D373) stay as they are: a consumer told for nothing reads again and finds no power, and none that should switch is missed |
| D429 | **What stays.** A source of the conductor's own or a coarser scale powers it whole: a normal lever on a normal stone powers every 1/8 door, lamp or dust touching any face of it. Weak signals (a source, or a finer block it powers, touching the consumer's face) were already local. The contact rules don't change: dust to dust and its steps (D333, D381), diode side inputs and locks (D370), comparators reading containers directly or through one conductor of their own scale (D334, D335), observers watching (D371, D382), plates pressed by weight (D403), contact and sculk (D385), rods struck in their lattice (D387). Target blocks, daylight detectors and redstone blocks give only weak power | each of these already acts only on what touches it, measured in the acting thing's own units; only a finer source's strong power into a coarser block reached further than the source does at its own scale |
| D430 | **The stations that assumed the long reach are moved, not dropped.** Part 21's 1/8 lever (on the stone's top, five 1/8 blocks from the door's face) becomes a wall lever on the stone's side at the door's edge, where still only the path through the stone (D330) reaches the door in the same tick; part 21's 1/8 repeater, torch and dust now check that the lamp on the stone's far side stays dark (each powers a 1/8 block that doesn't touch it). The test park shows two 1/8 levers on the block by the door (by the door: opens; far side: doesn't); the showcase's 1/8 lever stands on the stone's edge right beside the door; the store text says a 1/8 lever right beside a normal door opens it and one on the far side of a normal block can't | the D330 notification is still what opens the door in the same tick; the new behaviour has its own stations (part 34) |
| D460 | (integration follow-up) **Self-test stations whose world consumers switch by a scheduled tick wait for that tick to have run**, not for a fixed number of ticks: part 34's normal repeater, comparator and redstone torch checks run once none of them has a scheduled tick pending (from 5 ticks after the levers on, at most 200), and part 26's comparators (K1–K3) take their "before" output and are checked the same way | A freshly generated self-test world queues about 271,000 worldgen block ticks (oak, jungle, birch, dark oak leaves, sand, gravel, cave air) in its ~1,500 forced and neighbouring chunks; they can't run until those chunks tick (game ticks 41–49 on 26.2, nothing ran), then vanilla drains at most 65,536 a game tick in order of trigger time and priority. A normal-priority tick scheduled in the place phase's first ticks (comparator, torch) waits behind them several ticks, a repeater's higher-priority tick doesn't: measured on 26.2 NeoForge, the comparator and torch due at game tick 50 still pending at 53 while the repeater ran at 51; part 26's comparator due at 44 ran at 54. The signal each consumer read was 15 throughout; what the stations check (does it switch, to what) is unchanged |

## Stations

Self-test part 34 (`GB/debug/SelfTestR12Redstone`, origin index 34), place phase:

- **A** (the owner's cases, checked in the same tick the levers are pulled): a 1/8 floor lever on a normal stone's far
  side from a normal door leaves it shut and the stone's power toward the door is 0 (**the failing station**); the
  same lever on the stone's edge by the door opens it (power 15) and closes it again at once; a 1/8 lever on the floor
  right beside the door opens it; one four 1/8 blocks from the door's face doesn't.
- **M** (every source kind that strongly powers a block, on a normal stone's far side and on its edge by a normal
  lamp): lever, button, pressure plate, dust line on top, struck lightning rod, sculk sensor, torch under, repeater,
  comparator, observer (pulse sampled per tick), dust line ending on the stone. Far: the source is on, the lamp dark,
  the stone's power toward the lamp 0; edge: the lamp lit.
- **C** (every consumer kind reading the stone, a 1/8 lever on its far side / edge): normal dust (0 / 15, and the
  experimental evaluator run on it reads the same), a normal piston, a quasi-connected normal piston (told by a block
  update), a normal repeater, a normal comparator (0 / 15), a normal redstone wall torch on the stone (stays lit / goes
  out).
- **R**: 1/8 lamps on a normal stone's side with a 1/8 lever on its edge: only the one touching the 1/8 block the
  lever powers lights; a normal lever on a normal stone lights 1/8 lamps on its side and opens a 1/8 door at its other
  side (unchanged).
- **X**: a normal lever on a 2x stone opens the normal door beside it only from the stone's edge column by the door,
  and closes it again at once.

Part 21 (`SelfTestR6Redstone`) updated as in D430.

## Verification

Station first: part 34 was written and run on the unfixed code (`scripts/selftest.sh 26.3 fabric place`, base main
697b431 + the part): **21 of its 46 checks failed**, every far-side and region check, e.g.
`selftest FAIL R12 redstone: a 1/8 lever on a normal stone's far side from the normal door doesn't open it: the 1/8
block it powers is 7 of its blocks from the door (... powered=true], stone's power toward the door 15, ...
oak_door ... open=true ...)`, the 2x lever's far column (door open), all 11 source kinds on the far side (stone's
power toward the lamp 15, or 14 for the dust ending on it), all 6 consumer kinds on the far side (dust 15, the
experimental evaluator 15, piston and quasi-connected piston extended, repeater on, comparator 15, wall torch out), and
the 1/8 lamps (all three lit); the 25 edge and unchanged checks passed. The old part 21 passed on that run with its
old expectations. With the fix part 34 passes 46 of 46 on every target below.

| Target | quickcheck (build, JUnit, mixin checker, remapped jar) | self-test place + verify | part 34 |
|---|---|---|---|
| 26.3 Fabric | OK | **1233 + 74**, 0 failures | 46/46 |
| 26.3 NeoForge | OK | **1233 + 74**, 0 failures (rerun; the first place run had 1231 + 2, see below) | 46/46 |
| 26.3 Fabric with Gulliver c288869 | (as 26.3 Fabric) | **1275 + 74**, 0 failures | 46/46 |
| 1.21.11 Fabric | OK | **1233 + 74**, 0 failures | 46/46 |
| 1.21.10 NeoForge | OK | **1233 + 74**, 0 failures | 46/46 |
| 26.2 Fabric / NeoForge, 26.1.2 Fabric / NeoForge | OK / OK, OK / OK | not run | |
| 1.21.11 NeoForge, 1.21.10 Fabric | OK, OK | not run | |

Counts are `selftest ok` lines of the place and verify logs (baseline on main 697b431 before this package: 1187 + 74;
part 34 adds 46, part 21 keeps its count). The first 26.3 NeoForge place run failed the two R7 checks "a normal
comparator in subtract mode takes a 1/8 redstone block / 1/8 dust at its side" with the comparator's output still 0
ten ticks after its normal redstone block input was placed (`output 0 -> 0`, `0 -> 1`: the input worked by the next
check); the same two checks failed in the same minute on another round-12 worktree's Fabric run whose code doesn't
have this change (machine load about 38 on 14 cores), so it is a load flake of part 26's first scheduled comparator
tick, not this package; the rerun passed.

## Follow-up after integration: late consumer ticks on 26.2 (D460)

The integrator's runs of main (23210b8) on 26.2 failed intermittently (NeoForge twice, Fabric once of two):
"R12 redstone: a normal comparator reading a normal stone with a 1/8 lever on the stone's edge by it: output 0" and
"... a normal redstone torch ... goes out (... lit=true)", plus part 26's "a normal comparator in subtract mode takes a
1/8 redstone block / 1/8 dust at its side" (also seen on 26.3 at high load, on a branch without this package).

Cause, found with per-tick logging on 26.2 NeoForge (the failing run reproduced; logs of the debug runs in the
scratchpad, debug code not committed): the read was right all along — `getSignal(stone, WEST)` was 15 for the
repeater, comparator and torch from the tick the lever was pulled — but their scheduled ticks ran late. The world
then held about 271,000 due worldgen block ticks (oak 86k, jungle 40k, birch 15k, dark oak 15k, spruce 8k leaves,
sand 6k, cave air 5k, gravel...) in ~1,500 chunks; none ran from game tick 41 to 49 (their chunks not yet ticking),
then 26–35k a tick were drained in trigger-time and priority order (vanilla's cap is 65,536 a tick). The repeater's
tick (priority HIGH, due at 50) ran at 51; the comparator's and torch's (NORMAL, due at 50) were still pending at 53,
when part 34 checked; part 26's comparator (due at 44) ran at 54, after its "before" output had been taken at 52.
Nothing of Lilliput's: vanilla's block-tick queue in a world that is still loading its forced chunks, slower the
higher the machine's load.

Fix: the stations wait for the consumers' own scheduled ticks (D460) — part 34's consumer checks run at the first
tick from 5 ticks after the levers at which none of the six repeaters, comparators and torches has a tick pending (at
most 200 ticks; the log says when it waited), its area is released after that; part 26's K stations take their
"before" outputs once no comparator of the three has a tick pending, place the side inputs then, and check six ticks
later once none is pending again.

Verified on main ba3b704 + D460 (4ccaa17), machine load high (other agents' runs), both phases each:

| Target | runs | place + verify | part 34 consumers' ticks ran by |
|---|---|---|---|
| 26.2 NeoForge | 3 | 1233 + 74, 0 failures, each run | 13 (no wait), 14, 14 (the old fixed check was at 13) |
| 26.2 Fabric | 3 | 1233 + 74, 0 failures, each run | tick 14, 14, 15 |
| 26.3 NeoForge | 1 | 1233 + 74, 0 failures | 13 (no wait) |
| 26.3 Fabric | 1 | 1233 + 74, 0 failures | 14 |

Part 26's K stations passed in all eight. `scripts/quickcheck.sh` on the final code: OK on all ten targets.

## Open

- **Showcase**: the lever scene was re-recorded alone in a scratch run (`GB_SHOWCASE_ONLY=lever`, Gulliver
  c288869, output outside `_built-jars`): `showcase check ok lever` (camera in a block 0, through a block 0), and its
  last frame shows the door open with the 1/8 lever on the stone's edge beside it. The actor's use key still doesn't
  pull the lever (R9-showcase's open item, unchanged); the scene's server-side pull at tick 75 did. The shared
  showcase video under `_built-jars` was not rebuilt, and the test park was not rebuilt into the Prism instance.
- **Reads outside `getSignal`.** A mod calling `getDirectSignalTo` directly (vanilla never does outside `getSignal`)
  still gets the whole-face answer; the client's levels keep vanilla's default (the server's state is synced).
- **Notifications are wider than the power**: a cover's owner still tells all six neighbours when a finer source on it
  changes (D330), though only consumers touching the powered cell can switch; each re-reads once for nothing.
- **Cost**: every conductor read on the server now goes through a ThreadLocal stack push and pop (four array
  writes), and a split cell's strong signal into a conductor being read walks its face cells as before plus one cell
  comparison each. Not measured on large redstone builds.
- **Paged lattices** (1/16, 1/32) and coarse lattices above 2x follow the same code (cells in absolute coordinates,
  any gap) but are not self-tested with the new rule (`GB_SELFTEST_MIN_LATTICE=-5`, `GB_SELFTEST_MAX_LATTICE=5` not
  run).
- The production (intermediary) 1.21.x Fabric jars were checked by `check_remapped_jar.py` (in the 1.21.11 jar the
  override is `method_49808`, SignalGetter's `getSignal`), not run on a real Fabric server (`prodServer`).
