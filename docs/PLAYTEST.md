# Lilliput Unbound — play-test guide (2.0.0-alpha, Minecraft 26.3)

This is the owner's play-test after round 4 (2026-12-08). Everything below has passed the automated
checks (build, mixin checker, server self-test on both loaders, golden images), but
most of the client side has never been played by a person. Write down what you see;
screenshots help.

## Install

The jars are in `minecraft-ports/_built-jars/lilliput-unbound/` (built from main at the
commit named in that folder's `BUILD.txt`).

**Fabric**
- Minecraft 26.3, Fabric Loader 0.20.1 or newer
- Fabric API for 26.3 (0.165.0+26.3 or newer)
- `gulliver_blocks-2.0.0-alpha.0+fabric-26.3.jar`
- Optional: Mod Menu for 26.3 (opens the settings screen)

**NeoForge**
- Minecraft 26.3, NeoForge 26.3.0.97 or newer
- `gulliver_blocks-2.0.0-alpha.0+neoforge-26.3.jar`

Optional on both:
- **Gulliver Unbound with the Scale Frame API**: use the Gulliver jars in the same folder
  (`gulliver-1.6.0+scaleframe-eaad5fc+<loader>-26.3.jar`), **not** Gulliver 1.6.0 from
  CurseForge/Modrinth (see "Being small").
- **Sodium** 0.9.4 for 26.3: checked on Fabric this round (golden pictures match), not yet
  on NeoForge. Iris (shaders) was not checked; try it last.
- **Jade** for 26.3: looking at a scaled block should name it (never run in a game yet).
- **JourneyMap** or **Xaero's Minimap**: lattice levels must not show up as extra
  dimensions.
- **Open Parties and Claims**: scaled blocks in someone else's claim can't be broken
  (checked on a server; try it with two players if you can).

Use a **new test world** first; then, once, a copy of an old world that has Gulliver
Blocks 1.x content in it. Play once without any optional mod, then add them.

## Getting scaled blocks

- **Creative tab "Lilliput Unbound"**: the Gulliver Press, the four Chisels, the Lattice
  Wand, then every item at every enabled scale (1/8 … 8 by default).
- **Chisel** (flint 1/2, iron 1/4, diamond 1/8, netherite 1/32 finest cut; by default nothing is finer
  than 1/8): left-click
  knocks a piece out of a block, right-click changes the cut size.
- **Lattice Wand**: use = shrink the block one step into the clicked corner,
  sneak + use = grow, sneak + use in the air = corner preview on/off.
- **Gulliver Press** (powered): presses one item on top per second, 1 → 8 one scale
  smaller, or 8 → 1 one scale bigger; use toggles the mode.
- **Command** (op): `/gulliver_blocks place <scale> <x y z> <block>` where scale is
  −3 = 1/8, −1 = 1/2, 1 = 2x, 3 = 8x (−5 … 5 when enabled). Also
  `/gulliver_blocks remove|owner|verify|stats`.
- **16x, 32x** (experimental): off by default. Settings screen (Mod Menu on Fabric,
  Mods → Lilliput Unbound → Config on NeoForge) or `config/gulliver_blocks.json`:
  `maxLattice` up to 5. Restart the world after changing. They work on the server
  (self-tested) but have never been looked at in a game.
- **1/16, 1/32** (`minLattice` −4/−5): work on the server, but the client can't draw them
  yet. Leave them off for this play-test.

## Being small

Lilliput moves small *bodies* (mobs, items, boats, falling sand) in the lattice's own
frame, so a 1/8 body walks, swims and jumps exactly like a normal body in normal blocks.
For bodies **shrunk by Gulliver Unbound** this needs Gulliver's new Scale Frame API
(Gulliver main, 2026-12-08; not in 1.6.0): use the Gulliver jars from the play-test
folder. Verified automatically: 1/8 and 2x Gulliver-sized **mobs** walk, fall, jump and
swim exactly like normal mobs.

**Players** (after play-test 1, D240): a player shrunk or grown by Gulliver is *not*
moved in the lattice's frame for now, because the client can't follow it yet (that made
you jitter and get stuck). Re-test: at 1/8 and at 8x, walk into, onto and along scaled
blocks, jump on them, swim in 1/8 and 8x water. It should no longer jitter; movement
follows Gulliver's own rules.

## What to check

Tick off, note anything odd with the scale and what you did.

### Seeing (client)
The golden pictures (automatic screenshots compared with normal-size blocks) pass for
plain, crumbling, transparency, improved transparency, an opening chest and night at
1/8, 1/2, 2x and 8x. What they can't cover:
1. Scaled blocks look like normal blocks of their size: textures, lighting, shading; no
   gaps or doubled faces at cell edges, also where scaled blocks touch world blocks.
2. Water and lava at 1/8 and 8x: drawn once (not doubled), flowing, see-through.
3. Light: a 1/8 torch lights its surroundings; 1/8 caves are dark; night with world
   torches beside a scaled build.
4. Glass, ice, stained glass at another scale **in front of and behind** normal glass or
   water, with "Improved Transparency" on and off (the pictures only test one scale at
   a time).
5. Bells, enchanting tables (spinning book), campfires at other scales: animations run.
6. Cracks while mining 2x and 8x blocks and a scaled chest.
7. Walk away and back: scaled blocks don't vanish or pop at the wrong distance.

### Hands (client, never played before)
8. Crosshair on a 1/8, 1/2, 2x and 8x block, next to and in front of world blocks,
   **against the open sky** and at the edge of your reach: the outline is the block's
   own shape at its size; the nearer block wins; an entity behind a lattice block is
   not targeted. (Fixed this round: 2x and 8x blocks couldn't be targeted against the
   sky.)
9. Holding left click on a lattice block: crack grows, block breaks, the next starts
   after a short pause; letting go stops it. Creative: one block per click.
10. Right click: levers, doors, chests of other scales (door swings at once); placing a
    scaled block against a lattice block; eating while looking at a lattice block.
11. Chisel: the outline is the piece; right click changes the cut size (action bar);
    pieces drop at their scale. The five item icons look right.
12. Wand: shrink into the clicked corner, sneak to grow, corner preview.
13. With Gulliver: sleeping in a 1/8 bed as a 1/8 player (falling asleep, lying
    position, waking, respawning there) — see "Being small".
14. On a server **without** Lilliput Unbound the client behaves like vanilla.

### World and life
15. 1/8 farms: wheat grows, water flows in 1/8 channels, redstone at 1/8 and 8x.
16. 1/8 mobs spawn in dark 1/8 caves, 1/8 animals on 1/8 grass; a 1/8 village works
    (villagers sleep in 1/8 beds, take workstations, a golem appears, farmers harvest
    and replant 1/8 wheat, a cat turns up); 1/8 mobs despawn when you walk away (by 1/8
    distances). Not built yet: raids, bees, zombie sieges at 1/8.
17. Explosions next to scaled blocks; pistons pushing scaled blocks.
18. Items: a 1/8 sword in a normal hand (tooltip says what it does), bundles, bows with
    arrows of the right scale, anvil/loom/grindstone refusing mixed scales; a 1/8 and a
    2x shulker box with items inside: place, open, break, pick up, contents keep their
    scale.
19. Nether portal built from 1/8 obsidian leads to the 1/8 nether.

### Settings and old worlds
20. Settings screen: nine rows (two columns if the window is small) with values and
    tooltips, slider stops, Defaults, Done
    writes `config/gulliver_blocks.json`, Cancel doesn't, Esc keeps edits, the note at
    the bottom, the remote-server note, the screen in German and Russian (long rows).
21. A world from Gulliver Blocks 1.x: scaled blocks come back as lattice blocks, items
    become scaled items, nothing is lost.

## Known limits (not bugs to report)

- Since play-test 1 (D240): players shrunk by Gulliver are **not** moved in the lattice's frame
  (the client can't follow it yet); they use Gulliver's own movement. Mobs still are.
- Play-test 1 findings and their state: `docs/status/PLAYTEST-1.md`.
- With Sodium, scaled water is shaded a little differently from normal water.
- Pick block on a scaled block does nothing; F3 shows the lattice position.
- Slab and stair octants can't be chiselled (full cubes only).
- Create and EMI have no Minecraft 26.3 release; no compat for them yet.

## Reporting

For each problem: the number above, scale, loader, what you did, what you expected,
what happened (screenshot or the `latest.log` if it crashed).
