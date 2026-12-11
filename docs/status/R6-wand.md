# R6 wand: the Lattice Wand's new look (D360–D364)

Owner, play-test 6: "a redesign for the lattice wand please. Something more simple but cool. Maybe just a
classic black and white magic wand with the 'held' block hovering over that wand." Replaces D304's look
(the wire lattices, the core in the block's map colour, the crystal) and its unbuilt animations. Mechanics
and data are unchanged (D303, D306). `GB/` = `src/common/java/gulliverblocks/`, assets under
`src/common/resources/assets/gulliver_blocks/`.

## What's built

- **The wand** (`models/item/lattice_wand*.json`, `textures/item/lattice_wand.png`): a classic magician's
  wand as a real 3D rod (owner, after the first pictures: "the wand should be 3d though"): one straight rod of
  square 1x1-pixel cross-section, each piece one long element turned -45° about z, so it runs from bottom
  left to top right like the stick, with smooth straight edges from every angle: white end cap (2 px), black
  shaft (12 px), white tip (4 px), 18 px in all, tip end at (14.4, 14.4). Each piece's four sides are four
  shades of its colour, so the square rod reads as 3D in any light. Charged: the tip element is emissive
  (`light_emission` 15). Recharging: the tip is grey, not emissive. The GUI uses a 12 px rod about (6, 6)
  (tip end at 10.2, 10.2) that leaves the icon's top right corner to the block; it reads well at 16 px, so no
  flat sprite. The texture is a palette of opaque swatches (solid render type). Vanilla handheld display
  transforms, except first person. (The first version was a 2-pixel staircase of 1x1x1 pixel cubes, which read
  as a stair-stepped sprite.)
- **The item model type `gulliver_blocks:lattice_wand`** (`GB/client/WandItemModel`, `items/lattice_wand.json`):
  `charged` / `recharging` (any item models; here a `select` on the display context for the GUI wand), `base`
  (display transforms for the floating layer), `sparkle` and `glow` (flat emissive quads). It reads the wand's
  own `WandState` on the client: the loaded block, the dial, `recharging()` (new, shared with the charge bar:
  bonded and below capacity, D306). It adds one layer, first, with its own `SpecialModelRenderer` (`Floating`)
  that draws:
  - **the loaded block** (default state) with its real block model, textures, tints and light emission
    (vanilla `BlockModelResolver` / `BlockModelRenderState`, the enderman's carried-block path), so any
    loadable block works, modded ones too. Above the tip, upright in the world (in first person upright on
    the screen), turning once in 8 s, bobbing ±0.6 px over 3 s;
  - **its size from the dial**, relative to the holder: 4.5 model pixels at the holder's own size (the dial
    unset or at the holder's size), ×1.2 per power of two, between 2 and 8 (`GB/client/WandLook`, unit-tested
    in `WandLookTest`): a normal player sees 2.6 px at 1/8, 3.1 at 1/4, 3.75 at 1/2, 4.5 at 1, 5.4 at 2x,
    6.5 at 4x, 7.8 at 8x; a 1/8 player placing 1/8 blocks sees 4.5. Gulliver's in-between sizes are continuous
    (log2 of the holder's size);
  - **the glow**: a soft 6x6-pixel disc at the tip, turned to the camera, while charged;
  - **the sparkle**: a 7x7-pixel four-point star (drawn at 0.6 in the world), twinkling above the tip of an
    empty wand;
  - **the pulse** on placing: when the volume in a held wand goes down, the block swells by 30 % and the glow
    flares for 8 ticks (client side, per holder and hand).
  - **In the GUI** the icon is static (no per-frame redraw of the item atlas): the short wand and the block
    turned like a vanilla block icon (30°/225°) in the top right corner, 4 icon pixels at the holder's size
    (×1.1 per step, 3.2–4.6), or the sparkle; no glow (on a slot's dark background it read as a smudge).
- **Registered** on NeoForge through `RegisterItemModelsEvent` (`NeoForgeClientModels`), on Fabric through
  `ItemModelsAccessorR6W` (Fabric API has no registry for item model types) from the client entrypoint.
- **Gone**: `WandItem.look()` and `CRYSTAL` (the server no longer writes `custom_model_data` to the wand; old
  wands keep a stale component that nothing reads), `models/item/lattice_wand_full.json`,
  `textures/item/lattice_wand_parts.png`, the D304 wire-lattice model.
- **Item check** (`GB/client/ItemCheck.wandStations`, `scripts/itemcheck.sh`): first person with grass at the
  holder's size and an empty wand; 1/8 stone bricks and a recharging 8x oak log; recharging 1/2 oak leaves and a
  2x poppy (tinted and cross models); an armor stand holding wands (third person), two dropped wands and one in
  an item frame; the hotbar. A probe records what the floating layer drew per display context (block, edge,
  tip state) and the check compares it with `WandLook` (10 checks). The earlier wand shots had the HUD the
  wrong way round (the hotbar picture had none).

## Decisions

| # | Decision | Why |
|---|---|---|
| D360 | The wand's look is its own item model type (`gulliver_blocks:lattice_wand`) drawn on the client from the wand's data: the shaft as plain JSON models chosen by the charge state, the floating block, glow and sparkle by a special renderer layer. Registered by NeoForge's event and, on Fabric, through an accessor. Replaces D304's `custom_model_data` flag and colour. | The floating block depends on the holder (the dial is relative to its size) and on the display context (static in the GUI, upright in the world), which a plain `minecraft:special` renderer doesn't see (it gets only the stack). Nothing cosmetic is written by the server any more. |
| D361 | A classic black wand with a white tip and white end cap, stick-sized, as a real 3D rod: a square 1x1-pixel rod, one long element per piece turned -45° about z, sides in four shades; vanilla handheld display transforms except first person, where the wand is raised and leaning in so its tip sits right of the crosshair at mid height. | The owner wants it 3D: straight smooth edges from every angle (the first pixel-cube staircase read as a sprite); separate elements let the tip glow; with vanilla's first-person pose the tip (and the block above it) is off the right edge of the screen. |
| D362 | The loaded block floats above the tip with its real model and textures, upright, slowly turning and bobbing; 4.5 model pixels at the holder's size, ×1.2 per power of two of the dial relative to the holder, between 2 and 8. | Shows what the wand will place and how big, relative to you; any loadable block, modded too. Picture rounds: 5 px ×1.3 up to 10 put an 8x block over a quarter of the screen; now 8x is about a fifth of the width, right of the crosshair, and every step from 1/8 to 8x is distinct. |
| D363 | In the GUI the icon is static: a shorter wand and the block as a small block icon in the top right corner (4 px, ×1.1 per step, 3.2–4.6), lit like a block icon (the floating layer is the item's first layer). | A readable hotbar icon within the slot; static, so the GUI item atlas caches it (it changes only with the block, dial or charge state). |
| D364 | States: charged, the white tip glows (emissive) with a soft glow; recharging (D306), a grey tip without glow; empty, a faint twinkling sparkle instead of a block; placing, a short pulse (the block swells, the glow flares). | The D306 states at a glance, in daylight and in the dark; the pulse is cheap (the client sees the volume go down). |

## Pictures

`docs/status/items/` (from `scripts/itemcheck.sh 26.3 fabric`):

- `itemcheck_wand_held.png`: first person, grass at the holder's size (charged, white tip) and an empty wand
  (sparkle) in the offhand.
- `itemcheck_wand_held_dial.png`: 1/8 stone bricks (small) and a recharging 8x oak log (grey tip).
- `itemcheck_wand_held_more.png`: recharging 1/2 oak leaves (tinted) and a 2x poppy (cross model).
- `itemcheck_wand_placed.png`: two dropped wands (grass, sparkle), one in an item frame (gold block), an armor
  stand holding a grass wand and a recharging empty one (third person).
- `itemcheck_wand_hud.png`, `itemcheck_wand_hotbar_zoom.png` (hotbar cut out, 3x): grass, empty, empty
  recharging (bar), 1/8 stone bricks, 8x oak log recharging, poppy, glass. The blur is the screenshot's
  upscale of the GUI item atlas on a 2x display, not the icon.

Three picture rounds: the first had the hand hidden (F1 also hides it) and showed that vanilla's first-person
pose puts the tip and the block off the right edge of the screen; the second fixed both (D361) and dropped the
GUI glow; the third shrank the sparkle and the size law (D362). After the owner's "the wand should be 3d
though", a fourth round with the 3D rod (D361); the pictures above are from it (item check PASS, the 10 wand
probes included; same first-person pose, tip and block on screen).

## Checks

- `scripts/quickcheck.sh`: OK on Fabric and NeoForge (build, JUnit with `WandLookTest`, static mixin checker
  with `ItemModelsAccessorR6W`).
- `scripts/itemcheck.sh 26.3 fabric` (with Gulliver 157e76c): **PASS**, the 10 wand probes included;
  `scripts/itemcheck.sh 26.3 neoforge`: **PASS**, the same 10 (the registration differs per loader; the
  pictures look the same).
- `scripts/selftest.sh 26.3 fabric` and `... neoforge`, once each: **no verdict**. Both place phases stopped at
  the same point, 84 ok and 0 FAIL, right after "guard scenarios leave a valid tree": the server watchdog ended
  a 60 s tick spent waiting for chunk loads (Fabric in `SelfTest.propertyRun` → `LatticeWorld.place`, NeoForge
  in `SelfTestR6Effects.verify` → `SelfTest.forceArea`), with the Mac at a load average of about 23 from the
  parallel agents. The wand's server code only lost its `custom_model_data` writes (`WandItem.look`), and the new
  mixin and model registration are client only, so this is not from this branch, but the wand's mechanics
  checks (P4 rest) were not reached: **rerun both on a quieter machine** (or on main b0e6017 to see whether the
  stall is deterministic).

## Open

- The self-tests above need a rerun (no verdict, see Checks).
- The placing pulse is not in the pictures (it lasts 8 ticks after the volume goes down); it is driven by the
  same probe-checked layer but not photographed.
- Glow in the dark: the tip's emission and the glow are not photographed at night (the item check is at noon).
- Flat or invisible loadable blocks float as what they are: carpets and rails as thin plates, redstone dust as
  a dot, glass panes as a post, light and barrier blocks invisible (their block models). No special cases.
- In an item frame the floating block rises above the frame's top right corner (it hovers upright in the world,
  as when dropped); fitting it inside the frame would need the GUI's static layout there.
- Old wands keep a stale `custom_model_data` component from D304 (harmless, nothing reads it).
- DESIGN.md 25.1's "Look (D304)" paragraph and the decisions log (D360–D364) are for the integrator to update
  from the table above. The store text doesn't describe the wand's look, so it is unchanged (its wand line is
  still pre-D303, PLAYTEST-6 "Docs and store text").
