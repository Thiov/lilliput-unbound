package gulliverblocks.neoforge;

//#if MC >= 1.21.2
import gulliverblocks.client.WandItemModel;
import net.neoforged.neoforge.client.event.RegisterItemModelsEvent;
//#endif
import net.neoforged.bus.api.IEventBus;

/** Client only: the Lattice Wand's item model type (R6 wand, D360); before 1.21.2 its extra models (D455). */
final class NeoForgeClientModels {
    private NeoForgeClientModels() {}

    static void init(IEventBus modBus) {
        //#if MC >= 1.21.2
        modBus.addListener((RegisterItemModelsEvent e) -> e.register(WandItemModel.TYPE, WandItemModel.Unbaked.MAP_CODEC));
        //#else
        //$$ modBus.addListener((net.neoforged.neoforge.client.event.ModelEvent.RegisterAdditional e) -> gulliverblocks.client.WandRendererClassic.MODELS
        //$$         .forEach(id -> e.register(net.minecraft.client.resources.model.ModelResourceLocation.standalone(id))));
        //$$ gulliverblocks.client.WandRendererClassic.models = id -> net.minecraft.client.Minecraft.getInstance().getModelManager()
        //$$         .getModel(net.minecraft.client.resources.model.ModelResourceLocation.standalone(id));
        //#endif
    }
}
