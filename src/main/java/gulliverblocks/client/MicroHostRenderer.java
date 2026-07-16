package gulliverblocks.client;

import com.mojang.blaze3d.vertex.PoseStack;
import gulliverblocks.block.MicroHostBlock;
import gulliverblocks.block.MicroHostBlockEntity;
import gulliverblocks.common.MicroEntry;
import gulliverblocks.common.ScaleMath;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.BiomeColors;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.block.MovingBlockRenderState;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.Vec3;

/**
 * Renders every micro entry with its REAL model (any mod's) scaled onto
 * the 1/8 grid, forwards special renderers (chests, signs, ...) to
 * their own block-entity renderers at scale, and draws micro fluid
 * voxels with the biome-tinted water / animated lava sprites.
 */
public class MicroHostRenderer
        implements BlockEntityRenderer<MicroHostBlockEntity, MicroHostRenderer.State> {

    private static final Identifier WATER_STILL = Identifier.withDefaultNamespace("block/water_still");
    private static final Identifier WATER_FLOW = Identifier.withDefaultNamespace("block/water_flow");
    private static final Identifier LAVA_STILL = Identifier.withDefaultNamespace("block/lava_still");
    private static final Identifier LAVA_FLOW = Identifier.withDefaultNamespace("block/lava_flow");

    public static class State extends BlockEntityRenderState {
        final List<EntryState> entries = new ArrayList<>();
        final List<FluidVoxel> fluidVoxels = new ArrayList<>();
        int waterTint = -1;
        BlockPos hostPos;
        int crackProgress = -1;
        int crackEntry = -1;
    }

    record EntryState(MovingBlockRenderState block, float scale, float dx, float dy, float dz,
                      BlockEntityRenderer<BlockEntity, BlockEntityRenderState> guestRenderer,
                      BlockEntityRenderState guestState) {}

    /** One micro fluid cell: grid position, surface height fraction, kind, whether
     *  it renders with the flow (vs still) sprite, which faces are exposed, and
     *  the neighbour height each side face starts at (so a side only covers the
     *  band this voxel stands above its neighbour). */
    record FluidVoxel(int x, int y, int z, float top, boolean lava, boolean flow, int faces,
                      float wBot, float eBot, float nBot, float sBot) {}

    @Override
    public State createRenderState() {
        return new State();
    }

    @Override
    public void extractRenderState(MicroHostBlockEntity be, State state, float partialTicks,
                                   Vec3 cameraPos, ModelFeatureRenderer.CrumblingOverlay overlay) {
        BlockEntityRenderer.super.extractRenderState(be, state, partialTicks, cameraPos, overlay);
        state.entries.clear();
        state.fluidVoxels.clear();
        state.crackProgress = -1;
        state.crackEntry = -1;
        if (!(be.getLevel() instanceof ClientLevel level)) return;
        BlockPos pos = be.getBlockPos();
        state.hostPos = pos;
        double u = 1.0 / ScaleMath.GRID;

        // whole host shares one destroy-progress; crack only the entry the
        // player is actually mining (the crosshair-targeted one).
        MicroEntry crackTarget = null;
        if (state.breakProgress != null) {
            state.crackProgress = state.breakProgress.progress();
            var player = Minecraft.getInstance().player;
            if (player != null) {
                Vec3 eye = player.getEyePosition(partialTicks);
                Vec3 end = eye.add(player.getViewVector(partialTicks)
                        .scale(player.blockInteractionRange() + 1.0));
                crackTarget = be.entryAlongRay(eye, end);
            }
            if (crackTarget == null && !be.entries.isEmpty()) crackTarget = be.entries.get(0);
        }

        // loop-invariant across all entries of this host — resolve once
        var biome = level.getBiome(pos);
        var cardinal = level.cardinalLighting();
        var lightEngine = level.getLightEngine();

        int entryIndex = 0;
        for (MicroEntry e : be.entries) {
            if (e == crackTarget) state.crackEntry = entryIndex;
            entryIndex++;
            MovingBlockRenderState moving = RenderUtil.movingBlock(pos, e.state, biome, cardinal, lightEngine);
            BlockEntityRenderer<BlockEntity, BlockEntityRenderState> guestRenderer = null;
            BlockEntityRenderState guestState = null;
            BlockEntity guest = be.guestFor(e);
            if (guest != null) {
                try {
                    guestRenderer = Minecraft.getInstance().getBlockEntityRenderDispatcher()
                            .getRenderer(guest);
                    if (guestRenderer != null) {
                        guestState = guestRenderer.createRenderState();
                        guestRenderer.extractRenderState(guest, guestState, partialTicks,
                                cameraPos, null);
                    }
                } catch (Exception ex) {
                    guestRenderer = null;
                    guestState = null;
                }
            }
            state.entries.add(new EntryState(moving, e.scale(),
                    (float) (e.x * u), (float) (e.y * u), (float) (e.z * u),
                    guestRenderer, guestState));
        }

        if (be.hasFluid()) {
            state.waterTint = BiomeColors.getAverageWaterColor(
                    RenderUtil.movingBlock(pos, be.getBlockState(), biome, cardinal, lightEngine),
                    pos) | 0xFF000000;
            // when the eye is inside a fluid voxel of this host, force that voxel's
            // faces on (interior faces are otherwise culled) so there's a water
            // shell around the camera instead of empty space.
            int cx = -1, cy = -1, cz = -1;
            double clx = (cameraPos.x - pos.getX()) * ScaleMath.GRID;
            double cly = (cameraPos.y - pos.getY()) * ScaleMath.GRID;
            double clz = (cameraPos.z - pos.getZ()) * ScaleMath.GRID;
            if (clx >= 0 && clx < 8 && cly >= 0 && cly < 8 && clz >= 0 && clz < 8) {
                cx = (int) clx; cy = (int) cly; cz = (int) clz;
            }
            // the six neighbouring hosts, so fluid culls against the adjacent
            // cell's fluid instead of always drawing a face at the grid seam
            MicroHostBlockEntity[] nb = {
                    MicroHostBlock.host(level, pos.above()), MicroHostBlock.host(level, pos.below()),
                    MicroHostBlock.host(level, pos.west()), MicroHostBlock.host(level, pos.east()),
                    MicroHostBlock.host(level, pos.north()), MicroHostBlock.host(level, pos.south())};
            collectFluid(be, nb, false, state.fluidVoxels, cx, cy, cz);
            collectFluid(be, nb, true, state.fluidVoxels, cx, cy, cz);
        }
    }

    /**
     * Surface height (0 = no fluid) of the same fluid at grid coords, crossing
     * into the neighbouring host when out of range. nb = {up,down,west,east,north,south}.
     */
    private static float topAt(MicroHostBlockEntity self, MicroHostBlockEntity[] nb, boolean lava,
                               int x, int y, int z) {
        MicroHostBlockEntity h = self;
        if (x < 0) { h = nb[2]; x = 7; }
        else if (x > 7) { h = nb[3]; x = 0; }
        else if (z < 0) { h = nb[4]; z = 7; }
        else if (z > 7) { h = nb[5]; z = 0; }
        else if (y < 0) { h = nb[1]; y = 7; }
        else if (y > 7) { h = nb[0]; y = 0; }
        if (h == null) return 0.0F;
        byte[] arr = lava ? h.lava : h.water;
        int a = MicroHostBlockEntity.amt(arr, MicroHostBlockEntity.idx(x, y, z));
        if (a <= 0) return 0.0F;
        boolean aboveFluid;
        if (y < 7) {
            aboveFluid = MicroHostBlockEntity.amt(arr, MicroHostBlockEntity.idx(x, y + 1, z)) > 0;
        } else {
            MicroHostBlockEntity up = h == self ? nb[0] : null;
            aboveFluid = up != null
                    && MicroHostBlockEntity.amt(lava ? up.lava : up.water,
                            MicroHostBlockEntity.idx(x, 0, z)) > 0;
        }
        return aboveFluid ? 1.0F : a / 8.0F;
    }

    /**
     * Turn the fluid grid into renderable voxels: surface height from the amount
     * (full when the same fluid stacks above), flow sprite for flowing/falling
     * cells, and only the faces exposed to non-fluid so a pool draws as a
     * surface, not a mille-feuille of quads.
     */
    private static final int F_ALL = RenderUtil.F_UP | RenderUtil.F_DOWN | RenderUtil.F_NORTH
            | RenderUtil.F_SOUTH | RenderUtil.F_WEST | RenderUtil.F_EAST;

    private static void collectFluid(MicroHostBlockEntity be, MicroHostBlockEntity[] nb, boolean lava,
                                     List<FluidVoxel> out, int camX, int camY, int camZ) {
        byte[] fluid = lava ? be.lava : be.water;
        for (int y = 0; y < 8; y++) {
            for (int z = 0; z < 8; z++) {
                for (int x = 0; x < 8; x++) {
                    int i = MicroHostBlockEntity.idx(x, y, z);
                    int a = MicroHostBlockEntity.amt(fluid, i);
                    if (a <= 0) continue;
                    float top = topAt(be, nb, lava, x, y, z);
                    boolean still = a >= 8 && !MicroHostBlockEntity.isFalling(fluid, i);
                    // neighbour surface heights (0 = nothing there) — cross-host aware
                    float tW = topAt(be, nb, lava, x - 1, y, z);
                    float tE = topAt(be, nb, lava, x + 1, y, z);
                    float tN = topAt(be, nb, lava, x, y, z - 1);
                    float tS = topAt(be, nb, lava, x, y, z + 1);
                    int faces = 0;
                    if (topAt(be, nb, lava, x, y + 1, z) == 0.0F) faces |= RenderUtil.F_UP;
                    if (topAt(be, nb, lava, x, y - 1, z) == 0.0F) faces |= RenderUtil.F_DOWN;
                    // a side is only drawn for the band this voxel stands above its
                    // neighbour — culling on mere presence left a slit wherever the
                    // levels differ (i.e. all through a flowing gradient).
                    if (tW < top) faces |= RenderUtil.F_WEST;
                    if (tE < top) faces |= RenderUtil.F_EAST;
                    if (tN < top) faces |= RenderUtil.F_NORTH;
                    if (tS < top) faces |= RenderUtil.F_SOUTH;
                    if (x == camX && y == camY && z == camZ) { // eye submerged: full shell
                        faces = F_ALL;
                        tW = tE = tN = tS = 0.0F;
                    }
                    if (faces != 0) {
                        out.add(new FluidVoxel(x, y, z, top, lava, !still, faces, tW, tE, tN, tS));
                    }
                }
            }
        }
    }

    @Override
    public void submit(State state, PoseStack poseStack, SubmitNodeCollector collector,
                       CameraRenderState camera) {
        for (int i = 0; i < state.entries.size(); i++) {
            EntryState e = state.entries.get(i);
            poseStack.pushPose();
            poseStack.translate(e.dx(), e.dy(), e.dz());
            poseStack.scale(e.scale(), e.scale(), e.scale());
            collector.submitMovingBlock(poseStack, e.block());
            if (i == state.crackEntry && state.crackProgress >= 0) {
                CrumblingUtil.submitCrack(poseStack, collector, e.block().blockState,
                        state.hostPos, state.crackProgress);
            }
            if (e.guestRenderer() != null && e.guestState() != null) {
                try {
                    e.guestState().lightCoords = state.lightCoords;
                    e.guestRenderer().submit(e.guestState(), poseStack, collector, camera);
                } catch (Exception ignored) {
                }
            }
            poseStack.popPose();
        }

        if (!state.fluidVoxels.isEmpty()) {
            TextureAtlasSprite waterStill = RenderUtil.blockSprite(WATER_STILL);
            TextureAtlasSprite waterFlow = RenderUtil.blockSprite(WATER_FLOW);
            TextureAtlasSprite lavaStill = RenderUtil.blockSprite(LAVA_STILL);
            TextureAtlasSprite lavaFlow = RenderUtil.blockSprite(LAVA_FLOW);
            int waterTint = state.waterTint;
            int light = state.lightCoords;
            List<FluidVoxel> voxels = List.copyOf(state.fluidVoxels);
            // NO-CULL translucent sheet: vanilla fluids are double-sided so the
            // surface/walls stay visible from underwater and from inside the
            // volume. The culling sheet dropped every face except the one seen
            // from outside ("only the top face renders" while swimming).
            collector.submitCustomGeometry(poseStack,
                    net.minecraft.client.renderer.rendertype.RenderTypes.entityTranslucent(
                            net.minecraft.client.renderer.texture.TextureAtlas.LOCATION_BLOCKS),
                    (pose, consumer) -> {
                        for (FluidVoxel v : voxels) {
                            TextureAtlasSprite sprite = v.lava()
                                    ? (v.flow() ? lavaFlow : lavaStill)
                                    : (v.flow() ? waterFlow : waterStill);
                            int color = v.lava() ? 0xFFFFFFFF : waterTint;
                            RenderUtil.fluidVoxel(pose, consumer, v.x(), v.y(), v.z(), v.top(),
                                    v.faces(), v.wBot(), v.eBot(), v.nBot(), v.sBot(),
                                    sprite, color, v.lava() ? 0xF000F0 : light);
                        }
                    });
        }
    }
}
