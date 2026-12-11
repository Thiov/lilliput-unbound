# Next session: Lilliput Unbound (Gulliver Blocks 2) on 26.3, round 7 — on the Mac

Paste everything below the line as the first message of the next session.

---

Continue **Lilliput Unbound** (formerly Gulliver Blocks 2, "the Lattice"), a Minecraft 26.3 mod for Fabric and NeoForge from one shared source tree. GitHub: `Thiov/lilliput-unbound` (private). The mod id stays `gulliver_blocks` (saves, item components and the 1.x migration depend on it). Companion mod: **Gulliver Unbound** (`Thiov/gulliver`, local clone `minecraft-ports/gulliver-fabric-main`), which since 2026-12-08 has the `gulliver.api.ScaleFrame` API on main (unreleased; 1.6.0 on CurseForge/Modrinth does not have it). This session runs on the Mac, which has the working setup (JDK 25 under ~/.gradle/jdks, Python 3, gh logged in with the Thiov account available, the scripts' macOS defaults).

## Budget first

Check usage before and after every larger step. The hard stop is 98 %. Parallel agents in worktrees worked well (rounds 3–8). **Run them on Opus (no model override), never Fable** (owner, 2026-12-11: Fable also counts toward the weekly limit and drains it faster); rounds 3 and 4 used Fable (one package each, reserved decision numbers and self-test part indices, the integrating session merges and verifies). At ~97 %: commit, push, update "Where things stand" below and stop cleanly. Never switch Claude accounts while work is running.

## Owner rules

- Minecraft 26.3 only, Fabric + NeoForge; no ports until the owner says so.
- Decide design questions yourself on objective grounds and record them in DESIGN.md section 20 (next free number **D402**). Don't ask the owner what you can decide.
- Game windows (runClient, golden.sh) are allowed, one client at a time; close it when done.
- Never enter, paste or store tokens or passwords. GitHub login only through `gh auth login --web` (account Thiov), approved by the owner in the browser. The active gh account on this Mac may be another one; push with a per-command credential helper that asks `gh auth token --user Thiov`, don't switch the active account (other sessions use it).
- Commit and push straight to main, no PRs, and only when the checks are green. Identity in both repos: `git config user.name Thiov`, `git config user.email 50300622+Thiov@users.noreply.github.com`. Never the owner's real name, no Claude/AI attribution in commit messages.
- The store text `docs/store/lilliput-unbound.md` may only claim what is built and verified.
- Other Claude sessions (e.g. "kifrontier") may run on this Mac: never kill java processes you didn't start, never `gradle --stop`, never touch their folders or clean shared caches.

## Read first

`docs/DESIGN.md` (Status table at the top, decisions log section 20 up to D401, roadmap section 22, **section 24: the start-tiny game**), `docs/status/*.md` (phase notes; round 5: `R5-client.md`, `R5-frames.md`, `R5-items.md`, `PLAYTEST-1.md`; round 4: `R4-*.md`; `README.md` there has the reserved ranges; next free self-test part index **32**; parts 19–24 are round 6's, 25–27 round 7's, 28–31 round 8's), `docs/PLAYTEST.md` (the owner's play-test 2 guide). Golden pictures: `docs/status/golden/`, item pictures `docs/status/items/`.

## Where things stand (2026-12-11, rounds 6, 7 and 8 done)
- **Round 8 (2026-12-11, same day)** (`R8-redstone.md`, `R8-blocks.md`, `R8-entities.md`, `R8-effects.md`, D381–D399, parts 28–31): the rounds 6–7 open items — dust steps across scales, same-tick deep changes and support shapes; slime/honey/turtle eggs/redstone ore/sculk across scales, NeoForge trample hooks, lightning in pages; a server speed check for steered scaled boats, shulker bullets and eyes of ender at scale, mobs and too-big items, leashed boats; game-master block screens of lattices, lattice command blocks run in the world, server-confirmed place sound. Verification: PLAYTEST-6.md "Verification (round 8)".
- **Round 7 (2026-12-11, same day)** (`R7-blocks.md`, `R7-redstone.md`, `R7-entities.md`, D365–D380, parts 25–27): the round-6 open items — insertion keeps scale, cake portions, contact effects across scales, placing into replaceable cells, lodestones, lightning rods, hopper minecarts; repeater locks/side inputs and observers across seams, quasi-connected 1/8 pistons; lattice mobs' gear at scale, the holding law for mobs, leads, spawn eggs on water, particles at size; **a server bug that made every steered scaled boat undrivable** (D142's frame re-tracked the rider's view) fixed, with client steering prediction (D380) and boat stations in the player scenario. Verification: see PLAYTEST-6.md "Verification (round 7)".
- **Round 6 / owner play-test 6 (2026-12-11)** (`docs/status/PLAYTEST-6.md` = report, audit and owner decisions; `R6-items.md`, `R6-effects.md`, `R6-redstone.md`, `R6-entities.md`, `R6-projectiles.md`, `R6-blocks.md`, `R6-wand.md`; D310–D364 in DESIGN 20): crafting tables of world blocks crashed the server (fixed); lattice sounds reach the acting player; **owner's holding law** (D310: items up to 8x their body, bigger ones inert, not picked up or taken from menus, dropped on shrinking, creative exempt; armor only at your own size, D313); effects/menus/signs (D320–D329); redstone across scales (D330–D336); entity items at their scale incl. boats, scaled drops and mob loot (D340–D344); projectiles at their scale incl. fishing (D345–D349); soil, spawners, beacons, hoppers across scales (D350–D353); the wand as a black 3D rod with the loaded block floating above (D360–D364). **Gulliver** (main 7c50244, pushed, unreleased): #36 Cinematic Belongings crash (other-mod mixins in an optional config), #41 prick-proof giants, #38 sprint dust chains with Sable, #37 fishing line, #35 stuck arrows, #25 classic small falls, `ItemScale.Holding` and the tiny tools relative to the item (paper glides from ~4x its holder). `scripts/selftest.sh` now runs without vanilla's watchdog (loaded machines killed passing runs). Verification on main: see PLAYTEST-6.md "Verification". Play-test jars in `_built-jars/lilliput-unbound`.

- **Owner play-test 5 (2026-12-11 night)** (`docs/status/PLAYTEST-5.md`, D305–D308): Gulliver's pickup works again (a carried creature or its carrier isn't framed, D305); the wand no longer bobs or stops block breaking every second, shows its bar only while recharging, and sneak + use takes you straight to the dial's size (D306); tinies get normal-size drops (D307); the wand's 3D look (D304, no animations yet); paper glides only while bigger than its holder through Gulliver's new `gulliver.api.ItemScale` (D308, **Gulliver 157e76c**, the play-test jars ship it). The Press's own look is built too (D309). Next free decision **D310**. Round 6 starts with: the wand's animations (turning cubes, dial cube, pulse/swirl; needs a special item renderer), the start-tiny first hour (D249).

