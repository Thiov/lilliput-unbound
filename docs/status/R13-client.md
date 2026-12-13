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
- **A 1/8 player fell through a bobbing normal boat** on 1.21.1 (found by the player scenario; D469): `Riding.standOnBoats`.

Checks and harness: the proportional stations, the rod's drawn size at each fishing station, the wand-model checks
(`ItemCheck`); the mount stations (`LatticePlayerScenario.Mount`); the fishing probes and the side camera on 1.20.1–1.21.11;
Forge 1.21.1 opens the item check's world from the title screen (quick play runs before its event bus starts: no commands, no
loot modifiers). Three expectations were wrong and now say what vanilla or our own rule does, as exactly as before:

- the 1/8 boat on normal water floats at that water's surface, 8/9 of the block (D422 changed it; R12-water.md says this
  station was not rerun then), not at the full block;
- with Gulliver, a 1/8 body's water height is 0.125 less 0.001 on 1.21.1–1.21.11 too (vanilla's box), as 1.20.1's station had it;
- with Gulliver, 1.21.1 counts a fall without its landing move, as 1.20.1 (D452).

## Decisions

| # | Decision | Why |
|---|---|---|
| D466 | **D442–D444 hold on every version**: 1.21.1 shares the newer versions' mixin, 1.20.1 has the same shifts inside `render`. On 1.20.1 Lilliput also does the body's part of the line, which D443 leaves to Gulliver | Gulliver's line (#37) exists from 1.20.5 on; on 1.20.1 it leaves vanilla's start, 6.5 body lengths off the rod of a 1/8 player. If Gulliver ever adds it there, `lineShift`'s 1.20.1 branch must go back to the rod's part alone |
| D467 | **With Gulliver's `client.heldItemScaling = proportional` a held item is drawn at its true size next to the body** (item size / body size, D260's law), first and third person, without limits; `classic`, and no Gulliver, stay D285's square root. The fishing line follows by itself (`onLook`) | one option for both mods: the player who asks Gulliver for true proportions gets them for scaled items too. No limit is needed: an item more than 8 times its holder isn't held (D310) |
| D468 | **A click on a living mount too small for you does nothing, on both sides.** Pigs and striders answer it as a sneaking click; horses, camels, happy ghasts and nautiluses pass at the point where they would seat you, so food, gear and inventories (asked before) keep working | the client answered `SUCCESS` and swung the arm for a ride the server refuses (D438); boats and carts already refuse on both sides. Sneaking can't stand in for the horse family: it opens their inventory |
| D469 | **The standing tolerance on boats (D440) covers a normal boat under a body of another size, and is never less than one tracking step (1/4096 of a block).** A size-1 body on a normal boat stays vanilla's | a normal boat's tracked height is quantized; as it bobs the client sees it rise 1/4096 at a time, twice a thousandth of a 1/8 body, and vanilla ignores a box the feet are inside |
