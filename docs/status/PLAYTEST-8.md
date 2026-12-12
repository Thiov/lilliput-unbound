# Owner play-test 8 (2026-12-12, "Lilliput Test Park", Lilliput bc91ff3 + Gulliver c288869, Fabric 26.3)

**Done in round 12 (2026-12-12)**: every finding below is fixed with stations (water D422–D425 `R12-water.md`; redstone reach D427–D430, D460 `R12-redstone.md`; breeding, drops, grazing D434–D437 `R12-life.md`; boats D438–D441 `R12-boats.md`); the showcase world is built (`R12-showcase-world.md`, `docs/SHOWCASE-WORLD.md`) and installed in the Prism instance as "Lilliput Showcase".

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
  every cross-scale signal (see the owner's decision below): buttons, pressure plates (D403 presses only; the plate's output), dust stepping across
  scales (D381), comparators reading scaled containers, observers and repeaters across seams (D370s), pistons driven by
  tiny redstone, lightning rods, sculk across scales (D385). Store text currently claims (A).

**Owner's decision (same day, clarified):** cross-scale power stays (a 1/8 lever may still power normal things);
only its **reach** is wrong: "it should need to be right next to it, just like a size 1 lever has to be right next to a
size 1 door". Today a 1/8 lever on a normal block powers that whole block, so it opens a door up to a normal block
(eight 1/8 blocks) away. Rule to design and build: **a source's reach is measured in its own scale** - a 1/8 lever
(button, plate, dust end, torch...) powers a coarser consumer only when it is within its own vanilla reach of it at
1/8, i.e. the source (or the 1/8 block it strongly powers) touches the consumer's face; it no longer powers the whole
coarser block it sits on. Apply to every cross-scale signal in the list above, update the stations that assume the
long reach (R6/R7/R8 redstone parts, the test park's redstone station, the showcase's lever scene) and the store text
("a 1/8 lever on a normal block opens the door beside it").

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

## Owner request: a showcase world

"A PERFECT testing world where I can test and showcase everything, really cool", in survival (cheats on, kits in chests). The round-9 test park (docs/TESTPARK.md)
was put back into the Prism instance at the 99 % stop; build a bigger one next round with `debug/TestPark`: a tiny
village and a 1/8 base in a real landscape, a giant's house (2x/4x furniture), redstone demos with the new reach rule,
water across scales once fixed, a boat lake at several sizes, a farm, an archery range, mob pens at several scales,
a Press workshop and kit chests; check it in a client (screenshots) before installing it.
