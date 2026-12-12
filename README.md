# Lilliput Unbound

*(formerly Gulliver Blocks; 2.0 is a complete rewrite)*

> **Build at every scale.** Any block, fluid or item, from vanilla or any mod, can
> exist at ⅛, ¼, ½, 2, 4 or 8 times its size, right next to normal blocks in the same
> build — and at whatever size you are, the world works exactly like Minecraft.

Each scale runs as **real vanilla content in a level of its own lattice**, laid over the
world by an ownership octree, so a ⅛ furnace smelts, ⅛ wheat grows, ⅛ redstone runs and
modded machines behave as their mod intends. Scales touch each other: redstone, water,
pistons, light, pressure plates and contact blocks work across sizes. Items, mobs, boats,
carts and projectiles have sizes too, and what you can hold and use depends on your own.
It is the building companion of [Gulliver Unbound](https://github.com/Thiov/gulliver-unbound),
which resizes players and mobs; each works without the other.

The feature list for players is [docs/store/lilliput-unbound.md](docs/store/lilliput-unbound.md)
(it only names what is built and verified). The design is [docs/DESIGN.md](docs/DESIGN.md):
its [Status](docs/DESIGN.md#status) table says what is built, section 20 logs every
decision, section 24 is the start-tiny game being built towards.

## State

**Alpha for Minecraft 26.3, 26.2, 26.1.2, 1.21.11 and 1.21.10, Fabric and NeoForge**, not released yet. The owner play-tests
builds from `_built-jars/lilliput-unbound` (see `docs/PLAYTEST.md`); the latest round's notes
are in [docs/status/](docs/status/) (round 9: `R9-playtest7.md`). Playing small yourself
needs Gulliver Unbound's main branch (its Scale Frame and Item Scale APIs aren't in a
release yet). 26.2 and 26.1.2 are ported (round 10, `docs/status/R10-ports.md`), 1.21.11 and 1.21.10 too (round 11,
`docs/status/R11-ports.md`); 1.21.1 and 1.20.1 follow (`docs/SESSION_PROMPT.md`, "Ports").

Debug commands (operators):

| Command | Does |
|---|---|
| `/gulliver_blocks place <lattice> <x y z> <block> [force]` | puts a block of lattice k (−3 = ⅛ … 3 = 8×) into the cell containing the point |
| `/gulliver_blocks remove <lattice> <x y z>` | empties that cell |
| `/gulliver_blocks owner <lattice> <x y z>` | what owns that cell |
| `/gulliver_blocks verify [radius]` | checks the ownership invariant around you |
| `/gulliver_blocks stats [radius]` | lattice levels, chunks with data, cells around you |

## Building and testing

One shared source tree (`src/common`, `src/fabric`, `src/neoforge`) builds every target
through Gulliver's preprocessor (`gradle/gulliverblocks.gradle`); each
`versions/<mc>/<loader>` is a standalone Gradle build. Gradle runs on JDK 25.

```bash
scripts/quickcheck.sh                 # both loaders: build, JUnit, static mixin checker
scripts/selftest.sh 26.3 fabric       # dedicated server self-test: place, restart, verify
GB_GULLIVER_JAR=/abs/gulliver.jar scripts/playtest.sh 26.3 fabric   # a client drives a real player (sizes 1 and 1/8)
scripts/golden.sh 26.3 fabric         # client golden images
```

The full list of checks (frame prediction, item drawing, compat runs, wider size ranges)
is in `docs/SESSION_PROMPT.md`. Jars land in `versions/<mc>/<loader>/build/libs/`. Never
run two builds or self-tests in one checkout at once (the self-test stops the JVMs it
started).
