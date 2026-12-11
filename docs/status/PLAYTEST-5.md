# Owner play-test 5 (2026-12-11) — findings and fixes

Build: main 930de75 (the new wand, holding for tinies). Integrator fixes D305–D308.

| # | Report (shortened) | Cause | Fix |
|---|---|---|---|
| 1 | The full wand keeps "charging": an unequip/equip animation over and over | The bond and charges are written to the wand every second; Minecraft took each change for a new item and played the re-equip bob. | **D306**: the wand tells both loaders (FabricItem, IItemExtension) that a change of its own data is the same item: no re-equip, no restart of a block being broken. |
| 2 | It never looks full | The charge bar showed all the time, also when full. | **D306**: the bar shows only while recharging; the full wand's lattice tip is bright and glows (D304). |
| 3 | Scroll to 1/8, sneak + use: it doesn't make you 1/8, even at 16/16 | Sneak + use went one Gulliver step toward the dial (1 → 1/2), and only in the air: looking at a block it placed a block. | **D306**: sneak + use resizes you straight to the dial's size wherever you look, 4 charges per halving or doubling (1 → 1/8: 12), as far as the charges reach; it reads Gulliver's destination size, so a second click during the animation doesn't overshoot. |
| 4 | A tiny breaking a normal dirt got a 1/8 dirt | D247 carried items above a body's handling window at the body's size. | **D307**: carrying follows D301: a body smaller than normal gets items up to normal as they are, bigger ones as normal ones (a tiny breaking normal dirt gets normal dirt, as with Gulliver alone); normal and bigger bodies keep 10.2. |
| 5 | You can't break blocks with the wand | Same as 1: the per-second data change restarted vanilla's breaking (it compares the held stack with its data). | **D306**. |
| 6 | Picking up smaller mobs/players doesn't work | Gulliver checks a carried creature from its own tick by finding its carrier in the creature's level; a creature smaller than normal is in its Scale Frame there, whose level is the lattice level, so Gulliver let go on the next tick. | **D305**: a creature Gulliver carries, or its carrier, isn't framed (Gulliver places it every tick). Scenario: a normal player picks up a 1/4 chicken, on the floor and on 1/2 blocks (was: dropped at once). |
| 7 | The wand's 3D look and paper gliding | Designed in play-test 4 (D304, D301). | **D304** built: a 3D model (pale measuring-rod shaft with ticks, bond band, two nested wire lattices at the tip, a core in the loaded block's colour, a clear crystal when empty; bright and glowing when full). **D308**: Gulliver's new `gulliver.api.ItemScale` (Gulliver 157e76c): paper glides only while it is bigger than its holder. |
| 8 | Build the Press's own look (keep it quick) | | **D309**: 3D block model with an arch and a ram that stamps down for each conversion, hiss, thunk and puff; mode lamp (amethyst shrink, copper grow) lit while powered. |

Checks: server self-test 897 + 65 (938 + 65 with Gulliver) on both loaders; player scenario with
the new stations (pickup, paper); item check with wand pictures (`itemcheck_wand_held.png`).
