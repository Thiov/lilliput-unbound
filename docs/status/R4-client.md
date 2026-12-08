# R4 client — status (2026-12-08)

Round 4, package "R4 client" (decisions D200–D209): the P1 targeting miss
at coarse lattices, and the golden harness extended by crumbling,
transparency (classic and OIT), a block-entity animation and night.
Minecraft 26.3, Fabric and NeoForge.

## Done

### 1. Targeting missed every coarse block seen against the sky — fixed

**Cause: `hands/Aim.beats`, not the check and not the coordinate mapping.**
`LatticeTargeting.pick` starts with "best distance = infinity" when
vanilla's own pick is a MISS. `Aim.beats` treats distances within one part
in 10^9 as a tie and gives a tie to the finer lattice; its tolerance was
computed from `max(d, bestD)`, which is infinite when nothing was hit yet,
so *every* first hit counted as a tie with "nothing". A tie goes to the
finer lattice, and "nothing" was recorded as lattice 0: fine hits (k < 0)
won, coarse hits (k > 0) lost. So a 2x or 8x block could only be targeted
when a vanilla block or a finer lattice block was hit behind it in reach;
against the sky (the harness's void world, any big block seen from above
or at a ledge) the crosshair stayed a vanilla MISS. The transform, the
eye position in level units and the clip were right all along (the
diagnosis the harness now logs on a miss showed the lantern in the ray's
path in the client lattice level).

Fix: with no hit so far, any real hit wins (`Aim.beats`, D200); unit test
`AimTest.nearestHitWinsTiesGoFiner` extended (the old test only tried a
fine lattice against infinity). The harness's targeting and outline checks
now pass at -3, -1, 1, 3 on both loaders.

### 2. Golden harness: crumbling, transparency, block-entity animation, night

`scripts/golden.sh 26.3 <loader> [keep]` as before; it now takes six
pictures per lattice (0, -3, -1, 1, 3) in one visit of each scene (D201):

| Picture (`golden_[<stage>_]<k>.png`) | What is set up | Extra checks |
|---|---|---|
| plain (`golden_<k>`) | the reference scene, noon (unchanged) | light values, pool (as before) |
| `crumbling` | breaking progress 7 on coarse dirt, glass, leaves, grass and the chest, reported through each block's own level (`destroyBlockProgress`, the way mining does) | differs from the plain picture |
| `transparency` | red, blue and lime stained glass and ice added in front of and above the pool, the chest, the lantern and each other; classic translucency | differs from the plain picture |
| `oit` | the same with "improved transparency" switched on | — |
| `animation` | the chest's lid opened by a block event in its level; picture with the lid fully open | lid state on the way and at the picture (below); differs from the transparency picture |
| `night` | `time set midnight`: the lantern's block light, stars, moonlight | differs from the plain picture |

Every picture of a lattice is compared with the same stage's lattice-0
picture of the same run, with the existing thresholds (tolerance 12 per
channel, at most 0.5 % of the pixels). New in the comparison:

- Coarse lattices are judged with the distance fog taken out (D202). The
  8x scene is 8x as far away, so fog mixes about 4.3 % of the fog colour
  into it: dark pixels move by more than the tolerance (the crumbling
  overlay makes many pixels dark: 0.57–0.63 % over tolerance at 8x, above
  the limit, all of it on dark texels). The fog is fitted as one straight
  line per channel and capped at 8 %; both numbers are logged.
- Each stage's picture must differ from the picture without it in at
  least 0.1 % of the pixels, at every lattice including 0: a stage whose
  effect is missing everywhere would otherwise match itself.
- Animation: 6 ticks after the block event the lid must be between closed
  and open and within 0.25 of the lattice-0 lid at that tick (the event
  comes in its own packet, one or two ticks later), and fully open at the
  picture (D205).
- The harness holds vanilla's random block-light flicker at zero (golden
  runs only, `MixinLightmapGolden`, D203): at night it is most of what the
  picture shows.

Mod changes that came out of it:

