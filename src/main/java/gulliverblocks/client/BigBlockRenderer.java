package gulliverblocks.client;

import com.mojang.blaze3d.vertex.PoseStack;
import gulliverblocks.block.BigBlockEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.block.MovingBlockRenderState;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.Vec3;

/**
 * Renders the master cell of a 2x/4x/8x block as its real model scaled
 * up (texels magnify, exactly like the world looks to a shrunken
 * Gulliver player). Fillers render nothing.
 */
public class BigBlockRenderer
        implements BlockEntityRenderer<BigBlockEntity, BigBlockRenderer.State> {

    public static class State extends BlockEntityRenderState {
        MovingBlockRenderState block;
        float scale = 1.0F;
        BlockEntityRenderer<BlockEntity, BlockEntityRenderState> guestRenderer;
        BlockEntityRenderState guestState;
        net.minecraft.world.level.block.state.BlockState contained;
        net.minecraft.core.BlockPos masterPos;
        int crackProgress = -1;
    }

    @Override
    public State createRenderState() {
        return new State();
    }

    @Override
    public void extractRenderState(BigBlockEntity be, State state, float partialTicks,
                                   Vec3 cameraPos, ModelFeatureRenderer.CrumblingOverlay overlay) {
        BlockEntityRenderer.super.extractRenderState(be, state, partialTicks, cameraPos, overlay);
        state.block = null;
        state.guestRenderer = null;
        state.guestState = null;
        state.crackProgress = -1;
        if (!be.isMaster() || !(be.getLevel() instanceof ClientLevel level)) return;
        state.block = RenderUtil.movingBlock(be.getBlockPos(), be.contained, level);
        state.scale = be.scale();
        state.contained = be.contained;
        state.masterPos = be.getBlockPos();
        // the mined cell is often a filler that renders nothing, so read the
        // whole structure's destroy progress from the master and crack it all.
        state.crackProgress = CrumblingUtil.maxProgressInBounds(be.getBlockPos(), be.edgeCells());
        BlockEntity guest = be.getGuest();
        if (guest != null) {
            try {
                state.guestRenderer = Minecraft.getInstance().getBlockEntityRenderDispatcher()
                        .getRenderer(guest);
                if (state.guestRenderer != null) {
                    state.guestState = state.guestRenderer.createRenderState();
                    state.guestRenderer.extractRenderState(guest, state.guestState, partialTicks,
                            cameraPos, null);
                }
            } catch (Exception ex) {
                state.guestRenderer = null;
                state.guestState = null;
            }
        }
    }

    @Override
    public void submit(State state, PoseStack poseStack, SubmitNodeCollector collector,
                       CameraRenderState camera) {
        if (state.block == null) return;
        poseStack.pushPose();
        poseStack.scale(state.scale, state.scale, state.scale);
        collector.submitMovingBlock(poseStack, state.block);
        if (state.crackProgress >= 0 && state.contained != null) {
            CrumblingUtil.submitCrack(poseStack, collector, state.contained,
                    state.masterPos, state.crackProgress);
        }
        if (state.guestRenderer != null && state.guestState != null) {
            try {
                state.guestState.lightCoords = state.lightCoords;
                state.guestRenderer.submit(state.guestState, poseStack, collector, camera);
            } catch (Exception ignored) {
            }
        }
        poseStack.popPose();
    }

    @Override
    public boolean shouldRenderOffScreen() {
        return true; // the master's model extends far beyond its own cell
    }

    @Override
    public boolean shouldRender(BigBlockEntity be, Vec3 cameraPos) {
        // Only the master draws anything; rejecting fillers here stops
        // tryExtractRenderState from allocating a render-state per filler cell
        // every frame (an 8x block would otherwise churn 512 states/frame).
        return be.isMaster() && BlockEntityRenderer.super.shouldRender(be, cameraPos);
    }

    @Override
    public int getViewDistance() {
        return 128;
    }
}
