# R5 items — status (2026-12-10)

Round 5, package "R5 items" (decisions D260–D269): scaled items drawn at
their scale (dropped, held in first and third person, by players and mobs,
offhand too), the inventory scale badge, and play-test 1's reports 3 ("the
dropped item shows at normal size and with a wrong-looking texture") and 5
("items and blocks held in the hand are not scaled"). Minecraft 26.3,
Fabric and NeoForge. Nothing on the client read the item scale before.

## Done

### 1. One factor per item render state (D260)

26.3 draws every item through an `ItemStackRenderState` that
`ItemModelResolver.updateForTopItem` fills (held, dropped, framed, on a
shelf, in the GUI) and `ItemStackRenderState.submit` draws. The size is
decided once, when the state is filled, from the stack's scale, the display
context and the owner (`client/ScaledItems.factor`), stored on the state
(`MixinItemStackRenderStateR5`, reset by `clear`) and applied at `submit`:
the whole item is scaled about the point vanilla anchors it at (the hand,
the frame's centre) before the model's display transform, inside its own
pose scope.

| Owner / context | Drawn at (relative to vanilla) |
|---|---|
| GUI (slots, tooltips) | 1 (the badge shows the scale) |
| an item entity (a drop) | 1 here; the drop's renderer scales the whole drop, below |
| a body (`LivingEntity`), any context: hands (1st and 3rd person, main and offhand), head, a fox's mouth | `item size / body size` (`Bodies.size`: Gulliver's continuous size, 1 without Gulliver) |
| anything else: item frames, display entities, thrown items, fireworks, shelves | the item's size 2^k |

