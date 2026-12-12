//#if MC >= 1.21.2
package gulliverblocks.neoforge;

import gulliverblocks.client.WandItemModel;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.RegisterItemModelsEvent;

/** Client only: the Lattice Wand's item model type (R6 wand, D360). */
final class NeoForgeClientModels {
    private NeoForgeClientModels() {}

    static void init(IEventBus modBus) {
        modBus.addListener((RegisterItemModelsEvent e) -> e.register(WandItemModel.TYPE, WandItemModel.Unbaked.MAP_CODEC));
    }
}
//#endif
