<p align="center"><img src="src/common/resources/assets/lilliput_unbound/icon.png" width="128" alt="Lilliput Unbound"></p>

# Lilliput Unbound

**Build at every scale.** Any block, fluid or item, from vanilla or any mod, can exist at ⅛, ¼, ½, 2, 4 or 8 times its size, right next to normal blocks in the same build. Whatever size you are, the world works exactly like Minecraft.

A ⅛ furnace smelts, ⅛ wheat grows, ⅛ redstone runs and ⅛ water flows, because every scale runs as real vanilla in a level of its own, laid over the world. Modded blocks behave the way their mod intends. Scales touch each other: redstone, water, pistons, light, pressure plates and hazards work across sizes, and items, mobs, boats and projectiles have sizes too.

<p align="center"><img src="docs/store-assets/lilliput/readme/01-houses.jpg" width="720" alt="The same house at ⅛, ¼, ½, 1, 2, 4 and 8 times its size in one row, with a normal player standing between the small ones"></p>

Lilliput Unbound is the building companion of [Gulliver Unbound](https://github.com/Thiov/gulliver-unbound), which resizes players and mobs. Each works on its own; together, a ⅛ player lives in a ⅛ world.

## Features

- **Every block at every size**, from ⅛× to 8× (16× and 32× as an experimental option): stone, chests, furnaces, doors, redstone, crops and modded machines.
- **Real Minecraft at every scale**: nothing is faked, each scale runs as vanilla, so every block keeps its own behaviour.
- **Scales touch each other**:
  - Redstone crosses sizes, and a source reaches as far as its own size allows: a ⅛ lever right beside a normal door opens it, one on the far side of a normal block can't. ⅛ dust joins normal dust, comparators read scaled chests, repeaters lock and observers watch across sizes.
  - Water flows across sizes: a normal pond runs into a ⅛ channel dug beside it, and ⅛ water meets the pond at its own surface.
  - Pistons push across sizes, light shines through everything, and pressure plates are pressed by anything heavy enough for them.
- **Your size matters**: you use blocks close to your own size, and you hold and carry items up to 8 times your size. Anything bigger is too heavy to lift. Armor fits only at your own size.
- **Bodies, items and vehicles at scale**: tiny mobs walk, swim and fight like normal ones, just smaller; scaled animals breed true and drop scaled loot. Boats, carts, arrows, potions and fishing rods work at the size of the item that made them, and you ride only a boat, cart or mount of your own size or bigger.
- **Sounds at your size**: a ⅛ player hears ⅛ chests and doors like normal ones, a giant hears them small and quiet.
- **Living tiny worlds**: tiny caves spawn tiny monsters, tiny villagers claim tiny beds and work at tiny workstations, and you can sleep and respawn in a bed of your own size.
- **Conserved matter**: one block is eight blocks one size smaller, never more. Lava and other non-renewable fluids stay non-renewable at every scale.

<p align="center">
<img src="docs/store-assets/lilliput/readme/03-workshop.jpg" width="49%" alt="A ⅛ player beside a ⅛ furnace, crafting table and chest, in front of the same three blocks at normal size">
<img src="docs/store-assets/lilliput/readme/04-redstone.jpg" width="49%" alt="A ⅛ player beside a ⅛ lever whose ⅛ redstone dust runs into normal dust and lights a normal redstone lamp">
</p>

## Getting scaled things

- **Mine at your own size**: scaled blocks drop scaled items.
- **Lattice Wand**: holds blocks as volume. Load it with a stack, set the size with sneak + scroll, and place one block of that size at a time (one normal block makes eight ½ blocks or 512 ⅛ ones). With Gulliver Unbound it also resizes you and mobs. Crafted from one dirt.
- **Gulliver Press**: turns any item stack into the next size up or down at the same volume (1 item ↔ 8 smaller ones).
- **Creative**: the Lilliput Unbound tab lists every block and item at every enabled size.

## Versions

| Minecraft | Fabric | NeoForge | Forge |
|-----------|:------:|:--------:|:-----:|
| 26.3      | ✓ | ✓ | ✓ |
| 26.2      | ✓ | ✓ | ✓ |
| 26.1.2    | ✓ | ✓ | ✓ |
| 1.21.11   | ✓ | ✓ | ✓ |
| 1.21.10   | ✓ | ✓ | ✓ |
| 1.21.1    | ✓ | ✓ | ✓ |
| 1.20.1    | ✓ | ✓ | ✓ |

Current version: **1.0.0** ([changelog](CHANGELOG.md)). Download: [CurseForge](https://www.curseforge.com/projects/1615641).

**Requirements**: Fabric API on Fabric; nothing on NeoForge and Forge. Install on the server and on every client. Optional: [Gulliver Unbound](https://github.com/Thiov/gulliver-unbound) 1.7.0 or newer to play at other sizes yourself, Mod Menu for the settings button on Fabric.

## Configuration and commands

Settings are in game (Mods → Lilliput Unbound) and in `config/lilliput_unbound.json`.

| Command (operators) | Does |
|---|---|
| `/lilliput_unbound place <lattice> <x y z> <block> [force]` | puts a block of lattice k (−3 = ⅛ … 3 = 8×) into the cell containing the point |
| `/lilliput_unbound remove <lattice> <x y z>` | empties that cell |
| `/lilliput_unbound owner <lattice> <x y z>` | what owns that cell |
| `/lilliput_unbound verify [radius]` | checks the ownership invariant around you |
| `/lilliput_unbound stats [radius]` | lattice levels, chunks with data, cells around you |

## Building

One source tree (`src/common`, `src/fabric`, `src/neoforge`, `src/forge`) builds every target through a preprocessor (`gradle/gulliverblocks.gradle`: `//#if MC >= …` blocks, whole-file conditions and `versions/<mc>/remap.txt` renames); each `versions/<mc>/<loader>` folder is a standalone Gradle build. Gradle runs on JDK 25; jars land in `versions/<mc>/<loader>/build/libs/`.

```bash
./gradlew -p versions/26.3/fabric build   # one target
scripts/quickcheck.sh                     # every target: build, unit tests, static mixin checks
scripts/selftest.sh 26.3 fabric           # dedicated-server self-test: place, restart, verify
scripts/golden.sh 26.3 fabric             # client golden images of scaled blocks
scripts/prodserver.sh 1.20.1 forge        # the built jar on a real Forge server
```

The self-test builds stations for every feature in a fresh world, restarts the server and checks them again (more than 1,300 checks). The design, with every decision and the reasons for it, is in [docs/DESIGN.md](docs/DESIGN.md).

## License

Copyright © 2026 Thiov. All rights reserved.
