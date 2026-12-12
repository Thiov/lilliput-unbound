# R12 redstone — a source's reach counts in its own scale (play-test 8, owner's decision; D427–D430, part 34)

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

(filled in below)

## Open

(filled in below)
