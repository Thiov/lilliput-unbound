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
   that needs pages, so with the default config (−3..+3) and even with −4/−5
   configured, the running mod behaves exactly as before (−4/−5 get no level).

## Not done (left for the next step)

The runtime wiring of pages; this session's time box ended after the geometry.
In order, with the call sites found:

1. `LatticeIndex`: a `page` field (−1 = unpaged), saved as `page` only when
   paged; `LatticeLevels.key(parent, k, tx, tz, page)` appends
   `LatticePages.idSuffix(n)` only for paged lattices; the load scan accepts
   `.../<k>/<tx>_<tz>/p<n>`.
2. `LatticeLevel`: `page` and `pages` fields; `isBand(x, y, z)` = tile band or
   `pages.isBandY(y)`; `nearEdge(x, y, z)` and `reaches(absX, absY, absZ)` add
   the vertical tests from `LatticePages`. Callers that pass (x, z) today:
   `setBlock` (forward band writes), the view at the band block-entity read
   and the air read, `MixinBlockStateBands` (tick, random tick, neighbour and
   shape updates), all must pass y.
3. Ticking (D34 rule "band chunks never tick"): page bands are whole sections
   inside chunks that do tick, so the chunk-level gates don't cover them:
   `MixinServerLevelBands` (cancels `tickChunk` for band chunks) and
   `LatticeLevel.shouldTickBlocksAt(long chunkPos)` (gates scheduled block and
   fluid ticks per chunk) stay for tile bands; page bands need position-level
   gates: skip band sections in `tickChunk`'s random-tick section loop (or rely
   on the `randomTick` cancel of `MixinBlockStateBands`), drop scheduled ticks
   whose position is a band row (the `tick` cancel there does that for blocks;
   check fluids), and make sure no block-entity ticker runs in band rows (a
   band cell's block entity is the owner's, `getBlockEntity`).
4. `LatticeWorld`: tiles keyed by (tx, tz, page) (a per-page map per lattice);
   `tile(k, tx, tz, page)`, `tileAt(k, absX, absY, absZ)`,
   `levelOrCreate(k, absX, absY, absZ)` (page = `pages.pageOf(absY)`, geometry
   `forPage`); `mirrorToNeighbours` and `initBands` over the 26 neighbours
   (dx, dy, dz in −1..1, tile × page corners included) using the 3-axis
   `reaches`; `initBands` copies band sections for vertical neighbours;
   `verifyBands` checks band sections too. `geometries[k]` stays null for paged
   lattices; a `LatticePages[]` holds theirs.
5. `LevelCellStore` routes by y too (its `tileAt`/`levelOrCreate`/`geometry`
   uses: get, set, box mapping, the y offset of `levelPos`).
6. `TicketMirror`: every existing page of a tile column gets that column's
   tickets (pages are separate levels over the same world chunks).
7. Client (P1): `LatticeChunkTracker` payload key and `ClientLatticeLevel`
   carry the page; the renderer uses the page's offset. Coordinate with P1.
8. Callers outside the lattice package: `debug/SelfTest` (14), `SelfTestP1`
   (4), `command/GBCommands` (1).
9. Self-test: `scripts/selftest.sh` writes
   `versions/26.3/<loader>/run/config/gulliver_blocks.json` (`GBConfig` reads
   `<configDir>/gulliver_blocks.json` once at start) with `minLattice: -5`,
   other values default; `debug/SelfTestPages` (index 6,
   `SelfTestPart.origin(6)`) runs only when −5 is enabled: a 1/32 block placed
   and back after the restart, a 1/32 redstone line and water crossing a page
   seam behave as within a page, `verifyBands` empty. Core checks that assume
   −3 is the finest lattice become conditional on `w.minLattice()`.

## Decisions

| # | Decision | Why |
|---|---|---|
| D100 | Pages are counted from the lattice's bottom (absMin), not aligned to absolute y 0 like tiles: count = ⌈total / 4032⌉, H = the smallest multiple of 32 ≥ total / count, the last page ends at absMax | a dimension's vertical range is fixed, unlike the horizontal one, so the fewest equal pages give the fewest seams: Overworld −4 has 2 pages and −5 has 4 (aligned 2048-high pages would give 4 and 7); 4032 = 4064 − two bands |
| D101 | Page level y = absolute y − absMin − n·H − H/2, so every page's own cells are level y [−H/2, H/2) with the bands just outside; H is a multiple of 32 | the same layout on every page, like D34's tile x; with H/2 a multiple of 16 each band is exactly one section, so "is this a page band" is a section test as "is this a tile band" is a chunk test. The offset is the page's D16 `yOffset`, saved with the level |
| D102 | Exactly the lattices that don't fit one level are paged, in any dimension; their levels are `.../<k>/<tx>_<tz>/p<n>`; all others keep their ids and layout | Nether and End at −4 are 4096 tall (> 4064), so they page too (2 × 2048; −5: 3 × 2752); ids of existing tiles stay valid |
| D103 | A page's logical height is the part of its level below the parent's logical top, clamped to [0, height] | the same rule as the unpaged layout (the parent's logical height in lattice units), per page |
| D104 | `LatticeGeometry.compute` keeps returning null for paged lattices until the runtime wiring lands | enabling −4/−5 before the wiring would create levels taller than a level can be; with null they stay unavailable exactly as today |

## How verified

- `LatticePagesTest` (5 tests, all green): no pages for every lattice that fits
  (Overworld −3..+5, Nether −1..−3); Overworld −4 and −5 and Nether/End −4 and
  −5: counts, heights, page ranges and offsets as in the table; for every
  absolute y of each paged lattice: exactly one owning page, level/absolute
  round trip, own cells never in a band, the cell is copied into a neighbour's
  band exactly when `nearEdge` says so and only into that neighbour, the copy's
  level y is a band row inside the level and maps back; every band row of
  every page is the neighbour's border row and that neighbour mirrors it;
  bands are whole sections; level limits [−2032, 2032) hold.
  Logical height per page (Overworld −4: 3104 and 3088, 0 above the logical
  top).
- `scripts/quickcheck.sh`: OK 26.3/fabric, OK 26.3/neoforge (build, all unit
  tests, mixin check).
- `scripts/selftest.sh 26.3 fabric` and `26.3 neoforge`: PASS / PASS (place,
  verify) on both, default config. No runtime behaviour changed; there is no
  `SelfTestPages` yet (it needs the wiring above).
