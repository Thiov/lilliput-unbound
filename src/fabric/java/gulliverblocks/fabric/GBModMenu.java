package gulliverblocks.fabric;

import com.terraformersmc.modmenu.api.ConfigScreenFactory;
import com.terraformersmc.modmenu.api.ModMenuApi;
import gulliverblocks.client.GBConfigScreen;

/** Mod Menu's settings button (only loaded when Mod Menu is installed; Mod Menu stays optional). */
public final class GBModMenu implements ModMenuApi {
    @Override
    public ConfigScreenFactory<?> getModConfigScreenFactory() {
        return GBConfigScreen::new;
    }
}
