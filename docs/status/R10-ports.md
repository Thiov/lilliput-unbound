# Round 10 — ports to 26.2 and 26.1.2 (2026-12-11)

The owner approved ports to all of Gulliver Unbound's versions (SESSION_PROMPT "Ports"); this round does the first
family, Minecraft **26.2 and 26.1.2 on Fabric and NeoForge**, from the same source tree as 26.3. Decisions
**D409–D415** (DESIGN.md section 20). No new self-test part: every target runs the existing 1185 + 74 checks.

## How the tree serves three versions (D412)

- `versions/26.2/{fabric,neoforge}`, `versions/26.1.2/{fabric,neoforge}`: Gulliver's dependency versions (Minecraft,
  Fabric loader 0.19.5 and API, Mod Menu, NeoForge 26.2.0.88 / 26.1.2.112, version ranges, pack formats 107 / 101),
  otherwise the 26.3 build scripts. `scripts/quickcheck.sh` builds all six targets by default.
- Sources stay written against 26.3, and 26.3's preprocessed output is unchanged (its shader byte-identical; its
  java only gains directive comment lines). `versions/26.2/remap.txt` holds the pure renames (26.3's
  `com.mojang.renderpearl.api.*` → `com.mojang.blaze3d.*`, `RedstoneWireBlock`, `PushReaction` constants, packet
  getters, `poseStack.rotate`, `affectEntitiesAround` …); `versions/26.1.2/remap.txt` repeats them and then maps
  26.2 names to 26.1's (`EntityTypes`, `BlockEntityTypes`, colour families, `LevelExtractor`, `VertexFormat` types,
  Gulliver's client renames).
