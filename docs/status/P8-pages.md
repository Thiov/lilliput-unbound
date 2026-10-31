# P8 Pages: vertical pages for 1/16 and 1/32 (status)

Updated 2026-10-31. Minecraft 26.3, Fabric and NeoForge. DESIGN.md 5.3, 5.4,
D16, D34, D35. Code in `src/common/java/gulliverblocks/lattice/LatticePages`
(pure arithmetic) and `LatticeGeometry.pages` / `LatticeGeometry.forPage`;
tests in `src/test/java/gulliverblocks/lattice/LatticePagesTest`.

## Done

1. **Page geometry (`LatticePages`).** For a fine lattice whose absolute range
   [absMin, absMax) is taller than a level (4064), `LatticePages.of(parentMinY,
   parentHeight, k)` gives the page count, the page height H, each page's own
   absolute range, its offset, the level layout (own range and both 16-block
   bands), band tests by row and by section, ownership (`owns`), which levels
   store a cell (`reaches`, own or band copy), which neighbour band an own cell
   is mirrored into (`nearEdge`: −1 below, +1 above), the page's logical height
   and the id suffix `/p<n>`. Null for every lattice that fits one level, so
   nothing changes for them. Results:

   | Dimension, lattice | absolute y | pages × H | page own ranges | level y (bands incl.) |
   |---|---|---|---|---|
   | Overworld −4 (1/16) | [−1024, 5120), 6144 | 2 × 3072 | [−1024, 2048), [2048, 5120) | [−1552, 1552) |
   | Overworld −5 (1/32) | [−2048, 10240), 12288 | 4 × 3072 | [−2048, 1024), [1024, 4096), [4096, 7168), [7168, 10240) | [−1552, 1552) |
   | Nether/End −4 | [0, 4096), 4096 | 2 × 2048 | [0, 2048), [2048, 4096) | [−1040, 1040) |
   | Nether/End −5 | [0, 8192), 8192 | 3 × 2752 | [0, 2752), [2752, 5504), [5504, 8192) | [−1392, 1392) |
   | every k ≥ −3, Nether/End −1..−3 | fits | none | (D16 layout unchanged) | |

2. **`LatticeGeometry.forPage(parent, pages, n)`** builds the `LatticeGeometry`
   of page n (min y and height including the bands, the page's offset as
   `yOffset`, so `toLevelY`/`toAbsY` and saving with the level work as for D16).
   `LatticeGeometry.compute` is unchanged and still returns null for a lattice
   that needs pages; the runtime asks `LatticeWorld.pages(k)` for those (D105).