So a 1/8 player's 1/8 sword is drawn exactly like a normal sword in a normal
hand; a normal player holds a 1/8 block as a tiny block; a 1/8 player's
normal item would be 8x (r = 8 can't be held by the laws); a normal armor
stand (a body of size 1) holds a 1/8 sword as a tiny sword; an item frame
shows a 1/8 item at 1/8.

Dropped items (`MixinItemEntityRendererR5`): the whole drop is scaled by
2^k about the entity's position, after vanilla's `pushPose`, so the model,
the hover above the ground, the bob, the spin and the spread of a stack's
copies all shrink together; the shadow radius too
(`MixinEntityRendererShadowR5`, the size is put on the state before the
shadow is extracted). This matches the item entity's box, which the frame
already scales by 2^k on both sides (`ScaleFrame.bodyDimensions`, D110).

### 2. Gulliver's own held-item factor is undone (D261)

Gulliver (1.6.0+scaleframe) draws held items its "classic" way unless its
client option `heldItemScaling` is "proportional": first person
`clamp(1/sqrt(size), 0.35, 2.83)` (`MixinFirstPersonHandsAndItemsRenderer`,
a redirect of the item's `submit`), third person `1/sqrt(size)` on top of
the size-scaled model (`MixinItemInHandLayer`, after the hand bone). It
assumes every item is a normal item; with item scales that would
double-scale (a 1/8 player's 1/8 sword at 2.83x). Gulliver Blocks divides
it back out: first person when the state is filled (the local player's
`VisualSize.of`), third person per arm as it is drawn
(`MixinItemInHandLayerR5`, from the size Gulliver put on the humanoid
render state). Gulliver is read by reflection (`ScaledItems`: its config's
`proportionalHeldItems()`, `VisualSize.of/heldItemScale`,
`IGlideRenderState.gulliver$getSizeMultiplier`); if any of it is missing a
warning is logged and nothing is undone. In "proportional" mode Gulliver
adds nothing and nothing is undone. Unit test: `ItemDrawLawTest
.undoingGulliverLeavesTheTrueSize` (every size, both persons).

### 3. Inventory badge (D262)

`MixinGuiGraphicsExtractorR5` draws the badge at the end of
`itemDecorations`, so every slot gets it (hotbar, inventories, containers,
creative tabs, bundle tooltips). Lower-left corner, in the count's row:
½ ¼ ⅛ in aqua, 2 4 8 in gold (both read apart from the white count and
from each other at a glance), drop shadow; the glyphs are in vanilla's
`nonlatin_european` bitmap font, so they are crisp. The experimental scales
(1/16, 1/32, 16, 32) are drawn at half size so they fit beside a count.
Config switch `scaleBadges` (client, default on) in `GBConfig` and on the
settings screen, with texts in all 15 languages.

### 4. Bundle tooltip (D263)

A scaled bundle stores its contents without the scale component (the bundle
defines it, 10.4, D29), so its tooltip showed them unmarked.
`MixinBundleItemTooltipR5` gives the tooltip a copy of the contents stamped
with the bundle's scale (keeping the selected item,
`BundleContentsInvokerR5`); display only, never stored.

### 5. Play-test 1, report 3: the "wrong-looking texture" (D264)

Reproduced in the item check on both loaders (steps "mined" and
"chipped"): a lone 1/2 cobblestone and one 1/2 piece of a world cell of
eight, mined in survival through the lattice (`Hands.destroy`, what a hit on
the 1/2 block does) with a 1/2 wooden pickaxe.

**Not a texture, model or light fault.** Each drops exactly one item, and it
is the right one: `minecraft:cobblestone` with `gulliver_blocks:scale=-1`,
exported into the world, the component synced to the client, item model
`minecraft:cobblestone`, drawn with sky light 15 (also when it lies inside
the split cell, whose marker has opacity 0 once a piece is gone). Drawn the
vanilla way (`ScaledItems.enabled = false`, pictures `*_vanilla`) it is a
normal drop: a quarter-block cube, half the edge of the 1/2 block it came
from, sitting in a notch of 1/2 pieces whose texture is half as dense (16
texels per 1/2 block against 16 per 1/4 block): a different-looking, finer
stone. That size mismatch is what report 3 describes; drawn at 1/2 now, the
drop relates to the 1/2 pieces exactly as a vanilla drop to vanilla blocks
(`docs/status/items/itemcheck_chipped.png` against
`itemcheck_chipped_vanilla.png`). If play-test 2 still shows something off,
the checklist item stays (a picture of it would settle it).

Seen on the way (not this package's, for P4 / report 4): a split cell's
world marker broken directly (`ServerPlayerGameMode.destroyBlock`, i.e.
creative, where markers break instantly although they have strength -1)
removes the whole cell with all its pieces and drops nothing for them, and
the client's break particles of a marker use its particle texture
`minecraft:item/barrier`. In survival the marker can't be mined (strength
-1), so this needs targeting to miss the lattice in creative.

## How verified

- `scripts/quickcheck.sh` (both loaders: build, JUnit incl. the new
  `ItemDrawLawTest`, static mixin checker): OK.
- `scripts/selftest.sh 26.3 fabric` / `neoforge`: PASS, 894 + 65 checks,
  0 failures each (no server code changed; client mixins don't load there).
- `scripts/golden.sh 26.3 fabric` / `neoforge`: PASS on both loaders (65 client checks each, unchanged).
- New client check `scripts/itemcheck.sh 26.3 <loader>` (gradle
  `-Pitemcheck`, `-Dgulliver_blocks.itemcheck=true`; code in
  `client/ItemCheck.java` and two `R5`-suffixed mixins, kept apart so it can
  be folded into the player-scenario harness). It runs with Gulliver
  1.6.0+scaleframe on the classpath (`GB_GULLIVER_JAR`, default: the
  loader's jar in `_built-jars/lilliput-unbound`; `none` skips the
  size-1/8 steps), closes Gulliver's "Choose Your Size" screen, and asserts:
  PASS on both loaders, 32 checks each:
  - drops of k = 1, 0, -1, -3 are drawn at 2, 1, 0.5, 0.125 with shadows
    0.3, 0.15, 0.075, 0.01875; in the picture their heights are
    175 : 76 : 40 : 10 px (2.30, 0.53, 0.13 x the normal one), and drawn the
    vanilla way all four are alike (76, 75, 80, 77 px);
  - size 1, first person: 1/8 block in the main hand at 0.125, 1/2 block in
    the offhand at 0.5, a normal block and a normal sword at 1; third person
    1/8 block at 0.125, normal sword at 1;
  - size 1/8 (Gulliver `/basesize 0.125`, drawn size 0.125), 1/8 sword: first
    person ours 0.3536 x Gulliver's 2.8284 = 1; third person model 0.125 x
    Gulliver's 2.8284 x ours 0.3536 = 0.125 (the sword's own size); the
    first-person picture's hand region differs from the size-1 player's
    normal sword in 0.00 % of its pixels;
  - badges drawn for every non-zero scale of the hotbar (-4..4), none with
    `scaleBadges` off; a 1/8 bundle's tooltip shows its contents at 1/8;
  - the mined drops (item 5) are 1/2 cobblestone on server and client and
    drawn at 0.5.

  Pictures (Fabric run, NeoForge looks the same) in `docs/status/items/`:
  `itemcheck_drops.png` (2x, 1, 1/2, 1/8 from right to left) and
  `_drops_vanilla`, `_held_tiny` (size 1: 1/8 block right, 1/2 block left),
  `_third` (1/8 block in the right hand, normal sword in the left),
  `_sword_normal` / `_sword_tiny_at_tiny` (identical hands), `_third_tiny`,
  `_hotbar` (badges ⅛ ¼ ½ · 2 4 8 1/16 16), `_chipped` / `_chipped_vanilla`.
  Every run writes the full set to
  `versions/26.3/<loader>/run/screenshots/itemcheck_*.png`.

## Decisions

| # | Decision | Why |
|---|---|---|
| D260 | Item draw size is one factor per `ItemStackRenderState`, set in `ItemModelResolver.updateForTopItem` from (stack scale, context, owner) and applied at `submit` about vanilla's anchor; GUI 1; bodies `item/body`; drops scaled as a whole in `ItemEntityRenderer` (model, hover, bob, copies, shadow); everything else 2^k | one injection point sees every item fill with its owner (held, dropped, framed, displayed, worn), so mobs, armor stands, offhands, item frames and display entities need no code of their own; scaling the drop as a whole keeps the bob and hover in proportion to the item entity's box (D110) |
| D261 | Gulliver's classic held-item factor is divided back out (first person at fill time, third person per arm from the render state), read by reflection | held items must be at their true size (10.1), Gulliver's factor assumes normal items and would double-scale; Gulliver has no item-scale hook yet (16.1's `gulliver.api.ItemScale` isn't built), and Gulliver Blocks must not change Gulliver's config |
| D262 | Badge: lower-left, count row, aqua for finer / gold for coarser, full-size glyph for ½ ¼ ⅛ 2 4 8, half size for 1/16 1/32 16 32; client switch `scaleBadges` (default on) | colour separates "8" (badge) from "8" (count) and ⅛ from 8; the experimental marks are 2–4 glyphs and would collide with a count at full size |
| D263 | A scaled bundle's tooltip shows its contents stamped with the bundle's scale (display copy, selected item kept) | contents carry no scale (D29); the player must see what scale they are |
| D264 | Play-test 1 report 3 is the missing scale, not a texture fault; no item, model or light change | the reproduction drops the right stamped item with its own model in full light; the only difference from the expected look was its size (D260 fixes it) |
| D265 | `scripts/itemcheck.sh` / `-Pitemcheck` / `client/ItemCheck`: an unattended client check of item drawing with pass/fail numbers and pictures, Gulliver on the classpath by default | the golden harness photographs blocks only; held and dropped items need a player, a hotbar and a resized body, and the numbers (applied scales, picture heights, an identical hand) make it decide by itself |

## Open

- Gulliver should own its half (DESIGN 16.1): read an item-scale provider
  and skip its classic factor for scaled items; then `ScaledItems`'
  reflection and the undo go away. Until then a Gulliver release that
  renames `VisualSize`, `GulliverConfig.client` or
  `IGlideRenderState.gulliver$getSizeMultiplier` makes Gulliver Blocks log a
  warning and items double-scale again (itemcheck's size-1/8 steps catch it).
- During Gulliver's half-second resize animation the held item follows the
  logical size, not the drawn one (a short mismatch, then exact).
- First person, a much smaller item sits where the centre of vanilla's item
  would be, at the lower edge of the screen (`itemcheck_held_tiny.png`: a
  normal player's 1/8 block is mostly below the edge). That is the rule
  ("relative to vanilla's hand transform"), but a player may barely see it;
  drawing the bare arm under small items or lifting them into view would be
  a design change (owner's call).
- First-person maps (not an `ItemStackRenderState`) are not scaled.

## Files

New: `client/ItemDrawLaw` (pure arithmetic), `client/ScaledItems`,
`client/ItemCheck`, mixins `mixin/client/*R5` (`MixinItemModelResolverR5`,
`MixinItemStackRenderStateR5`, `MixinItemEntityRendererR5`,
`MixinItemEntityRenderStateR5`, `MixinEntityRendererShadowR5`,
`MixinItemInHandLayerR5`, `MixinGuiGraphicsExtractorR5`,
`MixinBundleItemTooltipR5`, `BundleContentsInvokerR5`,
`MixinQuickPlayItemCheckR5`, `MixinMinecraftItemCheckR5`; all client-only,
registered by the generated mixin config), `scripts/itemcheck.sh`,
`src/test/.../client/ItemDrawLawTest`, `docs/status/items/*.png`.

Shared files changed (small): `GBConfig` (field + option `scaleBadges`),
`GBConfigTest` (its default), the 15 lang files (two keys each),
`versions/26.3/{fabric,neoforge}/build.gradle` (`-Pitemcheck`, two lines
each).
