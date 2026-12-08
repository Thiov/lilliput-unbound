# Next session: Lilliput Unbound (Gulliver Blocks 2) on 26.3, finish P1–P8 (round 3)

Paste this as the first message of the next session.

---

Continue Lilliput Unbound (formerly Gulliver Blocks 2, "the Lattice"; mod id stays `gulliver_blocks`) in
`~/Documents/projects/minecraft-ports/gulliver-blocks` (GitHub
`Thiov/lilliput-unbound`).

**Owner rules:**
- Minecraft 26.3 only, Fabric + NeoForge, one shared source tree.
- Finish phases P0–P8 there; then the owner play-tests. No play-tests before that, no ports (P9) until the owner says so.
- Tests and harness exactly as `docs/DESIGN.md` specifies; a phase counts as done only when green on them.
- Decide design questions yourself on objective grounds and record them in DESIGN.md section 20.
- Game windows are allowed (owner, 2026-12-08): runClient may be used, e.g. for the first renderer run and P1 golden images; keep one client at a time.
- Never enter or store tokens.
- Usage is not a constraint: build independent phases in parallel with subagents in their own git worktrees. This session keeps the shared contracts, merging, and the full verification after every merge.
- Commit and push straight to main as Thiov:
  `git -c credential.https://github.com.helper= -c 'credential.https://github.com.helper=!f() { test "$1" = get && echo username=Thiov && echo "password=$(/opt/homebrew/bin/gh auth token --user Thiov)"; }; f' push origin main`,
  author `git -c user.name=Thiov -c user.email=50300622+Thiov@users.noreply.github.com commit ...` (never the real name),
  no Claude/AI attribution in commit messages.

**Read first:** `docs/DESIGN.md` — the Status section at the top (what is built, verified and open, phase by phase), the decisions log in section 20 (D15–D104; D27–D33 are the owner's own design changes), the roadmap in section 22 — and the phase notes in `docs/status/*.md`, which hold each phase's details, contracts and open items. `docs/status/README.md` is the parallel protocol: reserved decision numbers and self-test part indices; agents write `docs/status/<phase>.md` and never edit DESIGN.md; the integrator folds them in.

**Where things stand (2026-12-08, main at the commit this prompt was pushed in):**
- Merged: P0, P0b, P1 (server half; renderer never run), P2 (server), P3 (mobs, server players, item entities, falling blocks, boats, minecarts), P4 (server complete incl. loader events, push rule, beds/respawn, Chisel, Lattice Wand; client targeting/outline written, never run), P5, P6, P7 (path finding, natural spawning per lattice, villager POI bridge, jumps), P8 pages 1/16 and 1/32.
- Server self-test with all parts: 623 + 39 checks on both loaders. No open branches or worktrees.
- Open items per phase: Status table in DESIGN.md and `docs/status/<phase>.md`.

**Next steps, in order** (independent ones in parallel, one worktree agent each; next free decision range D140+, list it in docs/status/README.md):
0. **Range claims:** self-test lattices +4 and +5 (16x, 32x; config allows maxLattice 5, never run), and fix the P3-gaps falling-sand failures under `GB_SELFTEST_MIN_LATTICE=-5` (3 failures since P3 gaps, found in round 3). The store text claims 1/32x to 32x.
1. **P3 rest:** projectiles (split `AbstractArrow.tick`: block hits in the frame, entity hits in the world), primed TNT and TNT minecarts, player-steered vehicles (`handleMoveVehicle`), lattice-k portals.
2. **P2/P5/P6 open items:** coarse-light shell (D39; also makes dark 1/8 caves read 0), piston glue and sliding, lava ignition, buckets from big fluid slices, `useOn` items (flint and steel, bone meal, buckets) on lattice blocks, bundles and shulker items, ammo window, loom/grindstone/cartography mixed-scale checks.
3. **P7 rest 2:** despawn distances, custom spawners (phantoms, patrols, traders), farmers' farmland, raids, bees, POIs across seams.
4. **P8:** pages in bands' fluid ticks, the client and the Scale Frame; compat modules (Sodium, Iris, Jade, JEI/EMI, claims, Create); config screen; 15 languages; 1.x migration.
5. **Then the owner's play-test:** `./gradlew -p versions/26.3/<loader> runClient -Pgolden` in a world named `golden` (P1 golden images) plus the P4 play-test list in docs/status/P4.md. Expect a fix round for the never-run client.

**Checks** (self-tests of different worktrees may run in parallel, never two in one checkout):

```bash
export JAVA_HOME=$HOME/.gradle/jdks/eclipse_adoptium-25-aarch64-os_x.2/jdk-25.0.3+9/Contents/Home
scripts/quickcheck.sh              # both loaders: build, JUnit, static mixin checker (now also catches duplicate accessor names)
scripts/selftest.sh 26.3 fabric    # dedicated server: phase place, restart, phase verify
scripts/selftest.sh 26.3 neoforge
```

**Gotchas learned:**
- Trust covers exactly one chunk write (D26); every vanilla reaction is untrusted and passes the guard.
- Tiles: level x = absolute − tile·2^24 − 2^23, bands one chunk column (D34).
- Fine covers are a one-cell shell (D36); light is max block / min sky over all lattices (D38).
- Lattice levels take climate from the world at the mapped spot (`lattice/Climate`): before that fix, 1/8 water high up froze.
- Self-test parts must place lattice content from tick 1 on, not tick 0.
- Accessor and invoker names must be unique per target class: P3 and P5 collided on `Entity gb$setLevel`. The mixin checker now catches it.
- In 26.3, fire only spreads near players; lattice levels ask the world (`LatticeLevel.canSpreadFireAround`).
- 26.3 names: blocks have no codec; `PushReaction.IMMOVEABLE`; `Blocks.WOOL.pick(DyeColor)`; `RedstoneWireBlock`; `getLightDampening`; `Permissions.COMMANDS_*`; SDL key codes.
- Decompiled 26.3 sources: unzip `versions/26.3/neoforge/build/moddev/artifacts/minecraft-patched-*-sources.jar` into a scratch directory.

## Open branches

None. The three agent branches of 2026-12-08 (P3 gaps, P4 rest, P7 rest) were merged into main and their worktrees removed.

## Gotchas from round 2 (2026-12-08)

- The P7 part sets the server clock by command: night for place ticks 2–200, then `time set 2000`. A new part depending on daylight in those ticks is affected.
- Open water in self-test regions can freeze where the biome is cold at that height: roof basins (P3 did).
- The default `gh` account gets 404 on this private repo: fetch and push with the Thiov token (command above).
