package gulliverblocks.fabric;

import gulliverblocks.client.GulliverBlocksClient;
import net.fabricmc.api.ClientModInitializer;

public final class GulliverBlocksFabricClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        FabricNetworking.registerClient();
        GulliverBlocksClient.init();
        // The Lattice Wand's item model type (R6 wand, D360); Fabric API has no registry for item model types.
        //#if MC >= 1.21.2
        //#if MC >= 1.21.2
        gulliverblocks.mixin.client.ItemModelsAccessorR6W.gb$r6wItemModelTypes()
                .put(gulliverblocks.client.WandItemModel.TYPE, gulliverblocks.client.WandItemModel.Unbaked.MAP_CODEC);
        //#else
        //$$ // before 1.21.2 the wand's extra models (D455)
        //$$ net.fabricmc.fabric.api.client.model.loading.v1.ModelLoadingPlugin.register(ctx -> ctx.addModels(gulliverblocks.client.WandRendererClassic.MODELS));
        //$$ gulliverblocks.client.WandRendererClassic.models = id -> net.minecraft.client.Minecraft.getInstance().getModelManager().getModel(id);
        //#endif
        //#elif MC < 1.20.5
        //$$ // the wand's extra models (D455)
        //$$ net.fabricmc.fabric.api.client.model.loading.v1.ModelLoadingPlugin.register(ctx -> ctx.addModels(gulliverblocks.client.WandRendererClassic.MODELS));
        //$$ gulliverblocks.client.WandRendererClassic.models = id -> net.minecraft.client.Minecraft.getInstance().getModelManager().getModel(id);
        //#else
        //$$ // (no item model types before 1.21.4: the wand is drawn by MixinItemRendererWandClassic)
        //#endif
    }
}
