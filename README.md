# Lilliput Unbound — the Lattice

*(formerly Gulliver Blocks; this is its 2.0 rewrite)*

> **Every block, every fluid, every item, at every size — and at your own size,
> the world works exactly like Minecraft.**

Lilliput Unbound lets any block from any mod exist at ⅛, ¼, ½, 2, 4 and 8 times
its size (1/32 to 32 later), next to normal blocks in the same build. It is the
building half of [Gulliver Unbound](https://github.com/Thiov/gulliver), which resizes
players and mobs, and works without it too.

2.0 is a complete rewrite. 1.x imitated small and big blocks by hand; 2.0 runs
each scale as **real vanilla content in a level of its own lattice**, laid over
the world by an ownership octree, so every block, fluid and mod behaves
exactly as it does at normal size. The full design is
[docs/DESIGN.md](docs/DESIGN.md); its [Status](docs/DESIGN.md#status) section
says what is built.

## State

**Phase P0 (foundation) is built** for Minecraft 26.3 on Fabric and NeoForge:
lattice levels per scale, the ownership octree (split, join, coalescing, big
blocks, chipping), the write guard, chunk-ticket mirroring, saving and
reloading, and debug commands. Scaled blocks are not drawn yet (P1), and
the seams between scales (shapes, light, redstone across scales) come with P2.
It is not playable yet.

Debug commands (operators):

| Command | Does |
|---|---|
| `/gulliver_blocks place <lattice> <x y z> <block> [force]` | puts a block of lattice k (−3 = ⅛ … 3 = 8×) into the cell containing the point |
| `/gulliver_blocks remove <lattice> <x y z>` | empties that cell (chips divisible blocks, removes others whole) |
| `/gulliver_blocks owner <lattice> <x y z>` | what owns that cell |
| `/gulliver_blocks verify [radius]` | checks the ownership invariant around you |
| `/gulliver_blocks stats [radius]` | lattice levels, chunks with data, cells around you |

## Building and testing

One shared source tree (`src/common`, `src/fabric`, `src/neoforge`) builds every
target through Gulliver's preprocessor (`gradle/gulliverblocks.gradle`);
each `versions/<mc>/<loader>` is a standalone Gradle build.

```bash
export JAVA_HOME=$HOME/.gradle/jdks/eclipse_adoptium-25-aarch64-os_x.2/jdk-25.0.3+9/Contents/Home
scripts/quickcheck.sh                 # builds all targets, runs the JUnit tests, checks the mixins
scripts/selftest.sh 26.3 fabric       # in-game self-test: two server runs with a restart between
```

Jars land in `versions/<mc>/<loader>/build/libs/`. Never run two builds or
self-tests at once (the self-test stops the JVMs it started).
