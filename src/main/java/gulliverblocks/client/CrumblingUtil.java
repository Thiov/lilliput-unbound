package gulliverblocks.client;

import com.mojang.blaze3d.vertex.PoseStack;
import gulliverblocks.mixin.client.MixinLevelRendererDestruction;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import java.util.SortedSet;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.BlockDestructionProgress;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Draws the vanilla destroy-progress crack overlay on scaled blocks. Vanilla's
 * two crumbling paths don't reach us: {@code submitMovingBlock}/{@code
 * submitBlockModel} carry no crumbling, and our blocks are INVISIBLE so the
 * section-render breaking pass skips them. So we issue a separate
 * {@code submitBreakingBlockModel} pass over the contained state's model,
 * exactly mirroring {@code LevelRenderer.submitBlockDestroyAnimation}.
 */
public final class CrumblingUtil {
    private CrumblingUtil() {}

    /**
     * Submit the crack overlay for {@code state} at the current (already scaled)
     * pose. {@code progress} is the 0..9 destroy stage; negative = nothing to draw.
     */
    public static void submitCrack(PoseStack poseStack, SubmitNodeCollector collector,
                                   BlockState state, BlockPos seedPos, int progress) {
        if (progress < 0) return;
        try {
            BlockStateModel model = Minecraft.getInstance().getModelManager()
                    .getBlockStateModelSet().get(state);
            long seed = state.getSeed(seedPos);
            collector.submitBreakingBlockModel(poseStack, model, seed, progress);
        } catch (Exception ex) {
            RenderUtil.logRenderProblem("crack " + state.getBlock(), ex);
        }
    }

    /**
     * Highest destroy stage of any block position within [master, master+n) —
     * used by a big block's master to crack the whole structure when ANY cell
     * (often a filler that renders nothing) is being mined. -1 if none.
     */
    public static int maxProgressInBounds(BlockPos master, int n) {
        Long2ObjectMap<SortedSet<BlockDestructionProgress>> map = destructionMap();
        if (map == null || map.isEmpty()) return -1;
        int best = -1;
        for (SortedSet<BlockDestructionProgress> set : map.values()) {
            if (set == null || set.isEmpty()) continue;
            BlockDestructionProgress bp = set.last();
            BlockPos p = bp.getPos();
            int dx = p.getX() - master.getX();
            int dy = p.getY() - master.getY();
            int dz = p.getZ() - master.getZ();
            if (dx >= 0 && dx < n && dy >= 0 && dy < n && dz >= 0 && dz < n) {
                best = Math.max(best, bp.getProgress());
            }
        }
        return best;
    }

    private static Long2ObjectMap<SortedSet<BlockDestructionProgress>> destructionMap() {
        try {
            return ((MixinLevelRendererDestruction) (Object) Minecraft.getInstance().levelRenderer)
                    .gulliverblocks$destructionProgress();
        } catch (Exception ex) {
            return null;
        }
    }
}
