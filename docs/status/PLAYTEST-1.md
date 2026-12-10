# Owner play-test 1 (2026-12-08, 21:16–21:25 CET) — findings

Setup (from the instance `PrismLauncher/instances/26.3 Gulliver Lilluputian`): Fabric 26.3,
Fabric API 0.169.0+26.3, `gulliver_blocks-2.0.0-alpha.0+fabric-26.3.jar` (main a2ab001),
`gulliver-1.6.0+scaleframe-eaad5fc+fabric-26.3.jar` (the Scale Frame provider installed),
singleplayer world "New World", default config (−3..+3). The owner switched between survival
and creative and resized through Gulliver: 1/4, 1/8 (21:23), then 1/2, 1, 2, 4, 8 (21:24).
The server log shows "Player Thioc1 standing on air - force-sending blocks below" at 21:23:41
and 21:23:54 (size 1/8, survival) and 21:24:30 (size 8).

This is the first time a person played the client. Most of P1/P4's client side had only run
in the golden harness, which places and photographs, but never walks, mines or holds items.

## Reports and first diagnosis

| # | Report (owner's words, shortened) | Likely cause | State |
|---|---|---|---|
| 1 | Walking up to or jumping on a scaled block: "spazzing", flickering, getting stuck | **Server-only frames for players.** With Gulliver's ScaleFrame API installed (new on 2026-12-08), `ScaleFrame.select` framed Gulliver-resized *players* on the server, while the client never frames (P3 open item "client prediction"). The client moves the player in world units with Gulliver's full-size rules, the server in lattice units with residual size → every step disagrees, the server corrects, the client snaps back; the "standing on air" lines are the server's side of that. | **Hotfix D240**: players resized by Gulliver are not framed until the client predicts frames. Mobs keep frames. **Not enough**: the re-test still jitters at size 1, see the root cause below (markers have no collision shape on the client). |
| 2 | Breaking a scaled block: it disappears instantly instead of cracking like a normal block at that scale | P4 left "mining has no client prediction and no break particles"; held mining is server-driven. Check: does the client target the lattice cell (see 4) — if it targets the world marker instead, vanilla's own mining path runs on the marker. Also creative breaks instantly by design. | Open (round 5) |
| 3 | The dropped item shows at normal size and with a wrong-looking texture | Item entities of another scale render with vanilla's item renderer at full size: no client render scaling by `ItemScale` was built (P1/P6 client work). "Wrong texture": unverified, look at the item's model with the scale component (and whether the drop is the right item). | Open (round 5) |
| 4 | Hovering a scaled block shows a whole-block outline; breaking looks wrong | The outline is the world marker's (a full cell), so the client's lattice targeting (`hands/Aim`, `LatticeTargeting`) didn't win in play. The golden harness checks targeting from a fixed camera only. Check with a real player: hit-result replacement, the client's `minLattice`, Gulliver's reach changes, the player's own size. | Open (round 5) |
| 5 | Items and blocks held in the hand are not scaled | Not built: held-item rendering by item scale (DESIGN 16.1 puts it in Gulliver via `gulliver.api.ItemScale`; neither mod has it). | Open (round 5) |
| 6 | Swimming in scaled water doesn't work | For a small Gulliver player the server framed the body but the client didn't (cause 1): the client sees no water. With the hotfix a small player isn't framed, so swimming depends on the world-scale fluid of markers (P2a "markers present fluid for physics"). Re-test; framed swimming for players needs the client frames. | Re-test after the hotfix |

## For the next session

The fix round starts here. Reproduce each item in a client run (game windows are allowed):
extend the golden harness with a *player* scenario (walk into and jump onto 1/2 and 2x blocks,
mine a 1/2 block in survival, drop and look at the item, hold a scaled item, swim in 1/8 and
8x water) at sizes 1, 1/8 and 8 with the Gulliver jar on the run classpath
(`-PgulliverJar=...`), and compare the client's position with the server's every tick. The
real fix for 1 and 6 is client-side frame prediction for players (P3 open item), after which
D240 can be lifted.

## Re-test after D240 (21:35–21:38 CET): still jitters — root cause found

The owner re-tested with the D240 jar at **size 1** (and 2): walking into or jumping onto
scaled blocks still jitters; the server logged "standing on air" at 21:36:19 right after
1/2 and 1/4 content was placed. **Cause (confirmed in the code):** the collision, outline
and support shapes of the `split`/`cover` marker blocks come from `seam/Seams.shape`, and
`Seams.site(level, pos)` answers only for a `ServerLevel` or a `LatticeLevel`; for the
client's `ClientLevel` it returns null, so **on the client every marker has an empty
collision shape** (and an empty support shape). The client lets the player walk into and
stand inside split/covered cells, the server collides with the real shapes and corrects:
rubber-banding at every size, "standing on air", getting stuck. D240 only removed the
second, Gulliver-player-only mismatch. This probably also explains report 4 (outline) and
part of 2 (the client targets/mines the marker with vanilla's path).

**Fix (round 5, first task):** compute marker shapes on the client from the client
lattice levels (`client/ClientLatticeLevel`, keyed by lattice and tile, D68): for a split
cell the union of the finer lattices' block shapes inside it (recursively, scaled 2^k),
for a cover the slice of the coarser owner's shape — the same rules as the server's
`splitShape`/`coverShape`, but reading client block states instead of the octree (or send
the octree's marker shapes with the chunk). Then a client run with a walking player at
sizes 1, 1/8 and 8 that compares the client's and the server's positions every tick.

## Round 5 (2026-12-10): fixed and verified

Everything below is measured by the new player scenario (`scripts/playtest.sh`,
`docs/status/R5-client.md`), which drives a real player in survival on both loaders,
with and without Gulliver.

| # | Cause found | State |
|---|---|---|
| 1 | Markers had no shapes on the client (D242). | **Fixed**: 0 server corrections walking onto 1/2 slabs, jumping onto 1/2 blocks, into a 2x wall, over 1/8 pebbles, at size 1 and 1/8 (baseline without the fix: 52–60 corrections). |
| 2 | Size 1 on 1/8 blocks: the sweep rule took the whole world cell in one quick action (by design then); creative breaks at once by design; at 8x the ratio law makes 1/2 blocks very fast. NeoForge with Gulliver mined 8x/64x too slowly (D244). | **Fixed** (D245: a normal player mines 1/8 blocks one by one; D244). Measured: a 1/2 dirt by hand 8 ticks with crack stages, a 2x stone 12 ticks, a 1/8 log 8 ticks with the other 1/8 log of the cell left standing; a 1/8 player chips a 1/8 dirt piece in 16–17 ticks (vanilla's 15 + 1) with the crack on the piece (D243). |
| 3 | No client item rendering by scale. | R5 items package (D260–D269). |
| 4 | The whole-cell outline was the sweep's (D245); covers could also win the pick (D242). | **Fixed**: outlines measured 0.5 (1/2 block), 2.0 (2x block), 0.125 (1/8 chip piece and 1/8 log). |
| 5 | Not built. | R5 items package. |
| 6 | 8x water at size 1 and normal water at 1/8 swim (measured); a 1/8 pond at 1/8 does not (an unframed tiny sees only the world cells' aggregate water). | Client frame prediction, R5 frames package (D250–D259). |

