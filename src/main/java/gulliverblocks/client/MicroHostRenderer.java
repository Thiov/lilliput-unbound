package gulliverblocks.client;

import com.mojang.blaze3d.vertex.PoseStack;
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
import net.minecraft.world.phys.AABB;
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
    private static final Identifier LAVA_STILL = Identifier.withDefaultNamespace("block/lava_still");

    public static class State extends BlockEntityRenderState {
        final List<EntryState> entries = new ArrayList<>();
        final List<FluidBox> fluidBoxes = new ArrayList<>();
        int waterTint = -1;
    }

    record EntryState(MovingBlockRenderState block, float scale, float dx, float dy, float dz,
                      BlockEntityRenderer<BlockEntity, BlockEntityRenderState> guestRenderer,
                      BlockEntityRenderState guestState) {}

    record FluidBox(AABB box, boolean lava) {}

    @Override
    public State createRenderState() {
        return new State();
    }

    @Override
    public void extractRenderState(MicroHostBlockEntity be, State state, float partialTicks,
                                   Vec3 cameraPos, ModelFeatureRenderer.CrumblingOverlay overlay) {
        BlockEntityRenderer.super.extractRenderState(be, state, partialTicks, cameraPos, overlay);
        state.entries.clear();
        state.fluidBoxes.clear();
        if (!(be.getLevel() instanceof ClientLevel level)) return;
        BlockPos pos = be.getBlockPos();
        double u = 1.0 / ScaleMath.GRID;

        // loop-invariant across all entries of this host — resolve once
        var biome = level.getBiome(pos);
        var cardinal = level.cardinalLighting();
        var lightEngine = level.getLightEngine();

        for (MicroEntry e : be.entries) {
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
            collectFluidBoxes(be.water, false, state.fluidBoxes, u);
            collectFluidBoxes(be.lava, true, state.fluidBoxes, u);
        }
    }

    /** Merge voxel runs along X into boxes to keep the quad count sane. */
    private static void collectFluidBoxes(long[] bits, boolean lava, List<FluidBox> out, double u) {
        for (int y = 0; y < 8; y++) {
            for (int z = 0; z < 8; z++) {
                int x = 0;
                while (x < 8) {
                    if (!MicroHostBlockEntity.bit(bits, MicroHostBlockEntity.idx(x, y, z))) {
                        x++;
                        continue;
                    }
                    int start = x;
                    while (x < 8 && MicroHostBlockEntity.bit(bits, MicroHostBlockEntity.idx(x, y, z))) x++;
                    out.add(new FluidBox(new AABB(start * u, y * u, z * u,
                            x * u, (y + 1) * u - 0.01 * u, (z + 1) * u), lava));
                }
            }
        }
    }

    @Override
    public void submit(State state, PoseStack poseStack, SubmitNodeCollector collector,
                       CameraRenderState camera) {
        for (EntryState e : state.entries) {
            poseStack.pushPose();
            poseStack.translate(e.dx(), e.dy(), e.dz());
            poseStack.scale(e.scale(), e.scale(), e.scale());
            collector.submitMovingBlock(poseStack, e.block());
            if (e.guestRenderer() != null && e.guestState() != null) {
                try {
                    e.guestState().lightCoords = state.lightCoords;
                    e.guestRenderer().submit(e.guestState(), poseStack, collector, camera);
                } catch (Exception ignored) {
                }
            }
            poseStack.popPose();
        }

        if (!state.fluidBoxes.isEmpty()) {
            TextureAtlasSprite water = RenderUtil.blockSprite(WATER_STILL);
            TextureAtlasSprite lavaSprite = RenderUtil.blockSprite(LAVA_STILL);
            int waterTint = state.waterTint;
            int light = state.lightCoords;
            List<FluidBox> boxes = List.copyOf(state.fluidBoxes);
            collector.submitCustomGeometry(poseStack, Sheets.translucentBlockSheet(),
                    (pose, consumer) -> {
                        for (FluidBox fb : boxes) {
                            TextureAtlasSprite sprite = fb.lava() ? lavaSprite : water;
                            int color = fb.lava() ? 0xFFFFFFFF : waterTint;
                            float u0 = sprite.getU(0.0F), v0 = sprite.getV(0.0F);
                            float u1 = sprite.getU((float) fb.box().getXsize());
                            float v1 = sprite.getV((float) fb.box().getZsize());
                            RenderUtil.box(pose, consumer, fb.box(), u0, v0, u1, v1, color,
                                    fb.lava() ? 0xF000F0 : light);
                        }
                    });
        }
    }
}
