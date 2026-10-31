# Gulliver Blocks

> **2.0 is being redesigned from the ground up — see [docs/DESIGN.md](docs/DESIGN.md)**
> (the Lattice: every block, fluid and item running as real vanilla at every scale,
> bodies moving in their own scale's frame). This README describes 1.x.

**Every block. Every size.** A standalone Fabric mod for Minecraft 26.1.2 that lets you
resize ANY block or fluid — vanilla or from any other mod — through the full
Gulliver range: **⅛× · ¼× · ½× · 1× · 2× · 4× · 8×**.

Pairs perfectly with the [Gulliver resizing mod](../gulliver-fabric-main) (shrink
yourself to live in a ⅛-scale house), but works 100% without it.

## How it works

There are no per-block registrations and no generated textures: scaled blocks
**wrap live BlockStates**. That is what makes the mod automatically compatible
with every other mod — a `create:brass_casing` or `botania:livingrock` scales
exactly like `minecraft:stone`, model, shape, sounds, ticks and all.

- **Sub-1 scales** live on an 8×8×8 micro grid inside a single "Little Blocks"
  host cell. You can mix sizes freely in one cell (8 half-scale blocks, 512
  eighth-scale blocks, or any combination).
- **Super-1 scales** occupy scale³ world cells (master + filler cells): a giant
  slab collides exactly like it looks, cell by cell.
- **Micro fluids** are finite voxels (each 1/512 of a bucket): they fall, settle,
  pour into cells below, flow into adjacent hosts — and micro lava meeting micro
  water freezes into ⅛-scale cobblestone. Growing a fluid just gives you more
  fluid (an "8× water block" IS 512 water sources — that's what it means).
- **Functional blocks stay functional**: block entities are hosted as live
  guests. A ⅛× furnace really smelts, a 2× chest really stores (and keeps its
  items through every resize), a ½× crafting table opens its grid. Levers,
  buttons, repeaters and crops work through a write-redirect guard that routes
  their state changes back into the scaled entry.

## Obtaining

- **Resizing Wand** (craftable: amethyst shard + gold ingot ×2 + sticks ×2):
  right-click any block/fluid to halve it, sneak-right-click to double it.
  Block entities carry their contents through resizes.
- Breaking a scaled block drops a **scaled block item** that places back onto
  the micro grid (or as a multi-cell giant). One item id covers all blocks — the
  item renders as the actual block model, sized by its scale.
- The **Gulliver Blocks creative tab** lists every scalable block from every
  installed mod at all six scales, generated live from the block registry.

## The size rules

| Aspect | Rule |
| --- | --- |
| Durability | Effective hardness = hardness × scale. An 8× block takes 8× longer for a 1× player; a ⅛× player vs an 8× block is 64× — matching Gulliver's linear dig-speed scaling, so a ⅛× player mines ⅛× blocks at exactly vanilla feel. |
| Sounds | Place/break/step pitch × 1/√scale (the same curve Gulliver uses for entity sounds): tiny blocks squeak, giants rumble. |
| Light | Scaled light sources still glow (host cell re-emits the contained block's light; micro lava glows at level 10). |
| Redstone | Scaled blocks emit/conduct their contained signal; micro levers, buttons and repeaters work (scheduled ticks are forwarded). |
| Lava contact | Damage and ignition scale with how much of your body actually touches it. |

## Gulliver integration

Zero coupling, by design — the two mods compose:

- Gulliver scales the *player* side of dig speed (`destroySpeed × playerSize`);
  Gulliver Blocks scales the *block* side (`hardness × blockScale`). Together
  they produce exactly the "same relative size = vanilla feel" matrix.
- Gulliver's listener-relative sound pitch multiplies with this mod's
  source-side block pitch.
- A shrunken player fits through ½-scale doorways because collision shapes are
  the real scaled shapes.

## Known limits (v1)

- Chunk-meshed AO is not applied to scaled models (they render through the
  block-entity pipeline).
- `animateTick` particles of contained blocks (torch flames) are not forwarded.
- Comparator readouts and chest-lid open/close animations of guests are not
  forwarded.
- Micro fluids support water and lava (modded fluids only at 1×/grown sizes).
- Scaled blocks are not piston-movable (they block pistons instead of breaking).
- Breaking one entry of a multi-entry host flickers the whole host for ~1 tick:
  Minecraft's client predicts the whole block breaking, then the server's update
  (which removed only the targeted entry) corrects it. Purely visual and
  self-correcting; a proper fix needs a client prediction hook.
- Forwarding `randomTick` to contained growth blocks (saplings, sugar cane…) is
  intentionally sandboxed: their attempts to place full-size blocks in the world
  are cancelled, so such a block simply stops growing at micro scale rather than
  spawning a full-size tree/cane.

## Building

`./build-mac.sh` — same PrismLauncher-based toolchain as gulliver-fabric
(all-public MC jar generated via ASM; no Gradle needed). Output:
`build/libs/gulliverblocks-1.0.0-fabric.jar`.
