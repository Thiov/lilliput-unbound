# R4 things: bundles, ammo window, stations, shulker boxes (status)

Round 4, 2026-12-08. Minecraft 26.3, Fabric and NeoForge. Branch
`worktree-agent-a3c4b7308af92385e`, from main 078ce65. Decisions D210–D219,
self-test part index 11 (`debug/SelfTestP6Rest`, area origin 4096 + 2048·11).

## Done

1. **Self-tests for round 3's untested item code (D156–D158).** New part
   `SelfTestP6Rest` ("R4 things", registered last in `SelfTestPart.ALL`), all
   on a real connectionless `ServerPlayer`:
   - **Bundles**, through real menu clicks (`AbstractContainerMenu.clicked`,
     so `BundleItem.overrideOtherStackedOnMe` / `overrideStackedOnOther` and
     `BundleContents.Mutable` run as in play): a ⅛ bundle takes 32 ⅛ diamonds
     and stores them without the scale, is then half full (a stack is a
     stack at its own scale), refuses normal diamonds and ¼ emeralds, takes
     32 of 40 more and leaves the other 8 still ⅛, gives 64 ⅛ diamonds back
     on a right click; picked onto a slot it leaves normal gold and takes ⅛
     gold; the first use tick throws its gold out as ⅛ gold; a normal bundle
     refuses ⅛ diamonds and holds normal ones as vanilla; a ¼ bundle of 6
     ingots presses into eight ⅛ bundles of 6; a destroyed ¼ bundle item
     spills 6 ¼ ingots.
   - **Ammo window**, through `Player.getProjectile`: a normal bow finds
     nothing in ⅛ or ¼ arrows, takes ½, 2x and normal arrows lying behind
     them, passes over ⅛ arrows in the other hand; a ⅛ bow takes ⅛, then ¼,
     never normal arrows; crossbows the same; creative gives a ⅛ bow a ⅛
     arrow. A real shot (`ItemStack.releaseUsing`) with ⅛ arrows in front of
     ½ arrows shoots one arrow and uses up a ½ one.
   - **Stations**, through their real menus: loom (⅛ banner + ⅛ dye gives a
     ⅛ patterned banner; with normal dye nothing, whichever pattern is
     picked; normal + normal vanilla), grindstone (two worn ⅛ swords combine
     into a ⅛ sword; ⅛ + normal nothing; normal vanilla), cartography table
     (⅛ map + ⅛ paper; not with normal paper; normal vanilla), anvil (⅛
     sword mended with a ⅛ diamond; not with a normal diamond or a normal
     sword; renaming a ⅛ sword alone keeps it ⅛; normal vanilla).
   **Result: the round-3 code passed every one of these checks unchanged.**
   The two fixes below are for gaps the new tests around them showed.
2. **Shulker boxes (10.4, 12.3).** Placing, breaking and the item form
   already followed from the block-entity boundary and the exporter; what was
   missing was the menu slot (fix 1 below). Tested: a ⅛ and a 2x shulker box
   item with contents are placed by hand (`Hands.place`) as ⅛ / 2x shulker
   boxes whose block entities hold the contents unstamped; the ⅛ box's menu
   shows them as ⅛, refuses normal redstone (by `mayPlace` and by click) and
   stores ⅛ redstone unstamped; broken by hand (`Hands.breakBlock`) each
   drops one box item of its scale (⅛, 2x) with its contents in the
   `container` component, unstamped inside; destroying those item entities
   spills 3 ⅛ gold ingots and 4 2x iron ingots; the box left standing holds
   its 5 diamonds, 2 emeralds and 7 redstone after the restart, is broken
   then and drops a ⅛ box item with the three stacks. A normal shulker box
   in the world refuses a ⅛ diamond in its menu. A ⅛ box item's tooltip
   (`ItemStack.getTooltipLines`, called on the server) has the contents
   lines and the scale line.

## Bugs found and fixed

1. **Shulker box and brewing stand menus ignored the boundary.**
   `ShulkerBoxSlot` and `BrewingStandMenu`'s three slot classes override
   `Slot.mayPlace` without calling it, so `MixinSlotBoundary` never ran for
   them: a normal shulker box took ⅛ items, and a ⅛ shulker box took normal
   items and stored them unstamped, i.e. turned a normal diamond into a ⅛
   one. New `Boundary.slotTakes`, `MixinShulkerBoxSlot`,
   `MixinBrewingStandSlots` (D212). This was listed under "Left" in P6.md.