- **Crumbling of block-entity blocks** (was open in P1: "not passed to
  their renderers yet"): a lattice chest being broken now gets vanilla's
  overlay from its renderer, with the lattice pose (D206). In the pictures
  the chest's cracks are alike at -3..3.
- Nothing else needed a fix: crumbling on lattice blocks, classic
  translucency, the OIT passes, the lid animation (block event → client
  lattice level → client ticker) and night light were right on the first
  run of each.

Golden pictures of the last Fabric run: `docs/status/golden/` (30 files).

### 3. Other P1 open items

Not done (time): "an early lattice-3 chunk send" and "border light work
on the server thread". Unchanged from `docs/status/P1.md`.

## Decisions (D200–D209)

| # | Decision | Reason |
|---|---|---|
| D200 | `Aim.beats`: when nothing is hit yet (best distance infinite), any hit at a finite distance wins, whatever its lattice | the relative tie tolerance of an infinite distance is infinite, so every first hit "tied" with nothing and coarse lattices lost the tie; a tie rule only makes sense between two hits |
| D201 | The harness takes all pictures of a lattice in one visit, as stages (plain, crumbling, transparency, oit, animation, night); each stage's reference is the same stage at lattice 0 in the same run; each stage must also differ from the picture without it (0.1 % of the pixels) | one chunk load and one light settle per scene; nothing stored that goes stale with a texture or shader change; a missing effect cannot pass by being missing at lattice 0 too |
| D202 | Pictures of coarse lattices (k > 0) are judged after taking out distance fog: a least-squares line per channel (b = (1 − f)·a + f·F), f capped at 8 %; fine lattices are judged plain; the plain numbers are still logged | fog in world distances is intended (D61) and is not a uniform shift: it moves dark pixels most, which put the 8x crumbling picture over the limit; a capped linear fit cannot hide a missing or misplaced block (unit test) |
| D203 | Golden runs hold the lightmap's block-light flicker at zero | vanilla changes block-light brightness by a random amount every tick; two night pictures would differ by chance |
| D204 | The night picture shows the scene's own lantern only; no world light source beside a lattice scene | a world light beside a scaled scene is not scale-equal to anything at lattice 0 (15 blocks of reach are 120 cells at 1/8); composed light is covered by the light-value check |
| D205 | Block-entity animation is checked by state on the way (lid openness 6 ticks after the event, ±0.25 against lattice 0) and by a picture of the finished animation; no picture mid-animation, no bell or enchanting-table picture | a frame mid-animation depends on the partial tick of the frame; the lid's end state and its progress are deterministic |
| D206 | A lattice block entity's renderer gets the breaking progress of its block with the pose translate(block − camera) · scale(2^k) | vanilla gives chests' cracks through the renderer's extraction, not through the block-model overlay; the pose is the same one the renderer draws with |
| D207 | "Improved transparency" is switched through the option at run time and has its own picture per lattice | the OIT stages are a separate draw path of the lattice renderer (own passes and pipelines) |
| D208 | `scripts/golden.sh`: default time limit 600 s (was 420), more result lines printed | a run is now about 3 minutes after start-up |
| D209 | The two optional P1 items (early lattice-3 chunk send, border light on the server thread) are left for the next round | time; neither blocks the play-test |

## How verified

- `scripts/quickcheck.sh`: OK on both loaders (build, JUnit incl. the new
  `AimTest` cases and `GoldenCompareTest.distanceFogIsTakenOutAndNothingElse`,
  mixin checker incl. `MixinLightmapGolden`).
- `scripts/golden.sh 26.3 fabric` and `… neoforge`, fresh world, final
  state: **PASS** on both, 41 client checks ok, 0 failed, 24 picture
  comparisons match. Pixels over tolerance (plain; for coarse lattices
  "→" the judged number with fog taken out):

| Stage | -3 | -1 | 1 | 3 |
|---|---|---|---|---|
| plain, Fabric | 0.000 % | 0.000 % | 0.000 → 0.000 % | 0.089 → 0.000 % |
| plain, NeoForge | 0.007 % | 0.011 % | 0.000 → 0.000 % | 0.089 → 0.000 % |
| crumbling, Fabric | 0.007 % | 0.011 % | 0.000 → 0.000 % | 0.569 → 0.073 % |
| crumbling, NeoForge | 0.000 % | 0.000 % | 0.000 → 0.000 % | 0.633 → 0.077 % |
| transparency, Fabric | 0.000 % | 0.000 % | 0.000 → 0.000 % | 0.038 → 0.000 % |
| transparency, NeoForge | 0.000 % | 0.000 % | 0.000 → 0.000 % | 0.005 → 0.000 % |
| oit, Fabric | 0.000 % | 0.000 % | 0.000 → 0.000 % | 0.005 → 0.000 % |
| oit, NeoForge | 0.000 % | 0.000 % | 0.000 → 0.000 % | 0.005 → 0.000 % |
| animation, Fabric | 0.000 % | 0.000 % | 0.000 → 0.000 % | 0.005 → 0.000 % |
| animation, NeoForge | 0.000 % | 0.000 % | 0.000 → 0.000 % | 0.038 → 0.000 % |
| night, Fabric | 0.000 % | 0.000 % | 0.000 → 0.000 % | 0.000 → 0.000 % |
| night, NeoForge | 0.000 % | 0.000 % | 0.000 → 0.000 % | 0.001 → 0.000 % |

  Worst judged difference: 0.077 % (crumbling, lattice 3, NeoForge; limit
  0.5 %). Fog measured: 0.6 % at 2x, 4.1–4.4 % at 8x. Effect present
  (differs from the picture without it): crumbling 1.56–1.63 %,
  transparency 5.06–5.07 %, animation 0.61–0.62 %, night 98–99.9 %, alike
  at every lattice. Lid 6 ticks after the event: 0.6 at lattice 0, 0.4–0.5
  at the lattices; 1.0 at every picture. Targeting and outline: ok at
  -3, -1, 1, 3. Light and pool checks as before (D166 shade values
  unchanged: 18 at 2x, 35 at 8x).
- Looked at the pictures (crumbling at 0, -3, 3; oit at 0, -3; animation
  at 0, 1; night at 0, 3): cracks on all five blocks at the right size,
  stained glass and ice sorted and tinted like lattice 0, the lid open,
  the lantern lighting its surroundings at night; no holes or misplaced
  parts.
- Server self-tests: see "Self-test counts" below.

## Self-test counts

`scripts/selftest.sh 26.3 <loader>`, final state, `selftest ok` /
`selftest FAIL` lines in the place and verify logs. The machine ran three
other worktrees' self-tests at the same time (load average about 30).

| Run | Place | Verify | Result |
|---|---|---|---|
| Fabric, run 1 | 797 ok, 3 FAIL | 58 ok | FAIL: the three P7 villager checks (night bed, morning, iron golem), the known flake |
| Fabric, run 2 | **800 ok, 0 FAIL** | **58 ok, 0 FAIL** | PASS |
| NeoForge, run 1 | 799 ok, 1 FAIL | 58 ok | FAIL: P3 portal "second arrival" at lattice -3, the known flake |
| NeoForge, run 2 | 798 ok, 2 FAIL | 58 ok | FAIL: the same portal check at lattices -3 and -1 |
| NeoForge, run 3 | **800 ok, 0 FAIL** | **58 ok, 0 FAIL** | PASS |

Both loaders reach the baseline (800 + 58, zero failures). The failures of
the other runs are the two flakes `docs/SESSION_PROMPT.md` lists, in server
code this package does not touch (its only change outside the client is
`Aim.beats`, which only the client's targeting calls); the portal one also
showed at lattice -1 here, not only at -3 as recorded. They came up in 3 of
5 runs under this load, more often than the recorded rates.

## Open

- **Owner's play-test** (nothing here replaces it): targeting big blocks
  in real play (from the ground, against the sky, at reach limits, with a
  world block or finer block behind); mining a 2x/8x block and a lattice
  chest and watching the cracks; translucent lattice blocks in front of
  and behind *world* translucents (water behind 1/8 stained glass and the
  other way round) with and without improved transparency, the harness
  only compares scale-equal scenes, where everything translucent is in one
  lattice; bells, enchanting tables, campfires, signs at lattices; night
  with world torches next to lattice builds.
- Breaking progress on the client's lattice levels never expires (vanilla
  drops an entry 400 ticks after its last update); it is only removed by
  progress -1 or ≥ 10. Not culled by distance either (vanilla: 32 blocks).
- Not photographed: a frame mid-animation, particles, the breaking overlay
  of a block-entity block other than the chest.
- The two optional P1 items (D209), and the rest of P1's open list
  (async meshing, impostor LOD, marker occlusion bits, particle size,
  `animateTick`).
- `docs/status/golden/` now holds 30 pictures (8 MB); they are copies for
  looking at, the harness never reads them.

## Shared files touched outside the client area

- `hands/Aim.java` (`beats`: two lines, the targeting fix) and
  `src/test/java/gulliverblocks/hands/AimTest.java` (four asserts).
- `scripts/golden.sh`: time limit 600, result lines, one comment. The
  `JAVA_HOME` default line was already there and is unchanged.
- New: `mixin/client/MixinLightmapGolden.java` (`gb$r4cSteadyBlockLight`).
- Client area: `client/LatticeGoldenImages`, `GoldenCompare`,
  `LatticeRenderer`, `ClientLatticeLevel`; test `GoldenCompareTest`.
