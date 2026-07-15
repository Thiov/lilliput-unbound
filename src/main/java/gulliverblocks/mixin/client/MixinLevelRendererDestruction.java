package gulliverblocks.mixin.client;

import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import java.util.SortedSet;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.server.level.BlockDestructionProgress;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * Exposes LevelRenderer's private per-block destruction-progress map so a big
 * block's MASTER cell can find the crack stage of ANY cell being mined. Vanilla
 * keys destroy progress by each block-entity's own pos and culls non-rendering
 * cells before extract, so a mined FILLER never receives its {@code breakProgress};
 * the master reads the map directly to draw one crack overlay over the whole
 * scaled block.
 */
@Mixin(LevelRenderer.class)
public interface MixinLevelRendererDestruction {

    @Accessor("destructionProgress")
    Long2ObjectMap<SortedSet<BlockDestructionProgress>> gulliverblocks$destructionProgress();
}
