# R4 range: lattices +4/+5 (16x, 32x), falling sand under minLattice −5, the portal flake (status)

Updated 2026-12-08. Minecraft 26.3, Fabric and NeoForge. Branch
`worktree-agent-a73da4d839fa4c6f7` (based on main 078ce65). Decisions D180–D189,
self-test part index 9 (`debug/SelfTestRange`).

## Done

### 1. Lattices +4 and +5 run for the first time

- `scripts/selftest.sh`: `GB_SELFTEST_MAX_LATTICE` (default 3) beside
  `GB_SELFTEST_MIN_LATTICE`, written into the run's config; the same `JAVA_HOME`
  default as `quickcheck.sh`. `scripts/golden.sh` already had that default (not
  touched).
- `SelfTestP8Ship`: the "run's config file was read" check accepted only
  `maxLattice == 3`; it now accepts `>= 3`, as it accepts `minLattice <= -3`.
- **Nothing in the mod broke at +4/+5.** The first run with −5..+5 (before any
  change of this package) failed only the three known falling-sand checks; every
  existing part passes with `maxLattice` 5 (the octree, the property test, seams,
  P3–P8 all loop to `maxLattice`, and the 16x/32x levels are created on the way
  by the coarse-owner lookups).
- New part **`SelfTestRange`** (index 9, area origin 22528; registered in
  `SelfTestPart.ALL`). Idle in the default runs; the coarse half runs with
  `maxLattice >= 4`, the fine half with `minLattice <= -4`. With −5..+5 it adds
  75 place and 6 verify checks, all green on the first run. At 16x and at 32x:
  - geometry of the Overworld lattices (16x: y −16..32, logical 24; 32x:
    y −16..16, logical 12; both cover the whole world) and the Nether's (16x and
    32x: y 0..16, logical 8 and 4); the levels exist in both dimensions, are
    server levels, tick right after their world among its lattices, and are not
    offered as dimensions;
  - `/gulliver_blocks place 4 …` and `5 …`: a real block with 4096 / 32768
    covers, again after the restart (level back, block, covers, tree valid);
  - one block: covers over the whole world volume, the middle cell is COVERED by
    it, tree valid; a cover collides and is outlined like the block, world
    collision queries stop at its top face; as a slab, the covers of the lower
    half collide and those of the upper half don't; a normal, a 1/2 and a
    next-smaller block are refused inside it unforced; forced, a normal block
    inside takes the big block whole and stands alone (D184); a big block is
    refused over a normal block unforced and replaces it forced; removal leaves
    4096 / 32768 cells of normal air; the write guard (vanilla code in the level)
    covers an empty volume, uncovers it, and is refused over a normal stone;
    `/setblock` over one cover: the new block stands, the big block went whole;
    the tree is valid after each step;
  - explosions (D185): TNT beside a 16x / 32x stone takes the normal block next
    to it and leaves the big block with every cover; a blast of power 16 / 32
    beside a 16x / 32x glass (power 1 in its lattice) takes it whole, its volume
    is normal air; tree valid;
  - Scale Frame bodies, compared like `SelfTestP3`/`SelfTestP3Gaps` (frame
    position and velocity bit for bit, world position within one ulp, ground
    and fall distance, width x 2^k): a mob of size 16 / 32 falling 4 frame blocks
    onto a 16x / 32x floor, 60/60 ticks; falling sand of lattice 4 / 5 falling 3
    frame blocks, 12/12 ticks, landing as a real 16x / 32x sand block with all
    its covers.

### 2. Falling sand under `GB_SELFTEST_MIN_LATTICE=-5`: cause and fix

The three failures have one cause, in two steps:

