# R12 fishline — the fishing line starts at the tip of a scaled rod (owner's play-test finding; D442–D444)

The owner: "the fishing rod line is always starting at the vanilla height instead of the tip of the scaled fishing
rod." `GB/` = `src/common/java/gulliverblocks/`. Client-only change; no self-test part.

## What was wrong

- Vanilla starts the line at fixed spots made for its own rod (`FishingHookRenderer.getPlayerHandPos`): in third
  person 0.35 to the side, 0.8 forward and 0.45 below the eye (times the vanilla scale attribute), in first person at
  the screen point (0.525, -0.1) of the near plane.
- Lilliput draws a held item by the square-root law on the handling ratio (D285): a 1/8 rod in a normal hand at 0.354
  of a normal rod, a 2x rod at 1.414, about the point the hand holds it at. Nothing moved the line with it; Lilliput's
  fishing renderer mixin only scaled the bobber (D348).
- Gulliver's #37 fishing line (`gulliver.client.FishingLine`, 1.7.0) maps vanilla's start to the holder's size and
  its own held-item factor (classic `1/sqrt(size)`, proportional 1). It assumes a normal rod; with Lilliput the rod is
  drawn otherwise: a 1/8 player's 1/8 rod looks like vanilla's (Lilliput undoes Gulliver's 2.83), but Gulliver's line
  started where a 2.83x rod's tip would be; with Gulliver's proportional look Lilliput still draws a normal rod at
  2.83 (D285 doesn't follow the option), and the line started at a normal-proportion rod's tip.
- The bobber end: vanilla ties the line 0.25 above the hook, the top of a normal bobber (a quad of half size 0.25).
  Lilliput draws a scaled rod's bobber at its size (D348), so a 1/8 bobber's line hung 0.22 blocks above it (nearly two
  body heights of a 1/8 angler) and a 2x bobber's line ended at its middle.

## Fix

- `GB/client/ScaledItems.onLook(body, stack, firstPerson, rightHand)`: what Lilliput draws a held stack at on top of
  the look Gulliver (or vanilla, without Gulliver) gives an item in that hand: its D285 factor with Gulliver's own
  held-item factor undone, the same numbers the drawing uses (1 for a normal item in a normal hand, 0 for one it can't
  hold). `gulliverFirstPersonLook(body)`: Gulliver's own first-person factor (1 without Gulliver or with its
  proportional look).
- `GB/client/ScaledFishingLine` (pure arithmetic, `ScaledFishingLineTest`): third person, vanilla's offset from the
  eye is the hand holding the rod (0.35 to the side, 0.29 forward, 0.85 down; the player model's held-item anchor,
  measured by the station at (0.33..0.38, -0.84..-0.86, 0.27..0.32) as the arm sways, and Gulliver's FishingLine has
  the same numbers) plus the rod's part (0.51 forward, 0.40 up), which becomes `q` times that; first person, the rod is
  drawn about its grip (0.56, -0.52, -0.72 in the hands' view) with the tip 0.4671 up and 0.0836 deeper, seen through
  the hands' 70 degree lens, and the screen point moves as far as the tip does when the rod drawn at `k` (Gulliver's
  factor) is drawn at `k q`.
- `GB/mixin/client/MixinFishingHookRendererR12F`: at the head of vanilla's `getPlayerHandPos` the rod's hand and stack
  (vanilla's `getHoldingArm`) give `q`; the third-person shift goes into the arguments of vanilla's final
  `Vec3.add(x, y, z)`, the first-person shift into `NearPlane.getPointOnPlane(x, y)`. Both are inside vanilla's
  computation, so Gulliver's `@Inject` at the method's return (third person) maps a point whose rod part is already
  the item's, and its `@ModifyArg` on the same `getPointOnPlane` call (first person) adds its own shift: Gulliver's
  part (the body's size and its own held-item factor `k`) and Lilliput's part (`q`, relative to `k`) compose to the
  drawn rod `s k q` about the same hand, in any order of the two mods' injectors (D443).
- The bobber end (D444): the same mixin ties the line on at `0.25 x` the bobber's size above the hook (vanilla's
  `getPosition(..).add(0, 0.25, 0)` in `extractRenderState`) and lowers the line's pose by what vanilla's vertices miss
  (`0.25 (f - 1)` after the bobber's `popPose`), so the rod end stays exactly where it is placed.

## The station (item check, `GB_ITEMCHECK_ONLY=fishing scripts/itemcheck.sh <mc> <loader>`)

`GB/client/ItemCheck.fishingStations`, run at the end of the item check (`scripts/itemcheck.sh`) or alone with
`GB_ITEMCHECK_ONLY=fishing`. For each station the angler (creative, on the ground: a flying player's view is 1.1 times
wider, which moves vanilla's first-person point off its design) holds the rod, casts it on the server (the hook is born
at the rod's scale, D345) and is photographed in first person and from its right side (a third-person camera beside it,
`MixinCameraItemCheckR12F`, 26.x only). Measured, not derived:

- the drawn rod tip: the cast rod model's tip (the sprite's top-right pixel, texels 14..15 x 1..2, mid depth) through
  the whole pose its quads are submitted with (`MixinSubmitNodeCollectionR12F`: the hand, Gulliver's and Lilliput's
  scales, the model's display transform);
- the line's start: where the hook's renderer starts it (`MixinFishingHookRendererR12F`, after vanilla, Gulliver and
  Lilliput), relative to the camera;
- first person: both projected on the screen (the hands' 70 degree lens for the rod, the camera's for the line), in
  pixels of the 1708x960 picture; third person: the difference in the angler's frame (right, up, forward) divided by
  its size, with the hand (the item's anchor) logged too.

The vanilla station (a normal rod in a normal hand) is the reference: vanilla's own line starts a little off its tip
(first person 29.3 px left and 2.9 px down of it; third person 0.07 short). A station passes when its line is off its
rod's tip as vanilla's is: first person within 8 px (4 of an 854 wide window) of vanilla's offset; third person within
`k x` vanilla's miss `+ 0.05 (1 + k)` of a body, `k` the rod's drawn size relative to vanilla's (measured from the
pose), the second term the drawn arm's idle sway (vanilla swings the arm up to 0.05 radians about the shoulder while
the line is placed from the arm at rest; the measured hand moves 0.33..0.39 to the side, -0.86..-0.83 down, 0.27..0.32
forward between stations).

Stations: a normal player with a normal rod (the reference), a 1/8 rod and a 2x rod; with Gulliver on the run
classpath also a 1/8 player with a 1/8 rod and with a normal rod, each in Gulliver's classic and proportional held-item
look (switched in Gulliver's client config by reflection). Pictures: `run/screenshots/itemcheck_fish_*_{first,side}.png`.

## Decisions

| # | Decision | Why |
|---|---|---|
| D442 | **A scaled rod's fishing line starts at the tip of the rod as it is drawn.** Vanilla's start is moved by `q`, what Lilliput draws the rod at on top of the look Gulliver (or vanilla) gives it (`ScaledItems.onLook`, D285 with Gulliver's factor undone), about the point the hand holds the rod at: third person the rod's part of vanilla's offset (0.51 forward, 0.40 up from the hand, times the vanilla scale attribute) becomes `q` times that; first person vanilla's screen point moves as far as the drawn tip does (grip 0.56, -0.52, -0.72, tip 0.4671 up and 0.0836 deeper, 70 degree hands' lens). Vanilla's own miss (the line starts 0.07 of a body short of its rod's tip in third person, 29 px of 1708 left of it in first person) is kept, at the rod's size | the rod is drawn `q` times its look about that point (D285, D260's anchor), so moving the start the same way about the same point keeps it on the tip at every size, with the same small miss vanilla has for its own rod; vanilla's numbers are the hand and tip of its own models (the station measured them: hand (0.33..0.38, -0.86..-0.84, 0.27..0.32) below the eye as the arm sways, tip 0.07 beyond vanilla's start) |
| D443 | **The line's rod part is the item mod's, the body part Gulliver's; Gulliver is not changed.** Lilliput's shift happens inside vanilla's `getPlayerHandPos` (the arguments of its final `Vec3.add` and of `getPointOnPlane`), Gulliver's #37 line maps the finished point afterwards (third person: its return value, linear about the same hand with its own factor; first person: an added screen shift), so they compose to `size x k x q` and neither applies twice, in any injector order, with Gulliver 1.7.0 (released) or without Gulliver. Gulliver's `FishingLine` stays item-blind | the line follows the rod as drawn, and each mod moves it by what it draws: Gulliver draws the body and a normal item's look (its renderers don't read `ItemScale`), Lilliput draws the item's own size on top (and undoes Gulliver's factor). Had Gulliver's line read the `ItemScale` provider (the suggested split), it would assume a draw law its own renderers don't apply: a mod giving items sizes for gameplay only would get a line detached from Gulliver's rod, and Lilliput's look ignores Gulliver's proportional option (D285), so Gulliver's "proportional" law (`item / size`) would miss Lilliput's rod (`sqrt(item / size)`); and Lilliput would need two paths (Gulliver 1.7.0 without it). If Gulliver ever draws held items by item size itself, the rod part moves to Gulliver and `onLook` must become 1 there |
| D444 | **The line is tied on at the top of the bobber as it is drawn** (0.25 x the bobber's size above the hook, D348's bobber size), the rod end unchanged | vanilla ties it 0.25 above the hook, the top of its normal bobber; with D348's scaled bobber a 1/8 bobber's line hung 0.22 above it (nearly two body heights of a 1/8 angler, seen in the station's pictures) and a 2x bobber's line ended at its middle |

## How verified

The station was written first and run on the unfixed code (branch commits e2c815c + 86f96ac in a scratch worktree),
then on the fix (af4fd31, 7c2a6a3). Gulliver: the 1.7.0 release build (`gulliver-1.7.0+fabric-26.3.jar`,
`+neoforge-26.3.jar`, Gulliver main, unchanged). Numbers: first person, how far the line's offset from the drawn tip
is from vanilla's own offset (vanilla: 29.3 px left, 2.9 px down of its tip, in a 1708x960 picture; want <= 8 px);
third person, the line start's distance from the drawn tip in body units (vanilla: 0.074..0.085), want `k x` vanilla's
`+ 0.05 (1 + k)`.

| Station | first person, before | after (Fabric / Fabric + Gulliver / NeoForge + Gulliver) | third person, before | after (Fabric / + Gulliver / NeoForge + Gulliver), want |
|---|---|---|---|---|
| size 1, 1/8 rod (drawn 0.354) | 281.5 px | 0.0 / 0.0 / 0.0 | 0.407 | 0.019 / 0.023 / 0.034, <= 0.10 |
| size 1, 2x rod (1.414) | 161.3 px | 0.0 / 0.0 / 0.0 | 0.404 | 0.134 / 0.135 / 0.138, <= 0.24 |
| size 1/8, 1/8 rod, classic (1) | 624.0 px | — / 0.0 / 0.0 | 1.134 | — / 0.085 / 0.072, <= 0.18 |
| size 1/8, normal rod, classic (2.828) | 0.0 px (Gulliver's line) | — / 0.0 / 0.0 | 0.239 | — / 0.238 / 0.239, <= 0.41 |
| size 1/8, 1/8 rod, proportional (1) | 0.0 px | — / 0.0 / 0.0 | 0.101 | — / 0.107 / 0.101, <= 0.18 |
| size 1/8, normal rod, proportional (2.828) | 624.0 px | — / 0.0 / 0.0 | 1.368 | — / 0.228 / 0.240, <= 0.41 |

(Third-person "before" values from the Fabric runs, Gulliver for the 1/8 rows.) Before: `GULLIVER BLOCKS ITEM CHECK
FAIL` on both runs; after: PASS on 26.3 Fabric without Gulliver, 26.3 Fabric with Gulliver and 26.3 NeoForge with
Gulliver. A 1/8 player's 1/8 rod is drawn and fished exactly like vanilla's (first person 0.0 px off vanilla's
offset, rod at 1.000). Pictures: `docs/status/items/fishline_*.png` (854x480 copies: `vanilla_first/side`,
`before/after_rod8th_side/first`, `before/after_rod2_side`, `before/after_tiny_rod8th_side`, `after_tiny_rod8th_first`,
`before/after_tiny_rod1_prop_side`); every run writes the full set to `versions/26.3/<loader>/run/screenshots/
itemcheck_fish_*.png`. The bobber end (D444) is checked by the pictures: the line ends on the 1/8 bobber and at the top
of the 2x one.

- `scripts/quickcheck.sh`: **OK on all ten targets** (26.3, 26.2, 26.1.2, 1.21.11, 1.21.10, Fabric and NeoForge: build,
  JUnit with the new `ScaledFishingLineTest` (5 tests), mixin checker, remapped jars), commit 7c2a6a3.
- `scripts/selftest.sh 26.3 fabric` (fix commit af4fd31, a scratch worktree): **1233 + 74, 0 failures**. The first run
  under a machine load of about 65 had 1229 + 4: the two R7 "a normal comparator in subtract mode takes a 1/8 ... at its
  side" checks and two R12 redstone comparator/torch checks, the load flake `R12-redstone.md` describes (server code,
  not touched here); the rerun passed.

## Open

- **Gulliver's proportional held-item look isn't followed by Lilliput's held items** (D285 draws `sqrt(item / size)`
  in both looks: a 1/8 player's normal rod is 2.83 times its body's proportion even with "proportional"). The line
  follows what is drawn either way; whether "proportional" should draw items at their true size (D260's law) is the
  owner's call.
- First person, vanilla's start is a fixed point of the screen at the options' field of view while the hands are drawn
  at 70 degrees: with a wider view (flying x1.1, sprinting, speed effects, a field of view other than 70) vanilla's
  line drifts off its rod, and the shifts here and Gulliver's drift with it. Vanilla's behaviour; the station keeps the
  angler on the ground at 70 degrees.
- Third person, the line is placed from the arm at rest; the drawn arm's idle sway moves the tip by up to
  0.05 x (1 + k) of a body (vanilla's own line too).
- The side camera (`MixinCameraItemCheckR12F`) is 26.x only; the station has run on 26.3 only (26.2, 26.1.2 and 1.21.x
  compile and pass the mixin checker; there the pictures would be taken from behind the player).
- NeoForge: in the first NeoForge run the 1/8 creative angler sank into the normal floor on the client (dark pictures,
  the crawling pose; its four third-person stations failed); the rerun passed, with the client 0.08 below the floor
  top where the server had it on the floor (logged by the station). Not a fishing matter (client movement of a 1/8
  body after flying is switched off); not seen on Fabric.
- If Gulliver ever draws held items by `ItemScale` itself, the rod part moves there and `ScaledItems.onLook` must
  become 1 for it (D443). With a Gulliver older than 1.7.0 (no #37 line) the body part is missing as before.
- Other players and mobs: the same code moves any player's line in third person (only the local player was measured);
  mobs don't fish.
