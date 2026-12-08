# Next session: Lilliput Unbound (Gulliver Blocks 2) on 26.3, round 4 — Windows 11 laptop

Paste everything below the line as the first message of the next session.

---

Continue **Lilliput Unbound** (formerly Gulliver Blocks 2, "the Lattice"), a Minecraft 26.3 mod for Fabric and NeoForge from one shared source tree. GitHub: `Thiov/lilliput-unbound` (private). The mod id stays `gulliver_blocks` (saves, item components, 1.x migration depend on it). This session runs on a **new Windows 11 laptop** with a different Claude account, so nothing from earlier sessions is on this machine: this prompt and the repository's docs are the whole context.

## Budget first

This account starts at about **90 % weekly usage**. The owner's hard stop is **98 %**. Check usage before and after every larger step. Spend it on round 4 step 0 and 1 below, in this session, without background agents unless the budget clearly allows one; if usage reaches ~97 %, commit, push, update this file's "Where things stand" and stop cleanly. Never switch Claude accounts while work is running: switching logs out and kills it.

## Owner rules

- Minecraft 26.3 only, Fabric + NeoForge. No ports to other versions until the owner says so.
- Decide design questions yourself on objective grounds; record them in the decisions log (DESIGN.md section 20, next free number **D180**). Don't ask the owner for things you can decide.
- Game windows are allowed (runClient), one client at a time; close it when done.
- **Never enter, paste or store tokens or passwords.** GitHub login only through `gh auth login --web` (account **Thiov**), approved by the owner in the browser.
- Commit and push straight to main, no PRs, only when the checks are green. Every commit as `Thiov <50300622+Thiov@users.noreply.github.com>`:
  `git config user.name Thiov` and `git config user.email 50300622+Thiov@users.noreply.github.com` in the repo. **Never the owner's real name**, no Claude/AI attribution in commit messages.
- Only claim in the store text (`docs/store/lilliput-unbound.md`) what is built and verified.

## Setup on Windows (step 0)

The owner wants Claude to do all of the setup; don't hand steps to the owner. **Check what's already there first**: tools on PATH (`git`, `gh`, `python`/`py`, `java -version`), JDKs in `~/.gradle/jdks` or `C:\Program Files\Eclipse Adoptium`, `gh auth status`, and an existing clone of this repo (search the user's folders for `lilliput-unbound` or `gulliver-blocks`; if one exists, `git pull` it instead of cloning again).
1. Install only what is missing yourself, e.g. with `winget`: Git for Windows (gives Git Bash), GitHub CLI, Python 3, Eclipse Temurin JDK 25. Gradle comes from the wrapper.
2. Check `gh auth status` for the GitHub account Thiov. If it isn't logged in, start `gh auth login --web` yourself; the only part you can't do is approving the login in the browser, so tell the owner the one-time code in one line. Never type a token or password. Then `git clone https://github.com/Thiov/lilliput-unbound.git` and set the git identity above.
3. Run everything from **Git Bash**. Set `JAVA_HOME` to the JDK 25 folder (e.g. `export JAVA_HOME="/c/Program Files/Eclipse Adoptium/jdk-25..."`); the scripts default to a macOS path otherwise.
4. **Port the scripts to Windows** (first code change of the session): `scripts/selftest.sh` and `scripts/golden.sh` find and kill their own JVMs with `pgrep -f java` and `ps -o command= -p`, which Git Bash doesn't have. Replace that with something that works on both macOS and Windows (e.g. record the PID Gradle's run task starts, or query `wmic`/PowerShell `Get-CimInstance Win32_Process` on Windows by command line containing the checkout path). Keep macOS working. Check `quickcheck.sh` too (it calls `python3`; on Windows that may be `python` or `py`). Watch for CRLF: keep `.sh` files LF (`git config core.autocrlf input` before editing).
5. Verify the port by getting the baseline green (below).

## Read first

