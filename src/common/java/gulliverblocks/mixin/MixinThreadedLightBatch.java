package gulliverblocks.mixin;

import gulliverblocks.seam.LightView;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ThreadedLevelLightEngine;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.lighting.LayerLightEventListener;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.concurrent.ConcurrentLinkedQueue;

/**
 * Many nodes to check as one light task (seam/LightView, D150): when a solid
 * coarser block comes or goes, every fine cell inside it is looked at again
 * (512 at 1/8); one vanilla {@code checkBlock} task each would swamp the
 * chunk task queue. The nodes wait in a queue the light thread drains at the
 * start of its next update.
 */
@Mixin(ThreadedLevelLightEngine.class)
public abstract class MixinThreadedLightBatch implements LightView.Batch {
    @Unique
    private final ConcurrentLinkedQueue<long[]> gb$r3mNodes = new ConcurrentLinkedQueue<>();

    @Override
    public void gb$r3mCheck(long[] nodes, int chunkX, int chunkZ) {
        this.gb$r3mNodes.add(nodes);
        // an (empty) task of vanilla's own makes the engine schedule an update
        //#if MC >= 1.20.5
        ((ThreadedLevelLightEngine) (Object) this).waitForPendingTasks(chunkX, chunkZ);
        //#else
        //$$ // (before 1.20.5 there is no such task: one ordinary check of the first node)
        //$$ if (nodes.length > 0) ((ThreadedLevelLightEngine) (Object) this).checkBlock(BlockPos.of(nodes[0]));
        //#endif
    }

    @Inject(method = "runUpdate", at = @At("HEAD"))
    private void gb$r3mDrain(CallbackInfo ci) {
        if (this.gb$r3mNodes.isEmpty()) return;
        ThreadedLevelLightEngine self = (ThreadedLevelLightEngine) (Object) this;
        LayerLightEventListener block = self.getLayerListener(LightLayer.BLOCK), sky = self.getLayerListener(LightLayer.SKY);
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (long[] nodes = this.gb$r3mNodes.poll(); nodes != null; nodes = this.gb$r3mNodes.poll()) {
            for (long node : nodes) {
                pos.set(node);
                block.checkBlock(pos);
                sky.checkBlock(pos);
            }
        }
    }
}
