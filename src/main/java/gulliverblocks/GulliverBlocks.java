package gulliverblocks;

import gulliverblocks.common.BreakHandler;
import gulliverblocks.common.WandInteraction;
import gulliverblocks.init.GBBlockEntities;
import gulliverblocks.init.GBBlocks;
import gulliverblocks.init.GBCreativeTab;
import gulliverblocks.init.GBDataComponents;
import gulliverblocks.init.GBItems;
import gulliverblocks.init.GBParticles;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.resources.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class GulliverBlocks implements ModInitializer {
    public static final String MOD_ID = "gulliverblocks";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    public static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(MOD_ID, path);
    }

    @Override
    public void onInitialize() {
        LOGGER.info("Gulliver Blocks initializing — every block, every size");
        GBBlocks.init();
        GBBlockEntities.init();
        GBDataComponents.init();
        GBItems.init();
        GBParticles.init();
        GBCreativeTab.init();
        BreakHandler.register();
        WandInteraction.register();
        if (FabricLoader.getInstance().isModLoaded("gulliver")) {
            LOGGER.info("Gulliver detected — player-size break speed and relative sound "
                    + "pitch compose with scaled blocks automatically. Enjoy both sides of scale.");
        }
    }
}