- **Round 5 item 1 (play-test 1 fix round) is done, merged and pushed** (main e842165 and the docs commit after it). Three packages: **R5 client** (integrator, D242–D249, `R5-client.md`): client marker shapes (the jitter's root cause: `Seams.site` was null on the client, so markers had no collision), chips crack the piece (D243), one mining-speed rule with Gulliver on both loaders (D244), sweeping only below the handling window (D245: a normal player mines 1/8 blocks one by one), what a body carries away (D247: a tiny's harvests and kills come out at 1/8), the start-tiny design (DESIGN section 24, D246–D249). **R5 frames** (Fable agent, D250–D259, `R5-frames.md`): client frame prediction for the local player through the server's own `ScaleFrame`, handshake, D240 lifted for predicting clients, fluids in the view (D257), 8x fall rule (D258). **R5 items** (agent, D260–D265, `R5-items.md`): items drawn at their scale (held, dropped, frames), Gulliver's held-item factor undone, inventory badge, report 3 was the missing scale.
- **Client checks that drive a real player** (one client at a time, `scripts/client-lock.sh`): `scripts/playtest.sh <mc> <loader>` (+ `GB_GULLIVER_JAR`) — `client/LatticePlayerScenario`, walking/jumping/swimming/mining stations at size 1 and 1/8, counts server corrections, a baseline without D242 proves it sees play-test 1's bug; `scripts/framecheck.sh <mc> <loader> <gulliver.jar>` — frame prediction at sizes 1/8, 1/2, 1, 2, 8; `scripts/itemcheck.sh <mc> <loader>` — item drawing with pictures; `scripts/golden.sh` as before.
- Verification on main at the push: quickcheck OK on both loaders; server self-test **897 + 65 checks, zero failures, on Fabric and NeoForge**; with the Gulliver jar **938 + 65** on both (after the new wand and the hands-timing fixes; the old wand checks are gone); golden images, item check and frame check (sizes 1/8, 1/2, 1, 2, 8: zero corrections, client = server) pass on both; the player scenario passes on both (16 stations at size 1 and 1/8 with Gulliver, zero server corrections; the baseline without D242 counts 51–60, so it sees play-test 1's bug).
- **Owner play-test 2 (2026-12-10 morning) and its fixes** (`docs/status/PLAYTEST-2.md`): players keep Gulliver's own movement by default, frames for players are the `framePlayers` option (D270, owner found framed movement "really weird"); **no carving**: the Chisels and chipping are removed, a tiny breaks a normal block whole and carries a 1/8 item away (D271, owner); lattice blocks sound and show like vanilla when mined and broken (D272); scaled buckets aren't predicted on the client (D273). Next free decision **D274**.
- **Owner play-test 3 (2026-12-10 late morning)** (`docs/status/PLAYTEST-3.md`): chest lids (D280), no client attacks on markers (D281), placing feedback (D282), the wand brings blocks to your size (D283); swimming up in tiny water: R5 fluid frames (D274–D279, `R5-fluid-frames.md`, merged): an unframed tiny's fluid update runs at its own scale, movement stays Gulliver's. Next free decision **D284**.
- **Owner play-test 4 (2026-12-10 evening)** (`docs/status/PLAYTEST-4.md`): buckets work again, the wand fits its holder and takes one dirt (D284), held items by Gulliver's square-root law (D285), scaled ladders (D286), block animations and scaled particles (D287), per-listener lattice sounds (D288); the R5 hands timing agent (D290–D299) works on up-close clicks, mining while moving, drops, the first-block delay. Built late in round 5: **the one Lattice Wand's mechanics** (DESIGN 25.1, D303; its own look D304 is still to build). Also built: holding for small bodies (D301: up to normal-size items, working as with Gulliver alone). Designed with the owner, to build first in round 6: the wand's look (D304, load blocks as volume, place them at the size dial's size, Gulliver resizing of yourself and mobs with charges that grow with the bond), paper gliding by item scale (25.2, D301; needs Gulliver to read the item scale), the Press's own model (25.3, D302). Next free decision D305 (now **D310**, see play-test 5 above).
- Play-test package for the owner: `minecraft-ports/_built-jars/lilliput-unbound/` (`BUILD.txt`), guide `docs/PLAYTEST.md` (play-test 2: report 1 again at 1, 1/8, 8; single 1/8 blocks at size 1; the start-tiny first hour; swimming; items at scale).
- Open from round 5 (details in the status notes): cover water surfaces present a full-height top slice (a tiny floats ~one body height above normal water's drawn surface; `Seams.sliceProps` needs the owner's above-neighbour); the first chip in a tile without a client level shows no crack; vehicles of framed players unpredicted; fog under fine water reads the world; ladder scene end differs between sizes (R5 frames); a normal player's 1/8 held item sits below the screen edge; `FramePredictionCheck` and `ItemCheck` not yet folded into the player scenario; tile seams and paged lattices for framed players not run on a client.

