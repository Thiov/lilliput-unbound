package gulliverblocks;

import net.minecraft.resources.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Gulliver Blocks 2, "the Lattice" (docs/DESIGN.md): every scale of block
 * lives as ordinary vanilla content in a level of its own lattice, laid
 * over the real world by an ownership octree.
 */
public final class GulliverBlocks {
    public static final String MOD_ID = "gulliver_blocks";
    public static final Logger LOGGER = LoggerFactory.getLogger("Gulliver Blocks");

    private GulliverBlocks() {}

    public static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(MOD_ID, path);
    }

    /** Common setup, called first by every loader entrypoint (after the platform is set). */
    public static void init() {
        GBConfig.load();
        gulliverblocks.matter.Exporter.install();
        gulliverblocks.frame.GulliverFrames.install();
        gulliverblocks.network.FrameHandshake.init(); // R5 frames: who predicts frames (D252)
    }
}