`docs/DESIGN.md`: the Status table at the top (every phase, what's built, verified and open), the decisions log (section 20, D1–D179), the roadmap (section 22). Phase details: `docs/status/*.md` (P1, P3, P4, P5, P6, P7, P8-pages, P8-ship; `README.md` there is the parallel-work protocol with reserved decision ranges and self-test part indices; next free part index **9**). Golden pictures: `docs/status/golden/`.

## Where things stand (2026-12-08 evening, main at the commit this prompt was pushed in)

- Merged and pushed: all of P0, P0b, P2 (server), P3 (mobs, players, items, falling blocks, boats, minecarts, projectiles, TNT, steered vehicles, lattice portals), P4 (server complete; Chisel, Lattice Wand, beds/respawn, loader events), P5 (+ coarse-light shell, useOn items, buckets, lava ignition, piston glue), P6 (bundles/ammo/stations written but **untested**), P7 (path finding, natural spawning, villager POI bridge, jumps), P8 (pages 1/16 and 1/32, 1.x migration, config + settings screen, 15 languages), P1 client: golden images run unattended and pass at lattices −3, −1, 1, 3.
- Baseline on the Mac with everything merged: quickcheck OK, server self-test **800 + 58 checks, zero failures** (place + verify; count `selftest ok` lines in the run's place log and `latest.log`) on both Fabric and NeoForge.
- Known flakes: P3 portal "second arrival" at lattice −3 (1 of 6 runs); P7 villager night/morning/golem checks (2 of 7 runs in one agent's runs). Known failures: 3 P3-gaps falling-sand checks under `GB_SELFTEST_MIN_LATTICE=-5`.
- No open branches or worktrees.

## Round 4, in order

0. Windows setup and script port (above); baseline green.
1. **Range and red checks:** self-test lattices +4 and +5 (16x, 32x: the config allows maxLattice 5 and the store text claims 1/32x–32x, never run); fix the falling-sand failures under minLattice −5; find the cause of the portal and villager flakes (rerun a few times; fix test or code).
2. **P1 open:** targeting check fails at lattices 1 and 3 (crosshair MISS 3 blocks above the lantern; `LatticeTargeting` or the check); crumbling, transparency, block-entity animation and night in the golden harness.
3. **P6 self-tests** for bundles, ammo window, loom/grindstone/cartography/anvil checks; shulker items.
4. **P7 rest 2:** despawn distances, custom spawners (phantoms, patrols, traders), farmland, raids, bees, POIs across seams.
5. **P8 compat modules** (Sodium, Iris, Jade, JEI/EMI, claims, Create) and the remaining config options.
6. Then the **owner's play-test** (play-test lists in docs/status/P1.md and P4.md and P8-ship.md) and a fix round; then release prep (store page, slug `lilliput-unbound` on Modrinth and CurseForge, companion of Gulliver Unbound; the repo is private, so the store text's Source/Issues links only work once it is public).

## Checks

```bash
export JAVA_HOME=...                 # JDK 25
scripts/quickcheck.sh                # both loaders: build, JUnit, static mixin checker
scripts/selftest.sh 26.3 fabric      # dedicated server: place, restart, verify
scripts/selftest.sh 26.3 neoforge
GB_SELFTEST_MIN_LATTICE=-5 scripts/selftest.sh 26.3 fabric   # pages part
scripts/golden.sh 26.3 fabric [keep] # client golden images (opens a game window)
```

Never two self-tests in one checkout at once; never edit a shell script while it runs. A phase counts as done only when green on these.

## Gotchas

- Trust covers exactly one chunk write (D26); every vanilla reaction is untrusted and passes the guard.
- Tiles: level x = absolute − tile·2^24 − 2^23, bands one chunk column (D34). Fine covers are a one-cell shell (D36); light is max block / min sky over all lattices (D38).
- Lattice levels take climate from the world at the mapped spot (`lattice/Climate`).
- Self-test parts place lattice content from tick 1 on, not tick 0. The P7 part sets the clock to night for place ticks 2–200, then `time set 2000`. Open water in test regions can freeze where cold: roof basins.
- Accessor and invoker names must be unique per target class (the mixin checker catches it); prefix new ones per phase (`gb$r4...`).
- In 26.3, fire only spreads near players; lattice levels ask the world. 26.3 `LivingEntity.isPushable` is false outside entity-ticking chunks.
- 26.3 names: blocks have no codec; `PushReaction.IMMOVEABLE`; `Blocks.WOOL.pick(DyeColor)`; `RedstoneWireBlock`; `getLightDampening`; `Permissions.COMMANDS_*`; SDL key codes.
- Decompiled 26.3 sources: unzip `versions/26.3/neoforge/build/moddev/artifacts/minecraft-patched-*-sources.jar` into a scratch directory.
- `matter/Exporter.rehome` adds the home tag before `resize`, so exported non-living bodies get a test size twice (self-test only; swap the two lines).
- Lattice levels are created at run time and are not in the world's dimension registry, so worlds with the mod don't show the "experimental settings" screen; a test world with custom nether/end settings does.

## Open branches

None.