- API changes are `//#if MC >= 26.3 … //#else //$$ … //#endif` blocks with 26.3's code first (signs `SignTextSlot`,
  particle `RandomizationType`, vehicle `PositionAndRotation`, `BonemealSource`, beds, `NaturalSpawner`, TNT,
  explosions, chunk/light packets, fluid trackers, painting drops, `getManyEntityHitResult`'s descriptor, the wand's
  `ItemQuads`, block codecs). Where vanilla itself differs the port follows its own vanilla (26.2's lava stops spreading
  fire at a block that blocks motion; 26.1's translucent terrain cutout 0.01).
- Whole-file variants: `MixinServerGamePacketListenerFrameLegacy` (D410), `MixinChunkSectionsToRenderLattice`
  (D411), `MixinRenderSectionRegionLattice` + `client/LatticeRegionAccess` and the pre-26.2 half of
  `client/LatticeRenderRegion` (D414), `version/Dyed` and `version/Hud` (26.1 helpers the remap points to).
- The preprocessor now also reads `.vsh/.fsh/.glsl` (D411); the 26.1.2 Fabric build has one access widener (D415).

## What had to be redesigned

| | 26.3 | before 26.3 | D |
|---|---|---|---|
| Dust next to a marker | `shouldRedstoneWireConnectTo` override | NeoForge: `canConnectRedstone` override; Fabric: redirect of the static `shouldConnectTo(state, dir)` in `getConnectingSide` | D409 |
| A framed player's move packet | wraps `handlePlayerPositionChange` | the whole `handleMovePlayer` once more inside the frame, at the point 26.3 would call the position change | D410 |
| Lattice terrain | inside vanilla's terrain passes, scale in the ChunkSection UBO, OIT stages | an own pass after each `ChunkSectionsToRender.renderGroup`; the scale in the section's model-view (26.2's UBO has one), read back by a 26.2 vertex shader; vanilla's fragment shader; no OIT before 26.3 | D411 |
| Lattice levels tick on NeoForge | the server iterates its level map | NeoForge ticks a cached array: `markWorldsDirty()` after adding lattice levels (40 failing checks without it) | D413 |
| The meshing region | subclass of `RenderSectionRegion` | 26.1: the constructor is package-private; vanilla's region tagged with its lattice, light and tints answered by a mixin | D414 |
| Bounce, projectile knockback | `restituteMovementAfterCollisions`, `knockback(…, source, …)` | 26.1: the landing block's `updateEntityMovementAfterFallOn`; the hit's `knockback(DDD)` call in `hurtServer` with the hit's source | D415 |

The static mixin checker (`scripts/check_mixins.py`) also checks now that every INVOKE/FIELD point (without
`require = 0`) is called in the target method's bytecode, and notes listed method alternatives missing from the jar.
Both found real 26.2 failures (the painting's drop call, the arrows' `getManyEntityHitResult` overload) that otherwise
took one server start each; 26.3 passes both checks unchanged.

## Verified (this branch)

| Target | quickcheck (build, JUnit, mixin checker) | server self-test place + verify | golden images (client) |
|---|---|---|---|
| 26.3 Fabric | OK | **1185 + 74**, 0 failures (unchanged) | PASS (41 checks, every lattice picture matches) |
| 26.3 NeoForge | OK | **1185 + 74**, 0 failures (unchanged) | not rerun |
| 26.2 Fabric | OK | **1185 + 74**, 0 failures | PASS (41 checks; −3, −1, 1, 3 match lattice 0 in every stage) |
| 26.2 NeoForge | OK | **1185 + 74**, 0 failures (one earlier place run had 1184 + 1: the R4T box-spill station counted one extra item; the rerun passed; the station now names what else lay there) | PASS (41 checks) |
| 26.1.2 Fabric | OK | **1185 + 74**, 0 failures | PASS (41 checks) |
| 26.1.2 NeoForge | OK | **1185 + 74**, 0 failures | PASS (41 checks) |

The NeoForge targets were also checked against NeoForge's patched Minecraft jar (no findings). With Gulliver's 26.2
Fabric jar (`gulliver-fabric-main/versions/26.2/fabric/build/libs/gulliver-1.6.0+fabric-26.2.jar`, built 2026-12-11
20:43 from Gulliver main with the ScaleFrame and ItemScale APIs, before c288869) on the dev runtime
(`GB_SELFTEST_GULLIVER_JAR`): 26.2 Fabric **1227 + 74**, 0 failures.

## Open

- **Client checks of the ports**: the golden images pass on all four (the lattice terrain, block entities, crumbling,
  transparency, the "improved transparency" setting, animation, night, light, targeting and outlines); the player
  scenario, frame check and item check have not run on 26.2/26.1.2 (the scenario's 1/8 stations need Gulliver's
  26.2/26.1.2 jars with the ScaleFrame API).
- The first 26.1.2 golden run found that 26.1 maps no buffer while a render pass is open: the pre-26.3 lattice pass
  now writes its section uniforms (and sizes the quad index buffer) before it opens (D411).
- Sodium/Iris on 26.2 and 26.1.2: the lattice pass hangs on vanilla's `renderGroup`, which Sodium replaces (D411);
  untested.
- The compat mods' catalog (`gradle/gulliverblocks.gradle`) pins 26.3 builds; `-Pcompat=…` on the ports would need
  their 26.2/26.1 versions.
- Not checked on the ports: Gulliver's jars on 26.2 NeoForge and 26.1.2 (only 26.2 Fabric ran with Gulliver), the
  wider lattice ranges (`GB_SELFTEST_MIN_LATTICE=-5`, `MAX=5`), Open Parties and Claims.
- A 26.3 observation, unchanged here: `LatticeRenderer.beginFrame` (called at `addMainPass`) clears `frameCamera`,
  which `submitBlockEntities` set just before, so `drawLayers` always falls back to the main camera and draws every
  lattice section without frustum culling. Harmless for the picture, a cost with many sections.

## For the older versions (1.21.11/1.21.10, 1.21.1, 1.20.1)

- NeoForge's cached level array (D413) exists on every older NeoForge and on Forge: keep `markWorldsDirty`.
- 26.1/26.2 and 26.3 differ in the GPU API's packages only for the classes used here (26.1 adds `VertexFormat`'s
  index/primitive types, `OptionalInt` clear colours, whole-buffer vertex binding, another `drawIndexed` order);
  1.21.9–1.21.11 (the submit system) need their own look at the terrain UBO and shader before reusing D411's trick;
  1.21.5–1.21.8 have `GpuDevice`/`RenderPass` without submit nodes; 1.21.1 and 1.20.1 have the old buffer/shader API:
  a renderer per generation, as planned.
- Before 26.3, `handleMovePlayer` is one method (D410 should carry over with small changes).
- 1.21.x and 1.20.1 are obfuscated: the remap targets intermediary/SRG names through the loaders; Forge 1.20.1 needs
  the refmap (`gulliver_refmap`) and `OBF`.
- The sources use Java 21 API (`getFirst()`/`getLast()`/`reversed()`, 12 uses): fine down to 1.21.x (Java 21),
  not for 1.20.1 (Java 17).
- Package-private vanilla classes appear further down (26.1 already hides `SectionCopy`): prefer tagging vanilla's
  objects through mixins (D414) to access wideners/transformers, which need per-loader build setup.
- Run `check_mixins.py` early on each new target: the bytecode call-site check finds moved calls without a server.
