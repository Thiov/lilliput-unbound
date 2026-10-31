# Next session: Gulliver Blocks 2, continue on 26.3 (P3 next)

Paste this as the first message of the next session.

---

Continue Gulliver Blocks 2 ("the Lattice") in
`~/Documents/projects/minecraft-ports/gulliver-blocks` (GitHub
`Thiov/gulliver-blocks`). Push straight to main as Thiov:
`git -c credential.https://github.com.helper= -c 'credential.https://github.com.helper=!f() { test "$1" = get && echo username=Thiov && echo "password=$(/opt/homebrew/bin/gh auth token --user Thiov)"; }; f' push origin main`,
author `git -c user.name="Thiov" -c user.email="50300622+Thiov@users.noreply.github.com" commit ...`,
no Claude/AI attribution in commit messages.

Owner scope (2026-10-31): Minecraft 26.3 only (Fabric + NeoForge); finish P0–P8
there, then the owner play-tests; no intermediate play-tests; no ports (P9)
until the owner says so. Tests and harness exactly as DESIGN.md specifies.
Decide design questions yourself on objective grounds and record them in
DESIGN.md section 20. No game windows during development (dedicated-server
self-tests only). Never enter or store tokens.

Read `docs/DESIGN.md` first: the **Status** section at the top (what is built
and how it is verified), decisions D15–D39 in section 20 (many deviate from
the original text on purpose; D27–D33 are the owner's own changes), the
roadmap in section 22. Build order on 26.3 (D37): P0 ✅, P0b ✅, P2a ✅, P2b ✅
(coarse view; the coarse-light shell of D39 is still open), then **P3**
(Scale Frame, Entity Window, surface properties, Gulliver's ScaleFrame/ItemScale
API contract of 16.1), then P1 (client; needs a game client to verify, so
verify it last or with the owner), P4, P5, P6, P7, P8.

Checks (never two at once; selftest stops the JVMs it started):

```bash
export JAVA_HOME=$HOME/.gradle/jdks/eclipse_adoptium-25-aarch64-os_x.2/jdk-25.0.3+9/Contents/Home
scripts/quickcheck.sh              # 26.3 Fabric + NeoForge builds, JUnit octree tests, mixin check
scripts/selftest.sh 26.3 fabric    # dedicated server: phase place, restart, phase verify
scripts/selftest.sh 26.3 neoforge
```

Facts from P0–P2a worth knowing:
- The octree core (`lattice/octree`) has no Minecraft types and is tested by
  JUnit; game code reaches it through `LatticeWorld` (per world dimension:
  levels, guard, tiles, seams, light, end-of-tick maintenance).
- Trust covers exactly one chunk write (D26, `Trusted.write/begin/chunkWritten`);
  every vanilla reaction is untrusted and passes the guard.
- Fine lattices are tiled (D34): tile = absolute x >> 24, level x = abs −
  tile·2^24 − 2^23; bands are one chunk column per side, inert copies.
- Markers: `opacity`/`light`/`fluid` properties + live shapes, signals,
  comparator output, neighbour forwarding (`seam/Seams`). Fine covers are a
  one-cell shell (D36); the view answers the rest (`LatticeLevel.getBlockState`,
  `rawState` for the stored value).
- The in-game property test finds real bugs (it found both D26 leaks); run it
  after every change to writes or ownership.
- One NeoForge run once lost the seam water across the restart (all flowing
  water missing after reload, source fine); later runs pass. A check before the
  restart now tells whether it happens before or after saving; investigate if
  it recurs.
- 26.3 names: blocks have no codec; `PushReaction.IMMOVEABLE`; wool is
  `Blocks.WOOL.pick(DyeColor)`; `RedstoneWireBlock`; `getLightDampening`;
  permissions via `Permissions.COMMANDS_*`; key codes are SDL.
- Decompiled 26.3 sources: unzip
  `versions/26.3/neoforge/build/moddev/artifacts/minecraft-patched-*-sources.jar`
  into the scratchpad.
