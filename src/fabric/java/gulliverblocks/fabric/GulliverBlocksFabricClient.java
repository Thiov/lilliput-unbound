package gulliverblocks.fabric;

import gulliverblocks.client.GulliverBlocksClient;
import net.fabricmc.api.ClientModInitializer;

public final class GulliverBlocksFabricClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        FabricNetworking.registerClient();
        GulliverBlocksClient.init();
    }
}
