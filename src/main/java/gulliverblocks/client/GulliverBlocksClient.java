package gulliverblocks.client;

import gulliverblocks.init.GBBlockEntities;
import net.fabricmc.api.ClientModInitializer;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderers;

public class GulliverBlocksClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        BlockEntityRenderers.register(GBBlockEntities.MICRO_HOST, ctx -> new MicroHostRenderer());
        BlockEntityRenderers.register(GBBlockEntities.BIG_BLOCK, ctx -> new BigBlockRenderer());
    }
}
