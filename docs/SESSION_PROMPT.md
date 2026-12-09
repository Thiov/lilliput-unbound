# Next session: Lilliput Unbound (Gulliver Blocks 2) on 26.3, round 5 — on the Mac

Paste everything below the line as the first message of the next session.

---

Continue **Lilliput Unbound** (formerly Gulliver Blocks 2, "the Lattice"), a Minecraft 26.3 mod for Fabric and NeoForge from one shared source tree. GitHub: `Thiov/lilliput-unbound` (private). The mod id stays `gulliver_blocks` (saves, item components and the 1.x migration depend on it). Companion mod: **Gulliver Unbound** (`Thiov/gulliver`, local clone `minecraft-ports/gulliver-fabric-main`), which since 2026-12-08 has the `gulliver.api.ScaleFrame` API on main (unreleased; 1.6.0 on CurseForge/Modrinth does not have it). This session runs on the Mac, which has the working setup (JDK 25 under ~/.gradle/jdks, Python 3, gh logged in with the Thiov account available, the scripts' macOS defaults).

## Budget first

Check usage before and after every larger step. The hard stop is 98 %. Parallel Fable agents in worktrees worked well in rounds 3 and 4 (one package each, reserved decision numbers and self-test part indices, the integrating session merges and verifies). At ~97 %: commit, push, update "Where things stand" below and stop cleanly. Never switch Claude accounts while work is running.

## Owner rules

- Minecraft 26.3 only, Fabric + NeoForge; no ports until the owner says so.
- Decide design questions yourself on objective grounds and record them in DESIGN.md section 20 (next free number **D242**). Don't ask the owner what you can decide.
- Game windows (runClient, golden.sh) are allowed, one client at a time; close it when done.
- Never enter, paste or store tokens or passwords. GitHub login only through `gh auth login --web` (account Thiov), approved by the owner in the browser. The active gh account on this Mac may be another one; push with a per-command credential helper that asks `gh auth token --user Thiov`, don't switch the active account (other sessions use it).
- Commit and push straight to main, no PRs, and only when the checks are green. Identity in both repos: `git config user.name Thiov`, `git config user.email 50300622+Thiov@users.noreply.github.com`. Never the owner's real name, no Claude/AI attribution in commit messages.
- The store text `docs/store/lilliput-unbound.md` may only claim what is built and verified.
- Other Claude sessions (e.g. "kifrontier") may run on this Mac: never kill java processes you didn't start, never `gradle --stop`, never touch their folders or clean shared caches.

## Read first

`docs/DESIGN.md` (Status table at the top, decisions log section 20 up to D241, roadmap section 22), `docs/status/*.md` (phase notes; round 4: `R4-range.md`, `R4-life.md`, `R4-client.md`, `R4-things.md`, `R4-compat.md`, `R4-gulliver.md`; `README.md` there has the reserved ranges; next free self-test part index **14**), `docs/PLAYTEST.md` (the owner's play-test guide). Golden pictures: `docs/status/golden/`.

## Where things stand (2026-12-08 evening)

- Round 4 is merged and pushed (six packages built by parallel Fable agents, integrated on the Mac): **R4 range** (16x/32x self-test `SelfTestRange`, frames in pages, the −5 falling-sand bug, the portal flake), **R4 life** (villager flake, despawn distances, farmers, trampling, cats; `SelfTestP7Rest2`), **R4 client** (coarse targeting against the sky, golden pictures for crumbling/transparency/OIT/animation/night), **R4 things** (`SelfTestP6Rest`: bundles, ammo, stations, shulker boxes; slot-boundary and grindstone-XP fixes), **R4 compat** (config options `maxSplitCellsPerChunk`, `latticeBandwidthKB`, `latticeRenderDistance`, level allow/deny lists; OPAC claims verified; Jade plugin; `-Pcompat=` dev runs), **R4 Gulliver** (Gulliver's `ScaleFrame` API pushed to Thiov/gulliver main eaad5fc; `SelfTestGulliver` proves Gulliver mobs bit-exact in frames). Integration fix: **Sodium** draws lattices (D229).
- Decisions D180–D241 are in DESIGN.md section 20 (D240 player hotfix, D241 the owner goal); the Status table is updated for round 4.
- Verification on main at the push: quickcheck OK on both loaders; server self-test **894 + 65 checks, zero failures, on Fabric and NeoForge**; `GB_SELFTEST_MIN_LATTICE=-5` 928 + 78; `GB_SELFTEST_MAX_LATTICE=5` 961 + 71; with the Gulliver jar 931 + 65 on both loaders; golden pictures pass on both loaders (Fabric also with Sodium, apart from the water shading check). Known flake left: one rare "P7 spawn count" extra body (seen once in 26 runs, check widened, R4 life).
- The store text advertises 1/8×–8×, 16×/32× as experimental, no 1/32× (D188).
- Play-test package for the owner: `minecraft-ports/_built-jars/lilliput-unbound/` (Lilliput jars for both loaders, Gulliver jars with the ScaleFrame API, `BUILD.txt`) and the guide `docs/PLAYTEST.md`.
- No open branches or worktrees (the round-4 agent worktrees and the Gulliver `scaleframe-api` worktree were removed after merging).

## The goal (owner, 2026-12-08, D241)

**A "start tiny" survival experience**: the player spawns as a 1/8 Lilliputian in a world of giants (grass is a jungle, a normal zombie a boss, a puddle a lake), chips resources off giant blocks, crafts tools and armor that fit, smelts in a 1/8 furnace, builds a tiny base, farms and redstone, finds or founds a tiny village, and progresses by growing (Gulliver) or by mastering tiny life. Judge every change by whether it makes playing at 1/8 feel right and fun. Order: first make the client feel right at 1/8 (round 5 item 1), then design and build the game parts (a tiny spawn, the first hour from punching giant wood to the first 1/8 crafting table and tools, how growing with Gulliver fits in), written into DESIGN.md as a new section before building them.

## Round 5, in order

1. **Fix round from the owner's first play-test** (2026-12-08 evening): `docs/status/PLAYTEST-1.md` lists six reports with first diagnoses (jitter/stuck at scaled blocks, instant breaking, drops at normal size with a wrong-looking texture, whole-block outline, held items not scaled, no swimming in scaled water). D240 removed one cause of the jitter (Gulliver-resized players unframed), but the **root cause** is confirmed and not fixed yet: `Seams.site` returns null on the client, so `split`/`cover` markers have **no collision/outline/support shape on the client** — build client-side marker shapes from the client lattice levels first (details at the end of PLAYTEST-1.md). Start by reproducing each in a client run with a player scenario (the file says how), fix, then client-side frame prediction for players so D240 can be lifted. Then the rest of `docs/PLAYTEST.md`.
2. **Client gaps:** 1/16 and 1/32 on the client (pages of one tile share a client key; `hands/Hands.java` uses the unpaged lookup), golden pictures at 16x/32x, Sodium on NeoForge (`GB_COMPAT=sodium scripts/golden.sh 26.3 neoforge`), Iris, Jade in a running client (`runClient -Pcompat=jade`), JourneyMap/Xaero smoke runs, the early lattice-3 chunk send, border light work on the server thread, inventory badge and bundle tooltip scale mark, pick block, mining particles.
3. **Gulliver:** Gulliver-sized *players* in frames (server and client prediction), non-power-of-two residual sizes, `frame.gulliverFalling`; then the owner releases a Gulliver version with the ScaleFrame API (tokens are the owner's).
4. **P7 rest 3:** raids, bees, zombie sieges, POIs across tile seams, baby/breeding beds and bells in lattice units (`docs/status/R4-life.md`).
5. **P3/P5/P6 leftovers:** walking/swimming at 16x/32x and a body crossing a page seam, fishing hooks/fireworks/shulker bullets, end gateways, piston sliding, projectile scale, enchanting table mixed scales; JEI/REI/WTHIT plugins; EMI and Create when they have 26.3 releases.
6. **Release prep:** store page (slug `lilliput-unbound` on Modrinth and CurseForge, companion of Gulliver Unbound), version number, changelog; the repository is private, so the store text's Source/Issues links only work once it is public.

## Checks

```bash
export JAVA_HOME=$HOME/.gradle/jdks/eclipse_adoptium-25-aarch64-os_x.2/jdk-25.0.3+9/Contents/Home   # the scripts default to it
scripts/quickcheck.sh                # both loaders: build, JUnit, static mixin checker
scripts/selftest.sh 26.3 fabric      # dedicated server: place, restart, verify
scripts/selftest.sh 26.3 neoforge
GB_SELFTEST_MIN_LATTICE=-5 scripts/selftest.sh 26.3 fabric                 # 1/16, 1/32 (pages)
GB_SELFTEST_MAX_LATTICE=5 scripts/selftest.sh 26.3 fabric                  # 16x, 32x (SelfTestRange)
GB_SELFTEST_GULLIVER_JAR=/abs/gulliver-26.3.jar scripts/selftest.sh 26.3 fabric   # Gulliver bodies in frames
ORG_GRADLE_PROJECT_compat=opac scripts/selftest.sh 26.3 fabric             # claims (Open Parties and Claims)
scripts/golden.sh 26.3 fabric [keep] # client golden images (opens a game window)
GB_COMPAT=sodium scripts/golden.sh 26.3 fabric                             # golden with compat mods on the run classpath
```

Never two self-tests in one checkout at once; never edit a shell script while it runs. Different worktrees may run in parallel (the scripts only kill their own checkout's JVMs). A phase counts as done only when green on these. Gulliver's own checks: `scripts/quickcheck.sh` (8 default targets cover every preprocessor branch and loader) and `scripts/selftest.sh <mc> <loader> server` in its repo.

## Gotchas

- Trust covers exactly one chunk write (D26); every vanilla reaction is untrusted and passes the guard.
- Tiles: level x = absolute − tile·2^24 − 2^23, bands one chunk column (D34). Fine covers are a one-cell shell (D36); light is max block / min sky over all lattices (D38). Paged lattices (1/16, 1/32) have no (x, z) level lookup: use the page-aware one (D181; `hands/Hands.java` still uses the unpaged one).
- Lattice levels take climate from the world at the mapped spot (`lattice/Climate`).
- Self-test parts place lattice content from tick 1 on, not tick 0; parts that force chunks at tick 0 can disturb P5's tick-1 export checks (R4 range starts at tick 300). The P7 part sets the clock to night for place ticks 2–200, then `time set 2000`. Open water in test regions can freeze where cold: roof basins.
- The P7 villager checks (bed, morning, golem) fail more often under heavy machine load and with wider lattice ranges or extra mods; see `R4-life.md`.
- Accessor and invoker names must be unique per target class (the mixin checker catches it); prefix new ones per package (`gb$r5...`). String-target mixins on anonymous/inner classes (`GrindstoneMenu$4`, `BrewingStandMenu$...Slot`) are not covered by the static checker: only the self-test proves them.
- In 26.3, fire only spreads near players; lattice levels ask the world. 26.3 `LivingEntity.isPushable` is false outside entity-ticking chunks.
- 26.3 names: blocks have no codec; `PushReaction.IMMOVEABLE`; `Blocks.WOOL.pick(DyeColor)`; `RedstoneWireBlock`; `getLightDampening`; `Permissions.COMMANDS_*`; SDL key codes.
- Decompiled 26.3 sources: unzip `versions/26.3/neoforge/build/moddev/artifacts/minecraft-patched-*-sources.jar` into a scratch directory.
- Lattice levels are created at run time and are not in the world's dimension registry, so worlds with the mod don't show the "experimental settings" screen; a test world with custom nether/end settings does.
- A dimension change creates a new entity: an arriving body has its AI goals back and no test size (R4 range, D183).
- With Gulliver loaded, Lilliput's test-size bodies have Gulliver size 1: `GulliverFrames.frameScale` answers `2^k · external / size` for them (D231). Gulliver HEAD-cancel mixins can hide Lilliput redirects (the pressure-plate case, fixed in Gulliver eaad5fc).
- The agents' scratchpad directory is shared between parallel agents: don't rely on file names there.
- Windows: scripts need a port of the pgrep/ps JVM sweep (PowerShell Get-CimInstance Win32_Process), python3→python/py, and a JDK-25 JAVA_HOME check (machine-wide JAVA_HOME may be JDK 21); a Windows clone also needs .gitattributes with *.sh text eol=lf because Git for Windows checks out CRLF.

## Open branches

None.
