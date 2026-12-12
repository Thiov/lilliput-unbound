# Round 11 — ports to 1.21.11 and 1.21.10 (2026-12-12)

The second family of Gulliver Unbound's versions: Minecraft **1.21.11 and 1.21.10 on Fabric and NeoForge**, from the
same source tree as 26.3, 26.2 and 26.1.2 (D412). Decisions **D416–D421** (DESIGN.md section 20). No new self-test
part: every target runs the existing 1185 + 74 checks.

## How the tree serves 1.21.11 and 1.21.10

- `versions/1.21.11/{fabric,neoforge}`, `versions/1.21.10/{fabric,neoforge}`: Gulliver's dependency versions
  (Fabric loader 0.19.5, Fabric API 0.141.6+1.21.11 / 0.138.4+1.21.10, Mod Menu 17.0.1 / 16.0.1, NeoForge 21.11.45 /
  21.10.64, version ranges, pack formats 94 / 88, Java 21). Fabric builds with `fabric-loom-remap` on Mojang names and
  ships an intermediary jar (tiny-remapper rewrites the mixin annotations, no refmap); NeoForge runs on Mojang names
  (D418). Both Fabric targets have the goal-selector access widener (in `named`) as 26.1.2 has; 1.21.10 compiles against
  JSpecify (compile only: 1.21.11 brought it with Minecraft, 1.21.10 doesn't).
- `versions/1.21.11/remap.txt` repeats 26.1.2's rules and adds 26.1 → 1.21.11: the render-state package, `FarmBlock`,
  `ClickType`, `getLightBlock`, `getTags`, `ChunkPos` as a class with fields (`asLong`, `new ChunkPos(..)`, `.x`/`.z`
  for `chunkPos`/`getPos()`), `GuiGraphics`, `LightTexture`, block model classes, Fabric API's `ServerWorldEvents` and
  `playC2S`/`playS2C`, NeoForge's `BlockEvent.BreakEvent`, the action bar (`version/Overlay`), entity interaction
  without a hit location (self-tests), recipes' `assemble(input, registries)`.
- `versions/1.21.10/remap.txt` repeats 1.21.11's and adds 1.21.11 → 1.21.10: `ResourceLocation` (`.location()`), the
  entity packages 1.21.11 split off (dot and descriptor forms, generated from the sources by comparing both versions'
  class trees), the old game rules, `version/Fire`, `hasImpulse`, `canInteractWithBlock`, the fabulous graphics mode
  for "improved transparency", the old item model rotation.
- Remap rules may now contain spaces (`\s` on either side) for argument-list renames (`gradle/gulliverblocks.gradle`).
- New `//#if MC >= 26.1` / `MC >= 1.21.11` blocks with the newer code first and unchanged; whole-file variants for
  1.21.x only: `MixinEntityFluidFrameLegacy`, `MixinLivingEntityFluidFrameLegacy`, `EntityFluidHeightsAccessorLegacy`,
  `frame/FluidFrameLegacy` (D416), `mixin/client/MixinGameRendererTargetingLegacy` (the pick, D417),
  `MobAttackBoxInvokerR9` and `version/Fire` (1.21.10, D420), `version/Overlay`. 26.1+-only files:
  `MixinEntityFluidInteractionFrame`, `FluidInteractionFrameAccessor`, `FluidTrackerFrameAccessor`,
  `EntityFluidFrameAccessor`, `MixinEntityFluidFrame`, `MixinSoilLiquidR6B` (water schedules no bubble column on placement
  before 26.1); 1.21.11+-only: `MixinAbstractArrowFrame` (1.21.10's arrow hits one entity per step).
- `scripts/quickcheck.sh` builds all ten targets by default; `scripts/check_mixins.py` requires an injector's method in
  every target of a multi-target mixin; `scripts/check_remapped_jar.py` (run by quickcheck on obfuscated Fabric
  targets) fails when a mixin method kept its Mojang name in the intermediary jar (D418); NeoForge targets are checked
  against NeoForge's patched Minecraft jar that moddev leaves in `build/moddev/artifacts` (the plain jar lacks
  NeoForge's fields such as `forgeFluidTypeHeight`; all five NeoForge targets pass against theirs).
- `./gradlew -p versions/<1.21.x>/fabric prodServer` runs the shipped (intermediary) jar on a real Fabric server with
  the self-test's place phase (`run-prod/` needs `eula.txt`, `server.properties` and `config/gulliver_blocks.json` as
  `scripts/selftest.sh` writes them): the only server check of what players get on an obfuscated target.

## What had to be redesigned

| | 26.1 / 26.x | 1.21.11 | 1.21.10 | D |
|---|---|---|---|---|
| Fluid frame | `updateFluidInteraction` | `updateInWaterStateAndDoFluidPushing`, `updateFluidOnEyes`, the fall-damage call, heights by fluid tag (NeoForge: type) | as 1.21.11 | D416 |
| Lattice terrain | D411 (26.1/26.2) | D411's pass + tripwire group, pipeline blending, frustum from `addMainPass`, inline lightmap lookup | `DynamicTransforms` per section, per-layer atlas views, mipped cutout | D417, D419 |
| Crumbling of lattice blocks | `submitBreakingBlockModel` | custom geometry of the destroy type with vanilla's decal generator | as 1.21.11 | D417 |
| Crosshair pick | `Minecraft.pick` | `GameRenderer.pick` | as 1.21.11 | D417 |
| Wand model | `BlockModelResolver`, model transformation | `submitBlock`, items-atlas sheet, no transformation | + `getExtents(Set)` | D417 |
| Game rules, fire, permissions, command blocks, mob reach, arrows | 1.21.11+ | — | old rules, `doFireTick`, level 2, own level, box without reach | D420 |
| P3 arrow-into-a-body station | pig at x 6.5 | as 26.x | pig at x 7.0 (vanilla's arrow tunnelling) | D421 |

## Verified (this branch)

| Target | quickcheck (build, JUnit, mixin checker) | server self-test place + verify | golden images (client) |
|---|---|---|---|
| 1.21.11 Fabric | OK (with the remapped-jar check) | **1185 + 74**, 0 failures (second start; the first stopped on D418's `LiquidBlock.tick`; again on the final code) | PASS (41 client checks, 20 pictures match lattice 0) |
| 1.21.11 NeoForge | OK (against NeoForge 21.11.45's patched jar) | **1185 + 74**, 0 failures (first start, and again after the 1.21.10 work; the last change for it, `implements BlockAndTintGetter` on two mixins, ran on 1.21.10 NeoForge) | PASS (41 + 20) |
| 1.21.10 Fabric | OK (with the remapped-jar check) | **1185 + 74**, 0 failures (with D421; before it 1175 + 74) | PASS (41 + 20) |
| 1.21.10 NeoForge | OK (against NeoForge 21.10.64's patched jar) | **1185 + 74**, 0 failures (with D421, again on the final code; before it 1175 + 74) | PASS (41 + 20; a first run under load (~25) failed the light check and the night pictures: the world's light around the lattice-0 reference wasn't settled when it was read; the rerun passed) |
| 26.3, 26.2, 26.1.2 (both loaders) | OK (all six) | not rerun (their preprocessed sources change only in two self-test variable names, the self-test's game-rule call through `overworld()`, the P3 failure message and an unused `ScaleFrame.inFluidFrame`) | not rerun |

The shipped Fabric jars (intermediary names) were also run on real Fabric servers (`prodServer`, place phase):
1.21.11 **1185**, 0 failures (the first run counted 1184 + 1: the light mixins' overrides had kept their Mojang names,
D418); 1.21.10 **1185**, 0 failures.

## Open

- **Client checks beyond the golden images** on 1.21.11/1.21.10: the player scenario, frame check and item check (the
  wand's 1.21.x model, the bundle tooltip and the slot badge are compiled and mixin-checked, not run); the scenario's
  1/8 stations need Gulliver's 1.21.11/1.21.10 jars with the Scale Frame API (Gulliver main builds them; the jars in
  `gulliver-fabric-main/versions/1.21.1x/*/build/libs` are 1.4.0/1.6.0 releases or older).
- Not run on 1.21.x: Gulliver's jar on the dev runtime (`GB_SELFTEST_GULLIVER_JAR`; on Fabric it is a `modRuntimeOnly`
  file now, remapped by Loom), the wider lattice ranges (`GB_SELFTEST_MIN_LATTICE=-5`, `MAX=5`), Open Parties and
  Claims, Sodium/Iris (the compat catalog pins only Jade for 1.21.x; the lattice pass hangs on vanilla's `renderGroup`,
  which Sodium replaces, as on 26.1/26.2).
- Before 26.1 water placed over soul sand or magma of another scale doesn't schedule the column at once (D350's
  `LiquidBlock.onPlace` redirect has no 1.21.x call site); the column still comes from soul sand's and magma's own tick
  through the bubble column's redirected read below (no self-test station covers the placement path).
- The first 1.21.10 NeoForge golden run (under a load of ~25: two servers, a quickcheck and another session's client)
  read the world's light around the lattice-0 scene before it had settled (BLOCK 0 where the lattices had 8–10) and
  failed the light check and the night pictures; the rerun passed. If it recurs, wait for the world's light engine
  before taking the lattice-0 reference.
- **Merging with main** (20c245b, the showcase tour, after this branch started): `git merge-tree` shows one conflict,
  `docs/SESSION_PROMPT.md`; `LatticeGoldenImages` merges cleanly. Main's `client/ShowcaseTour` (only a `MC >= 26.2`
  block inside) and `mixin/client/MixinCameraShowcase` (no guard, `Camera.alignWithEntity`) are 26.x code that the 1.21.x
  targets won't compile or apply, and `MixinQuickPlayGolden` now names `ShowcaseTour.ENABLED`: give the showcase a
  whole-file `//#if MC >= 26.1` (or port it) and guard that reference, then run the 1.21.x quickcheck.
- The 26.3 note of R10 stands (`beginFrame` clears the frame camera); on 1.21.x the frustum comes from `addMainPass` and
  culls lattice sections (D417).

## For 1.21.1 and 1.20.1

- **Remap from the newest older target.** `versions/1.21.10/remap.txt` is 1.21.11's plus a 1.21.11 → 1.21.10 section;
  1.21.1 should start from 1.21.10's. The moved-class lines were generated: list every `net.minecraft.…` name in the
  preprocessed output of the newer target, look each up in the older version's decompiled tree (the NeoForge
  `*-sources.jar` that Gulliver's builds leave in `versions/<mc>/neoforge/build/moddev/artifacts`), and emit the dot and
  `L…;` descriptor forms. A whole collapsed package is one word rule (`…animal.chicken` → `…animal`), which also covers
  type-annotated names (`….@Nullable Chicken`).
- **The fluid frame (D416) and the legacy move frame (D410) carry over**: `updateInWaterStateAndDoFluidPushing`,
  `updateFluidOnEyes`, `fluidHeight` and the fall-damage call exist down to 1.20.1 (Forge 1.20.1 patches fluid types like
  NeoForge: scale `forgeFluidTypeHeight` there too). NeoForge's cached level array (D413) and Forge's: keep
  `markWorldsDirty`.
- **Renderer generations**: 1.21.11 = 26.1's ChunkSection UBO (D411/D417); 1.21.10 = `DynamicTransforms` per section
  (D419; probably 1.21.9 too, and 1.21.5–1.21.8 if their terrain is the same GpuDevice/RenderPass code). **1.21.1 and
  1.20.1 have no RenderPass/GpuDevice and no submit system**: lattice meshes need `VertexBuffer`s drawn with the
  section shader (`ShaderInstance`, its `ModelViewMat` = view · sub-cell offset · scale and `ChunkOffset` uniforms) after
  `renderSectionLayer`, block entities through `BlockEntityRenderer.render(..)` with a `MultiBufferSource`, crumbling
  through the crumbling buffer source, items through `ItemRenderer`/BEWLR (no item model types before 1.21.4: the wand's
  floating block needs a custom item renderer), the GUI badge through 1.21.1's `GuiGraphics.renderItemDecorations`
  (same name as 1.21.x). `LevelRenderState`/`CameraRenderState` (1.21.9+) don't exist: the targeting outline and the
  frame camera come from `Camera`/`LevelRenderer` fields.
- **Server API**: 1.21.1 has the old game rules (as 1.21.10, D420), no `EntitySpawnReason` (MobSpawnType), no
  `ValueInput/ValueOutput` (CompoundTag saving), no `Level.isClientSide()` as a method; data components exist (1.20.5+);
  1.20.1 has NBT stacks only (the scale stamp needs an NBT path) and Java 17 (the `getFirst/getLast/reversed` uses).
- **Toolchain**: Fabric 1.21.1 with `fabric-loom-remap` as here; NeoForge 1.21.1 runs on Mojang names (moddev); Forge
  1.20.1 runs on SRG (ForgeGradle, refmap `gulliver_refmap` and `OBF`, as Gulliver's 1.20.1). Reflection on Minecraft
  names breaks on intermediary/SRG: compare runtime names on both sides (FrameBehaviors) or use accessors.
- **Run the shipped jar, not only the dev run.** On an obfuscated target the dev runs use Mojang names; a mixin method
  that overrides a default of the target's supertypes without the mixin declaring that supertype keeps its Mojang name
  in the remapped jar and is dead in the game (D418: the world saw no light from lattices on 1.21.x Fabric until the
  production server self-test showed it). Forge 1.20.1 (SRG names, refmap) has the same trap: run
  `scripts/check_remapped_jar.py`'s idea on its reobfuscated jar and a production server there too.
- **Run the static checker and then a server at once**: the checker's multi-target rule (D418) and its call-site check
  found the 1.21.x mixin problems before or at the first server start; on 1.21.10 the only runtime failure was a
  behaviour difference the self-test's scenario saw (1.21.10's arrows tunnel through a body whose margin-inflated box
  holds the step's start, D421; found by logging the in-tick `getEntityHitResult` call next to a direct one).
- `debug/TestPark` stays 26.3-only; `scripts/quickcheck.sh` takes the new targets by default (add 1.21.1 and 1.20.1 to
  its list and to `jar_for` when they come).