1. `matter/Exporter.rehome` stamped the body as matter of lattice k (the home
   tag; for an item entity the stack's scale) **before** `resize` read
   `Bodies.size(original)`. A non-living body is the same object on both sides
   of the export, so the size read was already 2^k, and the self-test size
   became 2^k · 2^k: the sand exported from lattice −3 got size 1/64.
2. A body with a test size is framed by its size: 1/64 is lattice −6, clamped
   to the finest enabled lattice. With the default −3 that is the right lattice
   by accident. With −5 it is lattice −5, which is paged in the Overworld, and
   `ScaleFrame.enter` asked `levelOrCreate(k, x, z)`, which answers null for a
   paged lattice (P8-pages "not done" 3). The sand was not framed at all: it
   fell in the world as a tiny body and landed as a **world** sand block on the
   split cell holding the scenario's 1/8 floor. That overwrite removed the
   whole subtree (the new block wins), so the scenario's own 1/8 sand, in
   mid-air in the same world cell, was suddenly inside a sand block and ended
   too ("one body was removed" at tick 6, both cells "COVERED sand").

Fixes (code, not the test):

- D180: `Exporter.rehome` reads the body's size inside the lattice first and
  multiplies it by 2^k once. This also corrects exported item entities, whose
  self-test size was 2^(2k) for the same reason.
- D181: `ScaleFrame.enter` picks the level through the y-aware lookup: for a
  paged lattice the page holding the body's feet (the bottom or top page for a
  body below or above the pages). Bodies whose lattice is 1/16 or 1/32 are now
  framed. Without this a falling 1/32 sand would land as a full world block in a
  real game as well (matter x 32768), not only in the self-test.
  `SelfTestRange` checks it: falling sand of lattice −4 and −5 is framed in a
  page, falls bit-identically to size 1 for 12/12 ticks and lands as a real
  1/16 / 1/32 sand block.

### 3. Portal "second arrival" flake: cause and fix

