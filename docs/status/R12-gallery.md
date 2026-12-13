# R12 gallery — store-page pictures (round 12; D463–D465)

The owner asked for new gallery pictures for **Gulliver Unbound**'s CurseForge/Modrinth page (phase 1) and
later for **Lilliput Unbound** (phase 2, at the end of this note).
Gulliver's pictures show only Gulliver 1.7.0 (the release jar) and vanilla: Lilliput runs in the dev client but
nothing of it is in view (no scaled blocks or items, badges, wand, Press, lattice). The player wears the owner's own
skin. `GB/` = `src/common/java/gulliverblocks/`.

## What was built

- **Debug skin** (`GB/client/DebugSkin`, `GB/mixin/client/MixinAbstractClientPlayerDebugSkin`, 26.3 only, whole
  file): `-Dgulliver_blocks.skin=/abs/skin.png -Dgulliver_blocks.skinModel=classic|slim` (gradle `-Pskin=...
  -PskinModel=...`; `scripts/gallery.sh` passes `GB_GALLERY_SKIN` / `GB_GALLERY_SKIN_MODEL`). The local player's
  `AbstractClientPlayer.getSkin()` answers that PNG as a `PlayerSkin` (registered once as a dynamic texture on the
  client thread, prepared the way vanilla prepares a downloaded skin: 64 x 32 converted, the base layer opaque) with
  the given model. Everything that draws the player asks there: the body in the world, the first-person arms
  (`FirstPersonHandsAndItemsRenderer` reads the render state's skin) and screens that draw the player (inventory,
  Gulliver's starter-size picker). Without the property the mixin returns at once and nothing changes.
- **Picture client** (`GB/client/GalleryShots`, mixins `MixinMinecraftGallery` (tick, frame), `MixinCameraGallery`
  (free camera, field of view), `MixinQuickPlayGallery` (creates the world), `MixinMouseHandlerGallery` (where screens think the mouse is), all 26.3
  only): `-Dgulliver_blocks.gallery=
  <plan>` (gradle `-Pgallery`, `-PgallerySeed`) opens the singleplayer world "gallery" with normal generation and the
  seed, and runs a plan of one command per line: server commands (`cmd`/`qcmd`), waits and `settle` (until the
  client has the chunks around the camera and the meshing queue stayed empty), a free camera (`cam`, `camat`,
  `campl`/`campy` relative to the player, `camg` above the ground), the camera type, HUD, GUI scale, the player's view
  and keys (`look`, `lookat`, `key NAME down|up|click`, Gulliver's keys by mapping name), ground-relative `tpg`,
  `setg`, `sumg`, `pulse` (a key held one tick in N), `hide on|off` (the local player not drawn: the "without" frame of
  a pair, MixinEntityRenderDispatcherGallery), Gulliver's starter picker by reflection (`starter pick N`) and where screens think the mouse is
  (`mouse`), and `shot NAME` (the finished frame of the main render target, saved as PNG, with `NAME.txt`: the camera
  and the player at that frame, which `composite.py` uses to find the player in a frame). A plan ending in `repl` (or
  the value `repl`) keeps the game open and runs every file put into `run/gallery/inbox` (answers and command
  feedback in `run/gallery/out.txt`): that is how the shots were framed, one batch at a time. `newworld SEED` leaves
  and creates "gallery_SEED" (seed scouting in one session). The full command list is the class comment.
- `scripts/gallery.sh <mc> <loader> <plan|repl>`: fixed client options (960 x 540 window = 1920 x 1080 frames on the
  Retina screen, no chunk fade-in, clouds on, GUI scale 4), the client lock, Gulliver from `GB_GULLIVER_JAR`.
- `scripts/gallery/gulliver*.plan`: the seven pictures, one file each, and `gulliver-setup.plan`;
  `scripts/gallery/composite.py` (picture 6) and `scripts/gallery/gulliver-publish.sh` (copies the chosen frames and
  composes picture 6 into the output folder).

## Decisions

| # | Decision | Why |
|---|---|---|
| D463 | The debug skin is a client-only system property for the local player's `getSkin()`, 26.3 only, read once on the client thread with vanilla's skin preparation; off (no lookup, no texture) unless the property is set | the dev client is offline (default skin by UUID); one hook covers world, arms and screens because they all read the same `PlayerSkin`; other players and mannequins keep theirs so a test with two players stays honest |
| D464 | Store pictures are real game frames only; "every size together" is laid together from frame pairs of the one player taken a few frames apart with the player drawn (third person) and not drawn (first person, HUD hidden), nothing painted or labelled | there is one player; mannequins or armor stands would not be the player; where a pair differs is exactly the player and its shadow, so each body in the picture is the game's own drawing of it |
| D465 | The pictures are made by a plan-driven client (GalleryShots) rather than a fixed tour like ShowcaseTour | shots need framing by eye; a plan file can be sent piece by piece to an open game (repl) and the same files retake every picture unattended |

## The pictures (phase 1)

Output: `minecraft-ports/_curseforge-logos/gulliver-gallery/` (`01-giant.png` ... `08-glide.png`, the alternatives
`08-glide-b.png`, `08-glide-front.png`, `08-glide-front-above.png`, `captions.md`).
World: seed `lilliput`, the plains village around (-896, -288) in a bend of a river with savanna on the far bank;
time 7500, clear weather, peaceful; Gulliver 1.7.0 (`gulliver-1.7.0+fabric-26.3.jar` from the v1.7.0 release).

| # | File | What | How it was made |
|---|---|---|---|
| 1 | `01-giant.png` | Grow up to 8x | 8x (14.4 m) at the village's west edge; the camera low on the far side of the meadow (its tall grass cleared), the nearest house at the giant's distance so its roof is at the giant's knee; four NoAI villagers at its feet looking up. A first framing with the house nearer the camera made the giant look ~3x (integrator feedback), hence this one. |
| 2 | `02-tiny.png` | Shrink down to 1/8 | 1/8 on a laid-out patch of the field by the river (grass, tall grass, poppy, cornflower, oxeye daisy, dandelion), a NoAI chicken behind it; camera 0.19 above the ground (the 1/8 eye height), FOV 50. |
| 3 | `03-starter.png` | Pick your starting size | `/gulliver starter reset` opens Gulliver's picker; `starter pick 1` (Normal); the model faces the viewer (`mouse` puts where the game thinks the mouse is on its head); first person behind it so the blurred world shows no body; GUI scale 4. |
| 4 | `04-raft.png` | Tiny tricks | 1/8 in survival holding a lily pad on the river: Gulliver's raft (the pad drawn as a disc under it); two vanilla lily pads and flowers on the bank for scale. A paper glide was tried too (`p*` frames in the scout runs): in one still it reads as "holding paper", not as flying, so the raft alone. |
| 5 | `05-breath.png` | Giant's breath | 4x holding G while its head turns along a row of fires, candles and campfires (`look` per frame); frame 04 of ten: the gust leaving the mouth, the far end of the row out and smoking, the near end still burning. |
| 6 | `06-sizes.png` | Every size together | 8, 2, 1, 1/2, 1/8 on the savanna by the river (grass cleared), one camera; `composite.py` lays the five bodies (each a pair of frames, D464) over one background, far to near. |
| 7 | `07-carry.png` | Carry | 4x picks up a fox (V: right shoulder), a villager (V: left shoulder) and a white cat (hand) with sneak + use (owner's addition); frame j of ten: an elevated camera close in front, a little to the giant's right, so the fox, the cat in the raised hand and the villager beside the head all read at gallery size (from further left the fox hides behind the hand, from further right the villager behind the head). |
| 8 | `08-glide.png` (and `08-glide-b.png`) | Paper glider (owner's addition) | 1/8 holding normal paper steps off a post three oak logs high (a fence's collision is half a block above its drawn top, so a tiny on a fence floats visibly) with forward held one tick in four (`pulse`), a gentle slope of ~3.7 blocks; a pair of frames (`hide on`) every ~24 ticks from one camera beside the path, frames 01-07 laid together by `composite.py` (the player found in each frame from the shot's sidecar). `08-glide-b.png`: frame 03 of the same glide filmed from below beside the player, the post behind it. From the front (owner, `gulliver-08-glide-front.plan`, the camera moving with the player): `08-glide-front.png` from below (frame below_03: against the sky, the post under it, the face visible, the paper a grey wing seen from beneath) and `08-glide-front-above.png` from above (frame above_05: the paper's white top, the face under it, the shadow far below). Gently below or above, the post stands right behind the player in the line of sight; the cameras are steep enough (about 50 degrees) to put it under or behind the view. From above, the paper reads best as a sheet of paper; late frames from above look grounded (no shadow in view). The first attempt (one still) read as "holding paper", the first time-lapses had the tiny too small or landing after one block (a fence one high, a dirt-path step). |

## Verification

`scripts/quickcheck.sh 26.3/fabric 26.3/neoforge 26.2/fabric 1.21.11/fabric`: OK (the new files are whole-file
`MC >= 26.3`, so the other targets only prove they drop out cleanly; no shared code changed). The skin, the picture
client and all seven pictures were run on 26.3 Fabric with Gulliver 1.7.0 (several full and partial runs, see
above); NeoForge only builds (no NeoForge client run).

## How to retake them

```bash
export JAVA_HOME=$HOME/.gradle/jdks/eclipse_adoptium-25-aarch64-os_x.2/jdk-25.0.3+9/Contents/Home
GH_TOKEN=$(gh auth token --user Thiov) gh release download v1.7.0 -R Thiov/gulliver -p 'gulliver-1.7.0+fabric-26.3.jar' -D /tmp/gjar
GB_GALLERY_SEED=lilliput GB_GULLIVER_JAR=/tmp/gjar/gulliver-1.7.0+fabric-26.3.jar \
  GB_GALLERY_SKIN=/abs/_curseforge-logos/lilliput-gallery/skin-Thioc1.png GB_GALLERY_SKIN_MODEL=classic \
  scripts/gallery.sh 26.3 fabric scripts/gallery/gulliver.plan        # one game window, ~20 min on a loaded machine
scripts/gallery/gulliver-publish.sh       # GB_GALLERY_BREATH=00..09 GB_GALLERY_CARRY=a..j GB_GALLERY_GLIDE=a:01,..,07|b:NN
```

To frame a shot by hand: `scripts/gallery.sh 26.3 fabric repl` (same variables, `GB_GALLERY_KEEP=1` keeps the last
world), then write batches into `versions/26.3/fabric/run/gallery/inbox/<name>.txt` (end one with `ack ID` and wait
for `run/gallery/ack/ID`) and look at `run/gallery/shots/`; `quit` closes the game.

## Open / notes

- **A small mob standing in grass can't be picked up from above**: a 4x player aiming down at a fox or cat in a
  short-grass cell hits the grass's outline first (the ray enters the cell above the mob's head and reaches the
  0.8-high plant box before the mob's), so sneak + use goes to the grass; a villager (taller) is hit. Vanilla
  picking, not a Gulliver or Lilliput bug, but a giant picking up small animals in a meadow meets it all the time;
  worth a note to Gulliver (e.g. let a carry click prefer an entity within the plant's cell). The plan clears the
  plants where the mobs stand.
- **Growing bursts blocks and the giant picks up the drops**: an 8x growing next to blocks broke them and held a
  dirt block in hand in the first run; `gulliver:size_griefing false` in the setup and `clear` after growing.
- Lilliput was loaded in every run (the dev client), with no lattice content anywhere; no Lilliput item, badge or
  block is in view (vanilla blocks, mobs and items only, HUD hidden except on the picker).
- The scripted pick-ups are Gulliver's own (keys `use` with `sneak`, Gulliver's `V`), the breath Gulliver's own key
  (`G`); positions, sizes and mobs are set by commands; a few world edits (the tiny scene's patch, cleared tall grass
  in two meadows, the fire row) are vanilla blocks.

# Phase 2: Lilliput Unbound's gallery (D510–D512)

Eight pictures (07 and 08 added on the owner's wish, from main d2b296f) of the showcase world (docs/SHOWCASE-WORLD.md, built fresh by `scripts/showcase-world.sh` from main
5b6921f: 47 entities, 0 problems), 26.3 Fabric with Gulliver 1.7.0, the owner's skin (classic arms), in
`docs/store-assets/lilliput/` (`01-houses.png` ... `08-builder.png`, 1920 x 1080, `captions.md`; `readme/*.jpg`: 960 wide
copies of 1, 3 and 4 for the README). Every picture is one real frame, nothing laid together; HUD hidden.

**Tooling**: no Java changed. `scripts/gallery.sh` takes `GB_GALLERY_WORLD=/abs/world`: the run starts in a fresh copy of
that saved world, copied to `run/saves/gallery` (the picture client opens an existing "gallery" as it is), so the world in
`build/showcase-world/world` is never written to. Plans: `scripts/gallery/lilliput-setup.plan`,
`lilliput-01-houses.plan` ... `lilliput-08-builder.plan`, and `lilliput.plan`, which runs them all and quits;
`scripts/gallery/lilliput-publish.sh` copies the chosen frames and makes the README's copies.

| # | File | What | How it was made |
|---|---|---|---|
| 1 | `01-houses.png` | Build at every size | The houses row seen along its length, the normal player between the 1/4 and the 1/2 house. From straight ahead the player is a few pixels tall and the 8x house doesn't fit. The size signs, the lanterns in front and the meadow's plants are cleared. |
| 2 | `02-village.png` | Live at 1/8 | The 1/8 village's square (well, house, lamp), the player and two 1/8 villagers; a normal NoAI cow behind the house gives the scale at once. |
| 3 | `03-workshop.png` | The same blocks, an eighth of the size | Furnace, crafting table and chest at 1/8 in front of the same three at normal size, built on the meadow west of the houses. The small ones stand a little forward so they are seen against the grass, not against the big furnace's flames. |
| 4 | `04-redstone.png` | Redstone crosses sizes | The "dust joins" demo at dusk (time 12800), so the lamp glows; the 1/8 player flips the 1/8 lever with its own use key. Its reverse demo behind it is cleared (its 1/8 lamp stood behind the player's head like a hat). Frame 04 of a burst of ten; the white patch on the horizon is the rising moon. |
| 5 | `05-boats.png` | A boat for every size | The lake's own six boats moved into one line, a villager of its size in each, the player in the normal one; from the north shore against the hill (the other way the archery targets and the glass cases draw the eye). |
| 6 | `06-farm.png` | Farm at 1/8 | A 24 x 8 cell field of 1/8 farmland (wheat, carrots, a channel of 1/8 water) placed into three normal grass blocks, a 1/8 sheep and cow, the player with a 1/8 diamond hoe; normal wheat behind. |
| 7 | `07-liquids.png` | Scaled water and lava | A rock face 11 x 6 cells with a two-wide waterfall and lava fall into their basins, built twice from the same cells: at normal size and at 1/8 in front of it, the 1/8 player between the small basins. Frame 05 of a burst of twelve: no ember or smoke in view. Also tried: the showcase's waterfall row (too much like picture 1, the small falls a few pixels wide) and the 1/8 channel fed by the pond (it flows, but reads as a ditch). |
| 8 | `08-builder.png` | Build small at normal size | A normal room (birch, dark oak, a glowstone ceiling just above the frame, time 12400) around a castle of 1/8 blocks (four towers, a keep with lit windows, doors, torches, a moat of 1/8 water) on a table of 1/4 blocks; a 1/4 chair, a 1/8 cherry bonsai, a shelf of 1/4 and 1/8 chests, barrels, books and pots. The player holds the Lattice Wand loaded with stone bricks. Frame 03 of a burst of four (the plan now takes twelve): no drop under the table, the wand's block turned well. |

| # | Decision | Why |
|---|---|---|
| D510 | The gallery opens a fresh copy of a saved world by a script option (`GB_GALLERY_WORLD`) instead of a new way to open worlds in the picture client | the client already opens an existing "gallery"; a copy per run means every picture starts from the same untouched world |
| D511 | Pictures 3 and 6 are small scenes built next to the showcase's rows with `/gulliver_blocks place` and `setblock`, and picture 5 regroups the lake's boats | at 300 px wide one thing has to fill the frame; in the rows the same things stand too far apart to be read |
| D512 | The scenes of pictures 7 and 8 are written by `scripts/gallery/lilliput_scenes.py` into `lilliput-07-build.plan` and `lilliput-08-build.plan` (both committed), which the two plans run | about 300 and 1500 `place` commands: they are changed in the script, not by hand |

**Looked at and not bugs**
- A held 4x or 8x sword is drawn far smaller than 4 or 8 times a normal one: Gulliver's square-root law for held items
  (D285). A "giant sword" picture doesn't show the size and was dropped.
- A red patch in front of the lamp in some frames: the normal dust's own particles (vanilla), different in every frame.

**A flaw seen: particles that a scaled block's particle makes itself are normal-sized.** Not in any picture (two
of the four frames of 8 had such a drop, so check the burst); not fixed here.
- Water: drops that hang under the table below the 1/8 moat are small, as they should be, but the moment they let go they
  fall as normal-sized drops (about 8 times too big; seen in 24 frames from under the table).
- Lava: an ember thrown by the 1/8 lava is small, the smoke it trails is normal-sized: one puff covers a quarter of a
  1/8 rock face that is 1.4 blocks wide.
- Most likely cause: `MixinParticleEngineScaleR5` scales a particle only while `ClientLatticeLevel.particleScale` is set
  around the lattice's own call (D287). Vanilla's hanging drop creates the falling one, and the lava ember its smoke,
  later from the particle's own tick, when the scale is 1 again. The scale would have to pass from a particle to those it
  makes.
- The water and lava themselves are right at 1/8 beside normal: no holes, flat walls or flicker in the falls, their tops
  or the basins. The pond does run into the 1/8 channel (seven 1/8 cells far, as vanilla water goes seven blocks).

**For builders of scenes**: `fill` or `setblock` with air leaves 1/8 blocks standing where the normal block is air already
(nothing changes for vanilla); take them out with `/gulliver_blocks remove`.

**How far the plans are proven**: all of `lilliput.plan` ran in one go in a fresh copy of the world; 1, 2, 5 and 6 came out
as published. 7 and 8 were sent once more to the open game (their build files weren't beside the temporary plan of that
run; picture 3's small blocks were still standing in 7), and the published frames are from there. No Java changed, so no
quickcheck was needed.

**Retake**

```bash
G=/abs/gulliver-1.7.0+fabric-26.3.jar
GB_GULLIVER_JAR=$G scripts/showcase-world.sh
GB_GALLERY_WORLD=$PWD/build/showcase-world/world GB_GULLIVER_JAR=$G \
  GB_GALLERY_SKIN=$PWD/docs/store-assets/logo-tools/owner-skin.png GB_GALLERY_SKIN_MODEL=classic \
  scripts/gallery.sh 26.3 fabric scripts/gallery/lilliput.plan
GB_GALLERY_REDSTONE=04 GB_GALLERY_LIQUIDS=05 GB_GALLERY_BUILDER=03 scripts/gallery/lilliput-publish.sh   # look first: bursts differ
```