## The goal (owner, 2026-12-08, D241)

**A "start tiny" survival experience**: the player spawns as a 1/8 Lilliputian in a world of giants (grass is a jungle, a normal zombie a boss, a puddle a lake), chips resources off giant blocks, crafts tools and armor that fit, smelts in a 1/8 furnace, builds a tiny base, farms and redstone, finds or founds a tiny village, and progresses by growing (Gulliver) or by mastering tiny life. Judge every change by whether it makes playing at 1/8 feel right and fun. Order: first make the client feel right at 1/8 (round 5 item 1), then design and build the game parts (a tiny spawn, the first hour from punching giant wood to the first 1/8 crafting table and tools, how growing with Gulliver fits in), written into DESIGN.md as a new section before building them.

## Round 7, in order

1. **The owner's play-test 6 findings** (`docs/PLAYTEST.md`, play-test 6 section) first, a self-test or scenario station for each before the fix.
1b. **A real race to find**: `MissingPaletteEntryException` on the light thread while a self-test forces its tick-1 chunks (seen in ~3 of a dozen Fabric runs on 2026-12-11, once in P5's time and fixed then by `getChunkNow`): something new reads or writes a chunk still being generated; the place phase then waits forever for the chunk (watchdog off since round 6, the script's phase timeout ends it). Find the caller (R7/R8 code touching chunks: soil/contact/shape ports, `LatticeWorld.beforeFineWrite`, game events, entity windows) and make it use only finished chunks.
2. **Open items of rounds 6–8** (each `R6-*`, `R7-*`, `R8-*.md` has designs): pitch clamps (D398 design) and brushing at scale (D399 design); per-player lattice particles, world `globalLevelEvent` for framed players, game events across fine tile seams; client prediction of dust connections on markers and of honey/cobweb/berry contact; a speed check for living mounts and a station for Gulliver-sized mount steering; self-test stations for pearls' endermites, projectile knockback, trident loyalty, fox/panda eating; client runs of what is only server-checked (particles at size, entities drawn at scale, sign and command block screens).
3. **The start-tiny game** (DESIGN 24.5) and the round-5 client gaps (1/16 and 1/32 on the client, Sodium on NeoForge, Iris, pick block, fog in frames).
4. **Gulliver:** the owner releases a version with the ScaleFrame and ItemScale APIs (tokens are the owner's); Gulliver's remaining `@Redirect`s for targets without MixinExtras; #37 on 1.20.1; Cinematic Belongings 1.6.0's picking signature.
5. P7 rest 3, P3/P5/P6 leftovers and release prep as before (raids, bees, sieges; page seams; JEI/REI/WTHIT; store page — its text must match what is built).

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
GB_GULLIVER_JAR=/abs/gulliver.jar scripts/playtest.sh 26.3 fabric   # player scenario (size 1 and, with Gulliver, 1/8)
scripts/framecheck.sh 26.3 fabric /abs/gulliver.jar                # frame prediction at 1/8 .. 8
scripts/itemcheck.sh 26.3 fabric                                   # items drawn at their scale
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
- `scripts/selftest.sh` closes every game JVM of its own checkout at the end: never run it in a checkout while a client check of that checkout may start; use a second worktree for server self-tests while client checks queue (`git worktree add --detach ../gb-verify main`). Client checks of all checkouts queue on `scripts/client-lock.sh` (no fairness: an agent looping client runs can starve the others).
- The self-test script prints one verdict line per phase (place, verify): read both, or count `selftest FAIL` in `build/selftest/*.log`.
- Gulliver opens its starter-size screen on a new world's first join, which pauses singleplayer: client checks close any screen.
- Both mods hook `Player.getDestroySpeed`; the first RETURN hook that sets the value ends the method on Fabric (D244).
- Known flake: "P5 round 3: 1/2 bone meal on a normal wheat ... (age 7 after 3 uses)" needs more than 3 uses at a 1-in-8 chance (fails ~4 % of runs); rerun.
- `scripts/framecheck.sh` writes `framePlayers: true` into its run config (players are unframed by default since D270).
- Windows: scripts need a port of the pgrep/ps JVM sweep (PowerShell Get-CimInstance Win32_Process), python3→python/py, and a JDK-25 JAVA_HOME check (machine-wide JAVA_HOME may be JDK 21); a Windows clone also needs .gitattributes with *.sh text eol=lf because Git for Windows checks out CRLF.

## Open branches

None (the round-5 agent worktrees were removed after merging).