Cause: a dimension change makes a **new entity** (`Entity.teleportCrossDimension`:
`getType().create` + `restoreFrom`). The pig that arrives is not the test's pig:
it has its goals back (random stroll among them) and no test size, so it is a
normal-size world pig standing in the lattice portal. The test looked at its
position 10 ticks after sending it; in those ticks it may start strolling. A
world pig walks about 0.1 block per tick: it leaves a 1/8 portal block
(0.125 wide, 0.0625 to the plane's edge) within a tick or two, a 1/2 block in
about five, a 2x block not within the window. Hence "lattice −3", and "second
arrival" only by chance (any of the three arrivals at −3 can do it). The
arrival itself, the portal search and the portal made were always right; nothing
in `frame/LatticePortals` is at fault.

How it was established: by reading the code path and by the arrival log added
to the test (each arrival now logs the new entity's goal count and test size).
The failing run itself was **not** reproduced in this session: no portal failure
in any of this session's place runs (see the table), before or after the fix.

Fix (the test, D183): `SelfTestP3Portals` records each body's position at the
end of the tick it first appears on the other side and switches that body's AI
off; the checks use the recorded arrival position.

`LatticePortals.destination` logs one line per lattice portal trip when the
self-test is enabled (body position, search origin, found/made, exit corner),
so a future failure shows what the search did.

## Decisions

| # | Decision | Why |
|---|---|---|
| D180 | `Exporter.rehome` reads the body's size inside the lattice before it stamps the stack and adds the home tag, and `resize` multiplies that by 2^k | a non-living body is the same object before and after the export; once it carries the tag (or a scaled stack) `Bodies.size` already answers 2^k, and the size came out as 2^(2k). Right by accident at the default range (clamped to −3), wrong with −4/−5 enabled |
| D181 | A body is framed in the page of a paged lattice that holds its feet; below or above the pages it is framed in the bottom or top page (`ScaleFrame.frameLevel`) | the (x, z) lookup answers null for paged lattices (D106), so bodies of 1/16 and 1/32 matter moved unframed in the world and a falling 1/32 sand landed as a world block. A page's bands hold the neighbouring page's 16 border rows, so a body near a seam sees across it, and the next frame picks the page it has moved into. Outside the pages there is only air, as outside any level's height |
| D182 | `SelfTestRange` (index 9) is one part for both ends of the range: the coarse half runs with `maxLattice >= 4`, the fine half with `minLattice <= -4`; it starts at place tick 300 | the default runs keep their check counts; the part force-loads and generates far chunks (a lattice-5 body's region lies at world x 720,000), and queued at tick 0 that chunk loading delayed the chunks P5 expects loaded at tick 1 (4 P5 export checks failed in the one run that tried it) |
| D183 | `SelfTestP3Portals` takes an arrival's position in the tick the body first appears on the other side and switches its AI off | the arriving body is a new entity with a pig's goals and no test size; ten ticks later it may have strolled out of a 1/8 portal block. The portal code was right; the check was reading a later position |
| D184 | No change at 16x/32x to what a world block inside a big block does: unforced it is refused, forced (or by `/setblock`) the big block goes whole and the new block stands alone | D15/D82: big blocks are never split or chipped, at any coarse lattice; the self-test now checks exactly this at 16x and 32x (32768 covers become air) |
| D185 | Explosion expectations at 16x/32x follow 8.5 unchanged: the lattice pass has power P / 2^k, so TNT (4) cannot break a 16x or 32x block and a blast needs about 2^k to take a weak one | conserved scale: a 32x block is 32768 blocks of matter. The pass for TNT at 32x still runs (0.125 ≥ the 0.1 floor) and destroys nothing |
| D186 | Body scenarios at 16x/32x in this package: a falling mob and falling sand (one floor block each). Walking, swimming and the other P3 scenarios are not repeated there | a 12 x 4 floor of 32x blocks is 1.5 million covers per scenario; the frame code has no size-dependent branch between +2 and +5, and the two scenarios cover entering the frame, gravity, landing, deferred falls and a block written by a framed body |
| D187 | `SelfTestP8Ship` accepts `maxLattice >= 3` for the run's config | it checks that the file was read; the range is the script's choice |

D188, D189: not used.

## How verified

RUNTABLE

Portal part: PORTALRUNS

## Shared files touched outside this package's area

- `debug/SelfTestP8Ship.java`: one condition (`maxLattice >= 3`), D187.
- `debug/SelfTestPart.java`: `SelfTestRange` registered at index 9.
- `debug/SelfTestP3Portals.java`: arrival recording (D183).
- `scripts/selftest.sh`: `GB_SELFTEST_MAX_LATTICE`, `JAVA_HOME` default.
- `matter/Exporter.java`, `frame/ScaleFrame.java`, `frame/LatticePortals.java`
  (the log line): this package's fixes.
- Not touched: `scripts/golden.sh` (already has the default), `docs/DESIGN.md`,
  the store text, `client/`, `life/`, `item/`.

## Open items

1. **Store text "1/32x to 32x if you allow it"** (the integrator decides the
   wording; not edited here):
   - 16x and 32x: everything above is verified on the dedicated server. Not
     verified: the client at lattices 4 and 5 (golden images run at −3, −1, 1,
     3 only), hands (mining, placing, using) at 16x/32x, and bodies beyond the
     two scenarios (D186).
   - 1/16 and 1/32: blocks, fluids across page seams and now falling matter are
     verified on the server. Still open from P8-pages: the client shows pages
     of one tile under one key (P8-pages "not done" 2), so 1/16 and 1/32 are not
     playable in a client yet; `hands/Hands.java:300` still uses the (x, z)
     lookup (a hand action at a paged lattice gets no level). Until the client
     part is done the claim for the fine end should be narrowed (for example
     "1/8x to 32x") or marked experimental.
2. A framed body crossing a page seam (a fall from one page into the next) is
   not tested; D181 relies on the bands and on the next frame picking the new
   page. Living bodies at 1/16 and 1/32 are not tested either.
3. P7 "at night it walks to the bed … and sleeps in it" failed once in this
   session (the first −5..+5 run with the range part); it is the known P7
   villager flake (R4 life's area), not touched here.
4. P5's export checks at place tick 1 depend on their chunks being entity-loaded
   one tick after they are forced; extra chunk loading queued at tick 0 by any
   part breaks them (D182). A part that waits for its chunks would be sturdier.
5. The portal flake's fix rests on the mechanism, not on a reproduced failing
   run (see 3 above). If "second arrival" ever fails again, the new log lines
   (`lattice portal …`, `P3 rest portals: … arrived …`) show what happened.
