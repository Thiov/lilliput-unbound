package gulliverblocks.common;

import net.minecraft.world.level.block.BambooSaplingBlock;
import net.minecraft.world.level.block.BambooStalkBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.CactusBlock;
import net.minecraft.world.level.block.SaplingBlock;
import net.minecraft.world.level.block.StemBlock;
import net.minecraft.world.level.block.SugarCaneBlock;
import net.minecraft.world.level.block.state.BlockState;

/** Classifies growth blocks for the scaled-growth capture path. */
public final class GrowthCapture {
    private GrowthCapture() {}

    /** Cap on cells a single big-block growth event may place (an 8x oak is
     *  ~30k cells; a mega-tree would be far more). Beyond this the growth is
     *  skipped and logged rather than freezing the server with one giant tree. */
    public static final long MAX_BIG_GROWTH_CELLS = 40_000L;

    /**
     * Blocks that grow by writing blocks at OTHER positions — trees, stalks,
     * fruit — and therefore need the capture/materialize path. Blocks that grow
     * in place (crops advancing AGE, nether wart, cocoa, berry bush) are NOT
     * here: the entry-write sink already advances them where they stand.
     */
    public static boolean isGrower(BlockState state) {
        Block b = state.getBlock();
        return b instanceof SaplingBlock
                || b instanceof SugarCaneBlock
                || b instanceof CactusBlock
                || b instanceof StemBlock
                || b instanceof BambooStalkBlock
                || b instanceof BambooSaplingBlock;
    }
}
