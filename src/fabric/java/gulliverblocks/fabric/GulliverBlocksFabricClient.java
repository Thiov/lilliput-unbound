package gulliverblocks.fabric;

import gulliverblocks.client.GulliverBlocksClient;
import net.fabricmc.api.ClientModInitializer;

public final class GulliverBlocksFabricClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        FabricNetworking.registerClient();
        GulliverBlocksClient.init();
        // The Lattice Wand's item model type (R6 wand, D360); Fabric API has no registry for item model types.
        gulliverblocks.mixin.client.ItemModelsAccessorR6W.gb$r6wItemModelTypes()
                .put(gulliverblocks.client.WandItemModel.TYPE, gulliverblocks.client.WandItemModel.Unbaked.MAP_CODEC);
    }
}