3. **Runtime wiring, server side (plan steps 1, 2, 4, 5, 6, 9 partly).**
   - `LatticeIndex` has a `page` (−1 = unpaged), saved as `page` only when
     paged. `LatticeLevels.key(parent, k, tx, tz, page)` builds the id from
     `LatticePages.levelPath` (`/p<n>` only for pages); the saved-lattice scan
     walks one level deeper (7) so `.../<k>/<tx>_<tz>/p<n>/lattice.dat` is
     found; the level map sorts by page after the tile.
   - `LatticeLevel` has `page()` and `pages()`; `isBand(x, y, z)`,
     `isBandSection(sy)`, `nearEdge(x, y, z)` and `reaches(absX, absY, absZ)`
     add the page tests (identical to the (x, z) forms for unpaged levels).
     Every caller now passes y: `setBlock` (band writes forwarded),
     `rawSetBlock` (mirroring), the view's air read, the band block-entity
     read, `MixinBlockStateBands` (tick, random tick, neighbour and shape
     updates), `FluidMatter`, the split repair in `LatticeWorld`.
   - `LatticeWorld`: `pages(k)` (non-null only for k whose geometry is null and
     that pages), per-tile page arrays (`pageTiles`), `tile(k, tx, tz, page)`,
     `tileAt(k, absX, absY, absZ)`, `levelOrCreate(k, absX, absY, absZ)` (page
     = `pageOf(absY)`, geometry `forPage`), `adopt` by page, `tiles(k)` and
     `latticeLevels()` include pages. For an unpaged lattice the new overloads
     delegate to the old ones. `mirrorToNeighbours` and `initBands` go over
     the 26 neighbours (dy only for pages) with the 3-axis `reaches`;
     `copyChunk` skips page band sections of the source and copies only cells
     the target reaches; `verifyBands` also checks page band sections.
     All internal cell lookups (`at`, the sync write, light, band forward)
     route by y.
   - `LevelCellStore`: get, set, `inRange` (pages: `holds`) and
     `forEachStored` (each page's own rows only) route by y.
   - `TicketMirror` needed no change: it walks `latticeLevels()`, which now
     holds every page, and tickets by x/z only, so all pages of a tile column
     get the column's tickets.
   - Self-test: `scripts/selftest.sh` writes the run's
     `config/gulliver_blocks.json` on every run: defaults (−3..+3) unless
     `GB_SELFTEST_MIN_LATTICE` is set (`GB_SELFTEST_MIN_LATTICE=-5
     scripts/selftest.sh 26.3 fabric`). `debug/SelfTestPages` (index 6) does
     nothing unless −5 is enabled; with it: the Overworld 1/32 lattice has 4
     pages with the seam at y 4096 between pages 1 and 2, 1/32 stone at
     y 3000, 4094, 4095, 4096, 4097, 5000 is placed, reads back from the page
     owning its y (id ends `/p1` or `/p2`), each page's band holds the other's
     border cell, `verifyBands` is empty; 1/32 water from a source in page 2
     (y 4097, walled in on four sides) falls through the seam into a 3x3
     basin in page 1 (floor y 4094) and spreads there, bands still match;
     after the restart the cells, pages and bands are checked again.

## Not done (left for the next step)

1. Ticking in page bands (plan step 3): scheduled block ticks and random ticks
   in band rows are cancelled by `MixinBlockStateBands` (now by y); not done:
   scheduled fluid ticks in band rows (check `FluidMatter` / `FluidState.tick`
   paths), block-entity tickers in band rows (a band cell's block entity is
   the owner's, but a ticker could still be created for a band copy), and
   `tickChunk`'s random-tick section loop skipping band sections (only an
   optimisation once the cancel holds).
2. Client (plan step 7, P1): `LatticeChunkTracker` payload key and
   `ClientLatticeLevel` carry the page; the renderer uses the page's offset.
   With −4/−5 enabled today, pages of one tile would share a client key.
3. Callers outside the lattice package (plan step 8): `frame/ScaleFrame`
   still calls `levelOrCreate(k, x, z)` (null for paged k, so bodies are not
   framed at 1/16 and 1/32); `debug/SelfTest`, `SelfTestP1`,
   `command/GBCommands` use the (x, z) forms, fine for −3..+3.
4. Self-test scope: the plan's 1/32 redstone line across a page seam (water
   is done). No core check needed to become conditional on `w.minLattice()`:
   a full −5 run passes every part (see "How verified").

## Decisions