2. **Grindstone experience ignored the item's scale**: one enchanted sword
   pressed into 512 ⅛ swords gave 512 times its experience. New
   `Containers.grindstoneXp` and `MixinGrindstoneResultSlot` (D213); tested
   with Sharpness V swords: normal gives vanilla's orb, ⅛ at most 1 point,
   2x eight times as much. This was listed as open in round 3.

No bug in round 3's bundle, ammo or station code.

## Decisions

| # | Decision | Reason |
|---|---|---|
| D210 | A bundle's fullness is vanilla's at the bundle's own scale (64 ⅛ diamonds fill a ⅛ bundle); items of any other scale are refused, there is no volume fraction for smaller items in a bigger bundle | 12.3: a container holds exactly its own scale and stack sizes stay vanilla; crossing scales is the Press's job, and a pressed bundle keeps its contents (D156) |
| D211 | A shulker box item keeps its contents in vanilla's `container` component without scale components; the box's scale is theirs, as a block (the lattice it stands in), as an item (its stamp) and when it spills (D156's hook). Nothing new is stored. The tooltip lists the contents as vanilla does, followed by the box's scale line, which applies to them | 10.4; one rule for block and item form means placing and breaking copy the component unchanged, and the Press conserves matter |
| D212 | Slot classes that override `Slot.mayPlace` without calling it get the boundary rule one by one through `Boundary.slotTakes` (view of a lattice block entity: its lattice's scale; block entity in the world: scale 0; any other container: no rule): `ShulkerBoxSlot` and the brewing stand's three slots now, the furnace fuel slot already | there is no common call site below `mayPlace`; a loose container (client menus, the beacon's payment slot) has no lattice to check against |
| D213 | Grindstone experience is vanilla's × 8^(k − j) for an item of lattice k at a grindstone in lattice j, rounded stochastically, hooked in the result slot's `getExperienceAmount` (an anonymous class, `GrindstoneMenu$4` on both loaders) | XP is volume (8.1, D72); the orb's export out of lattice j multiplies by 8^j, so the product is 8^k; without it the Press multiplies experience |
| D214 | The part's checks that look for entities run from tick 20, and bundle clicks go through a `ChestMenu` on a loose container set as the player's open menu | entities added to chunks forced in the same tick can't be queried yet; `InventoryMenu.slotsChanged` sends a packet and needs a connection |
| D215 | The real bow shot checks which arrows are used up, not the flying arrow's scale | the projectile entity's own scale (10.2 "its own scale = the ammo's scale") is not built yet and belongs to frames |

D216–D219 are unused.

## How verified

All in this worktree, on the final code of the commit:

| Run | Place (ok / FAIL) | Verify (ok / FAIL) | Result |
|---|---|---|---|
| `scripts/quickcheck.sh` | | | OK 26.3/fabric, OK 26.3/neoforge (build, JUnit, mixin checker) |
| `scripts/selftest.sh 26.3 neoforge` | 860 / 0 | 61 / 0 | PASS, PASS |
| `scripts/selftest.sh 26.3 fabric` | 860 / 0 | 61 / 0 | PASS, PASS |

Baseline 800 + 58; this part adds 60 place and 3 verify checks. Each loader
ran once on the final code. Earlier Fabric runs of the same day: one crash
(the inventory menu needs a connection, D214), one with 6 failures that
were all the test's own timing (D214), one green at 859 + 61 before the
brewing stand check was added. The quickcheck above ran before the last two
self-test runs on the same sources (the self-test runs rebuild them).
Not run: `GB_SELFTEST_MIN_LATTICE=-5`, any client.

The mixin checker does not check mixins that name their targets as strings
(`MixinBrewingStandSlots`, `MixinGrindstoneResultSlot`); they are verified
by the self-test's checks passing on both loaders.

## Shared files touched outside the items area

- `debug/SelfTestPart.java`: one line added to `ALL` (and a comma on the
  line before it). The other round-4 parts add lines there too: keep all.

## Open

- The inventory badge, and the bundle's tooltip picture and selected item,
  which draw the contents without a scale mark (client work).
- Projectile entities carry no scale of their own; mobs' ammo is not
  filtered (only `Player.getProjectile`).
- Enchanting table: an item and lapis of different scales are not refused.
- Bundle contents changed outside `BundleItem`'s handlers (commands, loot
  functions, `copyWithContents`) pass no boundary.
- Slots of modded menus that override `mayPlace` without calling it; the
  beacon's payment slot (a loose container, the item is consumed).
- On NeoForge a `GrindstoneEvent` that sets its own experience is not scaled.
- Recipe book / viewers (11.3), leads' fit, stew effect durations: as in P6.md.
