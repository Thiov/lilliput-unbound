# R6 redstone across scales (play-test 6, D330–D336, self-test part 21)

Scope (integrator, budget): items 1–4 of the play-test 6 redstone audit (`PLAYTEST-6.md`, "Redstone
across scales"); items 5–7 are open below. Ranges per lattice are unchanged (1/8 dust carries 15 tiny
blocks). `GB/` = `src/common/java/gulliverblocks/`.

## Built

| # | Audit finding | Fix |
|---|---|---|
| 1 | A 1/8 lever/torch/repeater/dust powering a normal block never tells the door, lamp or piston behind it (a cover only told its owner); a normal lever on a split cell never told the 1/8 block one layer deeper | `MixinNeighborUpdaterR6R` (HEAD of `CollectingNeighborUpdater.updateNeighborsAtExceptFromFacing`, the one path of every `updateNeighborsAt`) → `seam/SeamRedstone.centerUpdated`: when the block whose neighbours are told is a marker, a cover tells its owner's neighbours (in the owner's lattice), a split cell has the redstone conductors on the source's face tell theirs (D330, D331). Doors and lamps flip in the same tick, as at one scale |
| 2 | Dust over-connects: markers always said `isSignalSource`, so 1/8 dust bent into normal blocks (and powered what was behind them) and normal dust bent into every split cell | `LatticeMarkerBlock.shouldRedstoneWireConnectTo` (26.3's own hook) → `SeamRedstone.wireConnects`: only where the touching face offers a connection, by that block's own rule (D332) |
| 3 | Dust to dust across scales carried nothing (wire-to-wire reads only a real wire neighbour; the shared wire block's `shouldSignal` is off while dust evaluates) | `MixinWireEvaluatorR6R` (RETURN of `RedstoneWireEvaluator.getIncomingWireSignal`, both evaluators) → `SeamRedstone.wireAcross`: dust of another scale touching on the same floor counts as a dust neighbour, one step of decay (D333) |
| 4a | A comparator facing a marker ignored its redstone input (markers always reported an analog output) | Markers report no analog output (`LatticeMarkerBlock.hasAnalogOutputSignal` false); `MixinComparatorR6R` (RETURN of `ComparatorBlock.getInputSignal`) reads containers across the seam through `SeamRedstone.comparatorInput`, directly or through one conductor, by vanilla's rules (D334) |
| 4b | A normal comparator read the far half of a split cell (`Seams.analog` passed vanilla's face, which points toward the asker, to `faceCells`, which wants the opposite) | `Seams.analog` asks the face toward the asker (D336); `comparatorInput` uses the same face |
| 4c | Nothing told a comparator when a container of another scale changed (`updateNeighbourForOutputSignal` reaches only comparators and conductors of its own lattice) | `MixinLevelOutputSignalR6R` (TAIL of `Level.updateNeighbourForOutputSignal`) → `SeamRedstone.outputChanged`: through a marker beside the container (or behind one conductor) to the comparators of the other lattice, directly or through one conductor; both directions (D335) |

Also: `lattice/Trusted.isWriting` (the octree's own write of a cell, so a marker's structural write is
not taken for power, D330).

## Decisions

| # | Decision | Why |
|---|---|---|
| D330 | Power through a block of another scale reaches what is behind it the way vanilla does at one scale: a source tells the neighbours of the block it powers (`updateNeighborsAt`); where that block is a marker, the real block it stands for has its own neighbours told, in its own lattice. A cover's owner tells all six of its neighbours (as a powered block does); markers' structural updates (a marker block as the source, the octree's own write of that cell) are not forwarded | one general rule at the point every source already uses (lever, button, torch, repeater, comparator, observer, dust, plates, rails, modded sources) instead of per-block code; the signal values themselves were already right (`Seams.signal`), only the notification was missing. Excluding structural updates keeps cover/aggregate rewrites (64 covers per face) from fanning out into the world |
| D331 | A split cell as the powered block: the redstone conductors on the face touching the source tell their neighbours. The face is the diode's side where vanilla names it (`updateNeighborsAtExceptFromFacing`), else every side holding a signal source; with none (a source just removed) the sides holding air or a block of the source's kind; failing that all six. Non-conductors on the face were already told directly (the split cell's own `neighborChanged`) | only conductors relay power, and only those touching the source are powered by it; the removal fallback keeps "turns off" working (a broken lever darkens the 1/8 lamp one layer deeper) at the price of possibly telling an air face too |
| D332 | Dust connects to a marker only where the touching face offers a connection: a block there whose own `shouldRedstoneWireConnectTo` says yes for that direction (lever, torch, repeater along its axis, observer's back, comparator, redstone block...), or dust lying on the same floor (the bottom layer of the cell: dust is a floor layer, so 1/8 dust up a wall of 1/8 blocks doesn't touch normal dust). No step-up/step-down connections across scales (vanilla asks those without a direction) | "each lattice sees its neighbours as what they physically are" (6): a normal stone offers nothing to 1/8 dust; the same per-block rules as at one scale decide, so shapes and power agree |
| D333 | Dust feeds dust across a seam, both ways; the receiving dust takes the touching dust's power minus 1, exactly as from a dust neighbour of its own lattice (the strongest across the face counts) | objective grounds: power levels are scale-free (6.4: a normal redstone block gives 1/8 dust 15 and vice versa), and decay is distance in the receiving dust's own blocks, which vanilla charges locally (a dust is its strongest neighbour minus 1). Charging that one step keeps each lattice's range (15 of its own blocks) and makes every path through a seam strictly decreasing, so a loop through a seam drains when its source goes (checked). No decay at the seam would keep such loops lit forever; a fractional step (1/8 of a level) can't be represented in integer power |
| D334 | Markers have no analog output of their own. A comparator facing a marker keeps its redstone input unless the touching face holds something with an analog output; then a cover answers its owner's analog output and a split cell the strongest cell on the face (a container's analog output, any other cell's redstone signal toward the comparator); through one conductor as vanilla (item frames there kept) | vanilla's per-state `hasAnalogOutputSignal` can't depend on position, so the marker can't say "only where a container is"; the comparator, which knows the face, asks instead. "The strongest wins" is 6.4's rule for split cells |
| D335 | A container changing tells comparators of other lattices that read it, directly or through one conductor, on both sides of the seam (a 1/8 chest and a normal comparator; a normal chest and a 1/8 comparator) | vanilla's `updateNeighbourForOutputSignal` stops at markers (neither comparators nor conductors) |
| D336 | `Seams.analog` reads the face toward the asker (vanilla's analog direction points from the container to the comparator) | it read the far half of a split cell |

## Verification

- `scripts/quickcheck.sh`: OK on 26.3 Fabric and NeoForge (build, JUnit, static mixin checker).
- Self-test part 21 (`debug/SelfTestR6Redstone`, origin index 21), place phase:
  - a 1/8 lever on a normal stone opens the normal door beside the stone in the same tick, and closes
    it when pulled back (the door's upper half touches the lever's split cell, but the lever sits off
    that face, so only the new path can open it before the end-of-tick aggregate refresh);
  - a normal lever on a split cell's roof of 1/8 stone opens the 1/8 door under the roof in the same
    tick, and closes it;
  - a 1/8 repeater pointing into a normal stone, a 1/8 torch under one and 1/8 dust on one each light
    the normal lamp behind it (lamps not touching the split cells);
  - a lit 1/8 dust line passing a normal stone doesn't bend into it and the lamp behind stays dark;
    normal dust beside a split cell of 1/8 stone doesn't bend into it;
  - normal dust (15) powers 1/8 dust across the seam: 14, and 11 three tiny blocks on; 1/8 dust (15)
    powers normal dust: 14, 13; both go dark when their sources are removed;
  - a normal comparator reads the near face of a split cell (an empty 1/8 chest, while a full one sits
    on the far face), and updates when the near chest fills (to the chest's own output); a comparator
    facing a split cell holding a 1/8 redstone block outputs 15; a 1/8 comparator updates when the
    normal chest it reads fills.
- Full server self-test (`scripts/selftest.sh 26.3 fabric` and `... neoforge`, one pass each, base main
  9c84e7a): both phases PASS on both loaders, **919 + 65 checks, zero `selftest FAIL`** (898 + 65 before,
  plus this part's 21); the P2 redstone checks (redstone block ↔ wire both ways, the 2x wire, the tile-seam
  line), P5's pistons and P4's levers and doors stay green.
- Not run: the new checks against the old code (each was designed so the old behaviour fails it: the
  doors and lamps were never told, the dust bent, nothing crossed wire to wire, the comparator read the far
  face / analog 0 and was never told).

## Open

- **5. Repeater side-locking and comparator side inputs across seams** (not built). `SignalGetter.getControlInputSignal` asks only a diode neighbour (locks) or treats markers as plain sources (a 1/8 redstone block as a comparator's side input gives 0, vanilla's redstone-block/dust special cases don't apply). Plan: a RETURN mixin on `DiodeBlock.getAlternateSignal` asking the face cells (or the owner) `getControlInputSignal` in their own level; the repeater's `LOCKED` is only recomputed in `updateShape`, so it needs the shape forwarding of item 6 too.
- **6. Observers and shape updates across seams** (not built). World → fine shape updates aren't forwarded (6.3's port for `updateShape` was never built): a 1/8 observer facing a normal block misses its changes (fine covers are only rewritten when light/opacity/fluid change, `LatticeWorld.writeCover`), and 1/8 dust doesn't reshape when a normal source appears beside it until something next to the dust itself changes. Fine → world shape updates arrive only from the end-of-tick aggregate refresh, so a normal observer facing a split cell can fire a tick late when the fine change happens after the levels ticked. Plan: `LatticeMarkerBlock.updateShape` forwarding — a split cell to its face cells, a cover to its owner when the cover is on the owner's surface toward the change, skipping marker neighbours (structural); start with dust, diodes and observers.
- **7. Spurious updates to quasi-connected 1/8 pistons** — real by reading the code: `Seams.neighborChanged` tells every surface cell of a split cell, whatever side the change came from, so a BUD-powered 1/8 piston on the far face fires. Plan: carry the source position of `CollectingNeighborUpdater$MultiNeighborUpdate` (redirect of `NeighborUpdater.executeUpdate` in `runNext`) and tell only the face toward it; direct `neighborChanged` calls (diode and observer fronts) by finding the diode whose output faces the marker.
- Redstone experiments (feature flag): the experimental wire evaluator tells neighbours with direct `neighborChanged` calls, which don't pass the D330 hook; wire-to-wire (D333) does apply.
- D331's removal fallback may tell the conductors of an air face that had no source.
- Dust connections on the client: markers answer "no connection" there (no `Seams.site`); the server's state is synced, so only a client-side prediction can briefly differ.
- Step-up/step-down dust connections across scales (D332).