| # | Decision | Why |
|---|---|---|
| D100 | Pages are counted from the lattice's bottom (absMin), not aligned to absolute y 0 like tiles: count = ⌈total / 4032⌉, H = the smallest multiple of 32 ≥ total / count, the last page ends at absMax | a dimension's vertical range is fixed, unlike the horizontal one, so the fewest equal pages give the fewest seams: Overworld −4 has 2 pages and −5 has 4 (aligned 2048-high pages would give 4 and 7); 4032 = 4064 − two bands |
| D101 | Page level y = absolute y − absMin − n·H − H/2, so every page's own cells are level y [−H/2, H/2) with the bands just outside; H is a multiple of 32 | the same layout on every page, like D34's tile x; with H/2 a multiple of 16 each band is exactly one section, so "is this a page band" is a section test as "is this a tile band" is a chunk test. The offset is the page's D16 `yOffset`, saved with the level |
| D102 | Exactly the lattices that don't fit one level are paged, in any dimension; their levels are `.../<k>/<tx>_<tz>/p<n>`; all others keep their ids and layout | Nether and End at −4 are 4096 tall (> 4064), so they page too (2 × 2048; −5: 3 × 2752); ids of existing tiles stay valid |
| D103 | A page's logical height is the part of its level below the parent's logical top, clamped to [0, height] | the same rule as the unpaged layout (the parent's logical height in lattice units), per page |
| D104 | `LatticeGeometry.compute` keeps returning null for paged lattices until the runtime wiring lands | enabling −4/−5 before the wiring would create levels taller than a level can be; with null they stay unavailable exactly as today |
| D105 | `compute` stays null for paged lattices for good; `LatticeWorld` keeps a `LatticePages` per paged k beside `geometries[k]`, and each page level gets its own geometry from `forPage` | every caller that asks `geometry(k)` today means "the one level of k"; null keeps them away from paged lattices instead of handing them page 0's layout |
| D106 | Page levels live in a separate per-tile array (`pageTiles`), not in the unpaged tile map; the (x, z) lookups (`tile`, `tileAt`, `levelOrCreate`) answer null for paged k and the new (…, page) and (x, y, z) overloads delegate to them for unpaged k | the default lattices (−3..+3) run exactly the old code path, and a caller that hasn't been made y-aware can't pick a wrong page silently |
| D107 | Band logic is one rule over three axes: `isBand`, `nearEdge` and `reaches` take y, `mirrorToNeighbours` and `initBands` visit the 26 neighbours (dy only on paged levels), `copyChunk` copies only the source's own sections and only the cells the target reaches | a tile corner and a page seam are the same situation as a tile edge (D34), so the existing mirror and initial copy cover them; filtering by `reaches` keeps unpaged copies identical (a band chunk is always fully reached) |
| D108 | `TicketMirror` is unchanged: it iterates `latticeLevels()`, which holds every page, and tickets by x/z | pages are separate levels over the same world chunks, so each page needs exactly the tickets of its column (plan step 6 holds without code) |
| D109 | `scripts/selftest.sh` writes the run's `config/gulliver_blocks.json` every run, defaults unless `GB_SELFTEST_MIN_LATTICE` is set; `SelfTestPages` runs only with minLattice −5 | GBConfig rewrites the file at start, so a −5 run would otherwise leak into the next default run; the default runs stay −3..+3 and unchanged in check count |

## How verified

- Branch `worktree-agent-afa49b30473b7cbef` (based on main 600285c).
- `LatticePagesTest` (6 tests, all green): no pages for every lattice that fits
  (Overworld −3..+5, Nether −1..−3); Overworld −4 and −5 and Nether/End −4 and
  −5: counts, heights, page ranges and offsets as in the table; for every
  absolute y of each paged lattice: exactly one owning page, level/absolute
  round trip, own cells never in a band, the cell is copied into a neighbour's
  band exactly when `nearEdge` says so and only into that neighbour, the copy's
  level y is a band row inside the level and maps back; every band row of
  every page is the neighbour's border row and that neighbour mirrors it;
  bands are whole sections; level limits [−2032, 2032) hold.
  Logical height per page (Overworld −4: 3104 and 3088, 0 above the logical
  top). Level ids: unpaged tiles keep their id, pages get `/p<n>`, 6 path
  segments (inside the load scan's depth).
- `scripts/quickcheck.sh`: OK 26.3/fabric, OK 26.3/neoforge (build, all unit
  tests, mixin check).
- `scripts/selftest.sh 26.3 fabric` and `26.3 neoforge`, default config:
  PASS / PASS on both, 404 + 35 checks per loader, as on main (SelfTestPages
  is idle).
- `GB_SELFTEST_MIN_LATTICE=-5 scripts/selftest.sh 26.3 fabric`: PASS / PASS,
  429 + 48 checks (all parts run with −4/−5 enabled; 25 + 13 of them P8, all
  ok): 4 pages, cells on both sides of the seam in pages `p1`/`p2`, each
  page's band holds the other's border cell, `verifyBands` empty, water falls
  through the seam into the basin, all cells again after the restart (14
  lattice levels loaded).
- `GB_SELFTEST_MIN_LATTICE=-5 scripts/selftest.sh 26.3 neoforge`: PASS / PASS,
  429 + 48 checks, the same.
