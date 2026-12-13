# Lilliput Unbound — play-test guide (2.0.0-alpha, Minecraft 26.3)

**Play-test 7** (after round 6, 2026-12-11) — see the play-test 6 fixes below. **Play-test 2** (after round 5, 2026-12-10). Play-test 1's reports are fixed and checked by a
new automated *player* scenario that walks, jumps, swims and mines like a person
(`docs/status/PLAYTEST-1.md` has each report and what it was). Everything below passed the
automated checks on both loaders (build, mixin checker, server self-test, golden images, the
player scenario, the item check, the frame check). Write down what you see; screenshots help.

## Install

The jars are in `minecraft-ports/_built-jars/lilliput-unbound/` (built from main at the
commit named in that folder's `BUILD.txt`).

**Fabric**
- Minecraft 26.3, Fabric Loader 0.20.1 or newer
- Fabric API for 26.3 (0.165.0+26.3 or newer)
- `lilliput_unbound-2.0.0-alpha.0+fabric-26.3.jar`
- Optional: Mod Menu for 26.3 (opens the settings screen)

**NeoForge**
- Minecraft 26.3, NeoForge 26.3.0.97 or newer
- `lilliput_unbound-2.0.0-alpha.0+neoforge-26.3.jar`

**Also new (round 7):** scaled boats steer smoothly (they couldn't move before: a server bug); a 1/8 skeleton has a 1/8 bow; a normal disc can't go into a 1/8 jukebox (1/8 discs can, and come back 1/8); 1/8 water buckets in 1/8 cauldrons; a 1/8 cake feeds a tiny; a 1/2 cactus pricks a normal player, a 1/8 one doesn't; 1/8 magma burns; 1/8 cobwebs hold tinies only; a 1/8 block placed into grass replaces it; compasses point to 1/8 lodestones; 1/8 repeaters lock against normal ones; 1/8 observers see normal blocks change; explosions and splashes of scaled things have scaled particles.

**The wand (after round 8):** right-clicking the wand in your inventory takes blocks out at the size dial's size (sneak + scroll), not your own — at most the biggest size you can carry (8x you); creative has no limit.

**Also new (round 8):** 1/8 dust steps up and down onto normal blocks and dust; 1/8 slime blocks bounce and 1/8 honey slows tinies; turtle eggs, redstone ore and sculk sensors react across scales; command blocks, structure blocks and jigsaws work at scale (command blocks run in the real world); eyes of ender and shulker bullets at scale; the place sound only when a block was really placed.

**Play-test 6 fixes to try** (`docs/status/PLAYTEST-6.md`; needs the new Gulliver jar from the same folder):
- A crafting table (anvil, loom, ...) in the world opens and stays open without crashing; scaled ender chests, crafters and lecterns stay open; scaled signs can be edited.
- Sounds: a scaled chest's opening sound; a scaled door opened by a lever, button or plate; axe/hoe/bucket on scaled blocks; scaled note blocks by left click; jukebox music at scale; walking on scaled floors sounds like the real block.
- Holding (your rule): items up to 8x your size (1/8 → normal, 1/4 → 2x, 1 → 8x). Bigger ones show red, do nothing, can't be picked up or taken out of chests, and fall out when you shrink (not in creative). Armor and elytra only at your own size.
- Paper and lily pads: as 1/8 only 1/2 or normal paper glides (1/4 doesn't, 2x is too big); as 1/4 normal paper glides.
- Redstone: a 1/8 lever right beside a normal door opens it (since round 12 a source's reach counts in its own scale: a 1/8 lever on a normal block opens the door beside the block only from the block's edge by the door, not from its far side); 1/8 dust next to normal dust carries the signal both ways; 1/8 dust running past a block no longer powers it; comparators next to scaled chests.
- Boats and chest boats at 1/8 on 1/8 or normal water; carts, armor stands, item frames and paintings at their item's scale (they stay on scaled walls); breaking them gives the scaled item back; a 1/8 cow drops 1/8 beef.
- Bows, crossbows, tridents, snowballs, eggs, pearls, potions, fishing rods: the projectile is at its item's scale (a 1/8 arrow flies 1/8 as far).
- 1/8 seeds on normal farmland grow; 1/8 saplings on normal grass; scaled spawners wake up; a 1/8 beacon gives its effect; a 1/8 hopper picks up 1/8 items.
- The wand: a black 3D wand with a white tip and the loaded block floating above it, sized by the dial.
- Gulliver: giants from 4x ignore cactus and berry bushes; the fishing line starts at the rod tip; arrows stuck in a giant stay arrow-sized; "classic small falls" in the settings.

Play-test 5 fixes to try (docs/status/PLAYTEST-5.md): pick up a smaller mob or player (sneak +
right-click with an empty hand); the full wand no longer bobs, breaks blocks normally and loses
its bar when full; scroll the dial to 1/8 and sneak + use anywhere: you become 1/8 in one use (12
charges); a tiny breaking normal dirt gets normal dirt; the wand's new 3D look (its core shows the
loaded block's colour, it glows when full); paper glides a tiny only when the paper is bigger
than the tiny (normal paper yes, 1/8 paper no). This needs the new Gulliver jar (157e76c).

Optional on both:
- **Gulliver Unbound with the Scale Frame API**: use the Gulliver jars in the same folder
  (`gulliver-1.6.0+scaleframe-157e76c+<loader>-26.3.jar`: Scale Frame API plus the ItemScale API for paper), **not** Gulliver 1.6.0 from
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

- **Creative tab "Lilliput Unbound"**: the Gulliver Press, the Lattice Wand, then every item
  at every enabled scale (1/8 … 8 by default). (The Chisels were removed after play-test 2.)
- **Lattice Wand** (recipe: one dirt): a builder's wand. In your inventory, click a stack of simple
  blocks onto it to load them (one block type; it stores the amount as volume), right-click it
  with an empty cursor to take blocks out at your size. Sneak + scroll picks the size it places
  at (starts at your own size). Use on a block: place one at that size (a 2x block takes 8 normal
  blocks' worth, one normal block gives 8 halves or 512 tiny ones). Sneak + use (anywhere): resize
  yourself straight to that size; use on an animal: resize it (both through Gulliver, 4 or 2
  charges per halving or doubling). The wand bonds to you and grows: 16 charges at first, up to 256; recharges 1 every
  10 s at first, up to 1 per second.
- **Gulliver Press** (powered): presses one item on top per second, 1 → 8 one scale
  smaller, or 8 → 1 one scale bigger; use toggles the mode.
- **Command** (op): `/lilliput_unbound place <scale> <x y z> <block>` where scale is
  −3 = 1/8, −1 = 1/2, 1 = 2x, 3 = 8x (−5 … 5 when enabled). Also
  `/lilliput_unbound remove|owner|verify|stats`.
- **16x, 32x** (experimental): off by default. Settings screen (Mod Menu on Fabric,
  Mods → Lilliput Unbound → Config on NeoForge) or `config/lilliput_unbound.json`:
  `maxLattice` up to 5. Restart the world after changing. They work on the server
  (self-tested) but have never been looked at in a game.
- **1/16, 1/32** (`minLattice` −4/−5): work on the server, but the client can't draw them
  yet. Leave them off for this play-test.

## Being small

Lilliput moves small *bodies* (mobs, items, boats, falling sand) in the lattice's own frame, so a
1/8 mob walks, swims and jumps exactly like a normal mob in normal blocks. **Players** resized by
**Gulliver Unbound** keep Gulliver's own movement (tiny and giant speed, jumps, falls, climbing:
after play-test 2, D270); their collision with scaled blocks is exact. The settings have
"Exact movement at scale (players)" (off) for the frame movement of play-test 2. Use the Gulliver
jars from the play-test folder.

To **start tiny**: in a new world, Gulliver asks for your size on the first join; pick **Tiny (1/8)**.
Or `/basesize 0.125` (operator). 1/8, 1/4, 1/2, 2, 4, 8 are exact; other sizes use the nearest of
those and Gulliver's rules for the rest. Players are never framed finer than 1/8 in the Overworld.

## What to check

### First: play-test 1 again, and the start-tiny hour (new in round 5)
A. **Walking into and onto scaled blocks** at size 1, 1/8 and 8: no spazzing, flickering or getting
   stuck (play-test 1 report 1; the scenario measures zero server corrections now).
B. **At size 1, mine a single 1/8 block**: only that block goes (it used to take the whole block of
   1/8 blocks at once), the outline is the 1/8 block, a short crack, the drop is a 1/8 item drawn
   at 1/8. Same with a 1/2 and a 2x block (cracks grow over several ticks).
C. **Start tiny** (Tiny 1/8 in Gulliver's start screen, survival): break a giant tree trunk (it
   goes whole, slowly, and you get one 1/8 log; nothing is carved any more), make 1/8 planks, a
   1/8 crafting table, a 1/8 wooden pickaxe, break stone, a 1/8 furnace, coal and iron from giant
   ores. Cut grass and flowers and kill a chicken: what drops is 1/8 and you can hold it. Say
   whether breaking giant blocks feels right (too slow? too little?). (Design: DESIGN.md section 24.)
D. **Swimming** with Gulliver's movement: at 1/8 in a 1/8 pond (you can swim up to the surface now)
   and in normal water (an ocean to you), at size 1 in 8x water, at 8x in normal water (ankle deep).
   Swim out over a pond's rim; fall into a 1/8 pond; stay under until your air runs out.
F. **Sounds and particles**: mining and breaking scaled blocks clicks, cracks and bursts like normal
   blocks (quieter and higher for small blocks, deep for big ones; at 1/8 your own-size blocks sound
   normal). Placing scaled water with a bucket shows only the scaled water.
E. **Items at their scale**: drops of 1/8, 1/2, 2x items lie at their size; held items look normal
   when the item is your size (a 1/8 sword at 1/8) and tiny or huge otherwise; the inventory shows
   a small scale badge (½ ¼ ⅛ 2 4 8; can be turned off in the settings).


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
11. (Chisels removed.)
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
    writes `config/lilliput_unbound.json`, Cancel doesn't, Esc keeps edits, the note at
    the bottom, the remote-server note, the screen in German and Russian (long rows).
21. A world from Lilliput Unbound 1.x: scaled blocks come back as lattice blocks, items
    become scaled items, nothing is lost.

## Known limits (not bugs to report)

- Water surfaces: in water of another scale you float a little higher than the drawn surface
  (about one body height for a tiny in normal water, ~0.9 blocks for a normal player in 8x water).
  Known, next round.
- A normal player holding a 1/8 item sees it tiny and mostly below the screen edge (it is drawn at
  its true size).
- Vehicles (boats, minecarts) ridden by a framed player are not predicted on the client yet; under
  1/8 water the fog is still the world's.
- With Sodium, scaled water is shaded a little differently from normal water.
- Pick block on a scaled block does nothing; F3 shows the lattice position.
- 1/16 and 1/32 can't be drawn by the client yet; leave them off.
- Create and EMI have no Minecraft 26.3 release; no compat for them yet.
