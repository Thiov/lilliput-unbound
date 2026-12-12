# Round 9: the showcase video (2026-12-11/12)

The owner asked for "a perfect showcase video showcasing every cool aspect of the mod, combined with Gulliver". Built
as a scripted, automatically recorded tour, like the other client checks: `client/ShowcaseTour` and
`scripts/showcase.sh`. No design decisions (no D number).

## What it is

`scripts/showcase.sh 26.3 fabric` with `GB_GULLIVER_JAR=/abs/gulliver.jar` opens one game window (client lock) at
960 x 540, which is 1920 x 1080 frames on the Mac's Retina screen. `-Pshowcase` creates the singleplayer world
"showcase": superflat plains with the grass top at y 99 (`LatticeGoldenImages.grassWorld`; the void preset's
decoration grows the plains' own grass and flowers, cleared from each scene's footprint before it is built). Thirteen
scenes, each built on the server thread (world blocks and 1/8 cells through `LatticeWorld.place`, entities through the
API, sizes with `gulliver size`), filmed by a free camera and recorded, then the game quits. The script draws a title
card per scene with Pillow (Homebrew's ffmpeg has no drawtext), mixes each scene's soundtrack, joins cards and scenes
into `lilliput-unbound-showcase.mp4` (1080p, 30 fps) and a 720p preview under 30 MB, and writes `scenes.md`. Output:
`minecraft-ports/_built-jars/lilliput-unbound/showcase/` (`GB_SHOWCASE_OUT` overrides). `GB_SHOWCASE_ONLY=a,b`
re-records only those scenes; recorded scenes collect in `build/showcase/scenes`, so `scripts/showcase.sh 26.3 fabric
stitch` redoes cards and joining without the game.

- **Game time, not wall time.** While a scene records, the server runs at `tick rate 5` (`GB_SHOWCASE_RATE`). A frame
  is kept whenever game time (client ticks + the frame's partial tick) passes the next video frame (30 per game
  second), so the video plays at game speed however slowly frames are saved. Frames go as raw RGBA from a GPU copy
  of the main render target straight into one ffmpeg process per scene (`MixinMinecraftShowcase`, after
  `GameRenderer.render`). All runs so far: zero repeated frames.
- **Free camera.** `MixinCameraShowcase` replaces position and rotation after `Camera.alignWithEntity` (after vanilla
  and Gulliver) and sets the field of view (60). Shots are smootherstep-eased lines and Catmull-Rom paths, some
  following the actor (the local player, third person, HUD hidden) or, for the water, the water's front as the client
  has it. Scenes without an actor park a spectator at the camera's start so the chunks load.
- **Camera check (owner: no camera in or through blocks; the focus always in view and unhidden).** Every recorded
  frame tests the camera point against world and lattice block outlines (plants included), the segment from the last
  frame's camera, and for each of the scene's subjects (the player, the mob, the lever and door, the water, the
  placed blocks...) that it is inside the frame and that no block (world or any lattice level) and no body lies
  between it and the camera; for a body, also every corner of its bounding box (in frame, and no block on the ray to
  it), so a body cut by the frame's edge or with its legs behind a block fails. One line per scene: `showcase check ok|FAIL <scene>: ...` with the first offender.
- **Sound (owner).** A vanilla `SoundEventListener` (the subtitles' hook: called with the resolved sound file before
  the engine skips sounds for the run's zero master volume, so the machine stays silent) logs every sound the client
  starts while a scene records: game time, file, volume, pitch, position, range, and the camera (the listener). The
  script renders each file once per pitch from the run's asset index (mod sounds from the jars) and sums them in
  Python at their game time with the game's linear distance falloff and a pan by the camera's side; the joined
  soundtrack is loudness-normalized. No music. (A first version mixed everything in one ffmpeg filter graph with
  `asplit`/`adelay`/`amix`; that graph stalled forever on the first scene.)

## The scenes (only what the store text claims)

1. A 1/8 player (Gulliver) walks a lane through normal grass toward a normal zombie (helmet: no burning); crane up.
2. The 1/8 player breaks a normal dirt block whole and picks up the drop: a **normal** dirt item (scale 0), 8x its
   body, the most it can carry (store: "what you break ... that is more than 8 times your size comes away at the
   biggest size you can carry"). The first cut's subtitle ("carries it away as a 1/8 item") was wrong and is fixed.
3. Two 1/8 furnaces smelt 1/8 raw iron and 1/8 sand (fuel 1/8 coal), with a 1/8 crafting table, lantern, chest.
4. 1/8 wheat on 1/8 farmland by 1/8 water grows: a time-lapse of the crops' own `randomTick` (about 40x vanilla's
   rate); bone meal only if random ticks grow too little by tick 70 (never needed so far).
5. A 1/8 village: four 1/8 houses, path, well, trees, four 1/8 villagers and a 1/8 iron golem (AI on), a normal
   player beside it.
6. A 1/8 lever on a normal stone opens the normal door beside it. The 1/8 actor's use key does not pull the lever
   (every run), so the script pulls it on the server at tick 75 (logged); see Open.
7. A normal lever, normal dust, normal dust climbing onto a normal stone carrying 1/8 dust, a 1/8 lamp lights.
8. A normal player sneaks onto a 1/8 stone pressure plate (D403): the 1/8 dust and lamp light, and go out after it
   walks off.
9. 1/8 water from 1/8 sources flows down a 1/8 cascade (one cell every five) toward a 1/8 pond.
10. The Lattice Wand (loaded with bricks): 1/8 bricks while use is held, a normal block, a 2x block (dial set on the
    held stack between uses), then sneak + use shrinks the holder to 1/8 with Gulliver.
11. A 1/8 player steers a 1/8 boat on 1/8 water (creative: an actor that died once left a death screen in the next
    scenes; the tour now respawns a dead actor at once).
12. A 1/8 skeleton with a 1/8 bow and 1/8 helmet and a 1/8 iron golem (NoAI, invulnerable).
13. A 1/8 cow, sheep and chicken and a normal cow are killed (`kill`): 1/8 and normal drops.

## Findings

- **Water from a normal source into 1/8 cells did not show.** A normal water source beside a split block whose face
  cells were open (a 1/8 channel mouth, stone around it) put no water into the channel in 280 ticks (first cut). P5
  checks this only for lava and a split floor between two sources. The scene now uses 1/8 sources; the store text's
  "water pours from a giant source into tiny channels" needs a self-test station in this geometry before it is
  claimed again.
- **The 1/8 skeleton's own AI never shot** the 1/8 iron golem in 90 ticks (target set every tick, bow and goal
  reassessed), on main e6381a1 with Gulliver 7c50244 and again on main 0da64d8 with Gulliver c288869 (after
  D405/D406); the scene falls back to calling its `performRangedAttack` every 25 ticks (real 1/8 arrows, scripted
  aim). Worth a self-test station: a 1/8 skeleton with a 1/8 bow and a 1/8 golem target, AI on.
- The 1/8 player standing next to the normal dirt item it broke loose did not pick it up within the scene (D310 allows
  8x its body); not investigated. The subtitle only says what is shown.
- The 1/8 actor's use key on a 1/8 floor lever (standing on the normal stone, 0.35 from it, looking at it) never
  pulled it. Not investigated: likely the reach or the pick at 1/8 for a lever's small outline.

## Verification

Main 0da64d8 + this change, Gulliver c288869, Fabric 26.3. The cut in `_built-jars/lilliput-unbound/showcase` (178 s,
1080p30 with sound, 177 MB; 720p preview 25 MB; `scenes.md`) is the full run of 2026-12-12 with the giant, water and
skeleton scenes re-recorded after camera tweaks. Camera check: no frame of any scene has the camera in or through a
block; 12 of 13 scenes keep every subject in frame and unhidden in every frame; the village scene's only failure is a
1/8 villager walking between the camera and the village's centre (7 % of its frames), left in as part of the village.
Every scene was also reviewed by eye on contact sheets (every 60th frame). Zero repeated frames in every scene. Sounds
per scene 1 to 600 (the boat's paddling); none missing from the asset index. `scripts/quickcheck.sh` green on all six
targets (the frame-capture mixin is 26.3-only; the tour records on 26.3).

The tour is Fabric-tested only; NeoForge builds it (quickcheck) but was not recorded.
