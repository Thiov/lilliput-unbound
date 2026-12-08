package gulliverblocks.neoforge;

import gulliverblocks.client.GBConfigScreen;
import net.neoforged.fml.ModContainer;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;

/** Client only: the mod list's Config button opens the settings screen. */
final class NeoForgeClientConfig {
    private NeoForgeClientConfig() {}

    static void init(ModContainer container) {
        container.registerExtensionPoint(IConfigScreenFactory.class, (mod, parent) -> new GBConfigScreen(parent));
    }
}
