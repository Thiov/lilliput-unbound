# Owner play-test 8 (2026-12-12, "Lilliput Test Park", Lilliput bc91ff3 + Gulliver c288869, Fabric 26.3)

Reported after the round-9/10 stop; nothing below is fixed yet. Each needs a self-test or scenario station first.

## Results of the asked tests

- **1/8 lever by the use key: works.** At 1/8 the 1/8 floor lever on the normal stone flips and the normal door opens
  (the video's scripted player was the problem, not the game). Close that open item.
- **Water across scales: broken, both ways.** A 1/8 channel built against a normal pond: the water doesn't join, a gap
  stays between the 1/8 water and the normal water (owner's screenshot). Part 32 shows the coarse-into-fine direction
  (0 of 36 cells); the owner's case is also fine water next to coarse water not merging (DESIGN 6.5: "fine fluid into
  coarse fluid of the same type merges"). Fix both directions.

## Design question (owner decides; ask with a recommendation)

- **Cross-scale reach of redstone.** A 1/8 lever on a normal block opens the normal door beside it (D330), which from
  the 1/8 view is far away. Owner: "shouldn't a lever only open a door if it's right next to it, a 1/8 lever to a 1/8
  door?" Options: (A) keep: redstone is signal (D7), a tiny switch on a big block powers the block like a light switch;
  (B) scale-local: a source reaches only what is within its own scale's neighbourhood (a 1/8 lever powers 1/8
  neighbours; a coarser block only if the source sits on the face cell next to the consumer). The same question covers
  every cross-scale signal (see the owner's follow-up below): buttons, pressure plates (D403 presses only; the plate's output), dust stepping across
  scales (D381), comparators reading scaled containers, observers and repeaters across seams (D370s), pistons driven by
  tiny redstone, lightning rods, sculk across scales (D385). Store text currently claims (A).

**Owner's follow-up (same day):** "why would a tiny be able to control the normal world? That's what tools and the
stick are for": with Gulliver a tiny already uses normal-sized levers, buttons and doors while holding a stick or
another pointy item (Gulliver's pointy-item use privilege, `GulliverEnvoy`/`InteractEventHandler`), so cross-scale
redstone isn't needed for that. Recommendation is now **(B) scale-local** redstone. Confirm with the owner at the start
of the next round, then design which signals stay scale-local (all of the list above) and check the store text, the
self-test stations that assume (A) (R6/R7/R8 redstone parts) and that the stick privilege works on normal blocks with
Lilliput loaded (a scenario station).

## New findings to fix

- **Breeding scaled animals:** what scale is the baby of two 1/8 animals (should be 1/8), and of parents of different
  scales (refuse, or the smaller)? Untested.
- **Drop velocity at scale:** a scaled mob's drops (and other item entities of lattice k) pop with vanilla's world
  velocity, so a 1/8 cow's 1/8 beef jumps eight times too high for its size. Scale the spawn velocity by 2^k (check
  block drops too: D293 covers the hop of block drops).
- **Boats by size (owner rule):** a size-1 player can ride a 1/8 boat; you should only use a boat of your own size or
  bigger (same question for minecarts and other vehicles).
- **Scaled boat collision:** jumping onto a scaled boat jitters and gets stuck on it; you can't get close to a scaled
  boat, its collision/push box is bigger than the boat looks (likely the entity's pushing/collision box or the client's
  prediction of it not scaled).
