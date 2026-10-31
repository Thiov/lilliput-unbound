# Next session: Gulliver Blocks 2, phase P1 ("See it")

Paste this as the first message of the next session.

---

Continue Gulliver Blocks 2 ("the Lattice") in
`~/Documents/projects/minecraft-ports/gulliver-blocks` (GitHub
`Thiov/gulliver-blocks`, push as Thiov straight to main, no AI attribution in
commits). Read `docs/DESIGN.md` first: the **Status** section at the top says
what P0 built and how it is verified, section 20 holds the decisions D15–D25
P0 added (several deviate from the original text on purpose), section 22 is
the roadmap. Owner rules: decide design questions yourself on objective
grounds and write the reasoning into DESIGN.md; no game windows during
development except owner play-tests; never enter or store tokens.

Build and checks (never two at once):

```bash
export JAVA_HOME=$HOME/.gradle/jdks/eclipse_adoptium-25-aarch64-os_x.2/jdk-25.0.3+9/Contents/Home
scripts/quickcheck.sh              # 26.3 Fabric + NeoForge, JUnit octree tests, mixin check
scripts/selftest.sh 26.3 fabric    # server self-test, phase place + restart + phase verify
scripts/selftest.sh 26.3 neoforge
```

**Task: build P1 "See it"** (DESIGN.md 14, 15): client lattice levels,
lattice chunk packets (server-side tracking of lattice chunks with data within
each player's view distance, sending vanilla chunk data for the lattice level,
section/block/block-entity updates, forget), `LatticeSectionCompiler` running
vanilla's block and fluid renderers against a lattice render region, drawing
with the per-lattice transform (`translate · scale(2^k)`, remember the
vertical offset of D16: level y = absolute y − yOffset), block-entity
renderers with the lattice pose, culling inside a lattice (cross-lattice
culling needs P2's occlusion properties), outline and crumbling of lattice
blocks. Exit criterion: golden images — headless client screenshots of
reference scenes at each scale equal vanilla scaled (use Gulliver's client
self-test and screenshot marker approach, `Thiov/gulliver`
`src/common/java/gulliver/client/ClientShowcase.java` and
`scripts/selftest.sh` client mode; read the screenshots yourself). Keep every
step building and verified, extend the self-test (add a client phase), update
the Status section and decisions, commit and push after each verified step.

P0 facts worth knowing before touching anything:
- The octree core (`lattice/octree`) has no Minecraft types and is tested by
  JUnit on every build; game code reaches it through `LatticeWorld`.
- Trust is per write: `Trusted.write(level, pos, …)` covers exactly that block;
  whatever vanilla does in reaction passes the guard. (The first version
  trusted whole operations and the in-game property test caught covers left
  without an owner.)
- Fine lattices still see coarser content as air (no view function before P2),
  so seams behave oddly until then; that is expected, not a P1 bug.
- 26.3: blocks have no codec; `PushReaction.IMMOVEABLE`; wool is
  `Blocks.WOOL.pick(DyeColor)`; permissions via `Permissions.COMMANDS_*`;
  key codes are SDL (`InputConstants.KEY_*`), never raw GLFW ints.
- Decompiled 26.3 sources: `versions/26.3/neoforge/build/moddev/artifacts/minecraft-patched-*-sources.jar`
  (NeoForge-patched; unzip into the scratchpad to read).
