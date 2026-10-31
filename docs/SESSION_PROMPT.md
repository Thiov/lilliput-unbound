# Next session: Gulliver Blocks 2 on 26.3, continue P4, P7, P8

Paste this as the first message of the next session.

---

Continue Gulliver Blocks 2 ("the Lattice") in
`~/Documents/projects/minecraft-ports/gulliver-blocks` (GitHub
`Thiov/gulliver-blocks`).

**Owner rules:**
- Minecraft 26.3 only, Fabric + NeoForge, one shared source tree.
- Finish phases P0–P8 there; then the owner play-tests. No play-tests before that, no ports (P9) until the owner says so.
- Tests and harness exactly as `docs/DESIGN.md` specifies; a phase counts as done only when green on them.
- Decide design questions yourself on objective grounds and record them in DESIGN.md section 20.
- No game windows during development: dedicated-server self-tests only, never `runClient` (P1's golden images wait for the owner).
- Never enter or store tokens.
- Usage is not a constraint: build independent phases in parallel with subagents in their own git worktrees. This session keeps the shared contracts, merging, and the full verification after every merge.
- Commit and push straight to main as Thiov:
  `git -c credential.https://github.com.helper= -c 'credential.https://github.com.helper=!f() { test "$1" = get && echo username=Thiov && echo "password=$(/opt/homebrew/bin/gh auth token --user Thiov)"; }; f' push origin main`,
  author `git -c user.name="Thiov" -c user.email="50300622+Thiov@users.noreply.github.com" commit ...`,
  no Claude/AI attribution in commit messages.

**Read first:** `docs/DESIGN.md` — the Status section at the top (what is built, verified and open, phase by phase), the decisions log in section 20 (D15–D104; D27–D33 are the owner's own design changes), the roadmap in section 22 — and the phase notes in `docs/status/*.md`, which hold each phase's details, contracts and open items. `docs/status/README.md` is the parallel protocol: reserved decision numbers and self-test part indices; agents write `docs/status/<phase>.md` and never edit DESIGN.md; the integrator folds them in.

**Where things stand (2026-10-31, main at the commit this prompt was pushed in):**
P0, P0b (tiles), P2 (seams, server part), P3 (Scale Frame for mobs), P5
(matter), P6 (items) and P1 (server half verified; the renderer has never run)
are merged. The server self-test with all parts passes 404 + 35 checks on both
loaders.

OPEN BRANCHES: see the "Open branches" section at the end of this file.

**Next steps, in order:**
1. Finish and merge the open branches listed below.
2. P4 hands and P7 life to completion.
3. P3 gaps: server players in frames; Gulliver bodies once Gulliver 1.4 has the ScaleFrame API (contract in `docs/status/P3.md`, D48); non-living bodies; falling blocks landing in their lattice (P5 gap).
4. Open items of P2 (coarse-light shell, D39), P5 and P6 from their status notes.
5. P8: compat modules, config screen, languages, 1.x migration, pages wiring.
6. Then the owner's play-test: P1's golden images run with `./gradlew -p versions/26.3/<loader> runClient -Pgolden` in a world named `golden`; expect a fix round for the never-run renderer.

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

(filled in at the end of the session)
