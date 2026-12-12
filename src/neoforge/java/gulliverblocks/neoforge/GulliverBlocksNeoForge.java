package gulliverblocks.neoforge;

import gulliverblocks.GulliverBlocks;
import gulliverblocks.command.GBCommands;
import gulliverblocks.init.GBBlocks;
import gulliverblocks.init.GBComponents;
import gulliverblocks.init.GBItems;
import gulliverblocks.init.GBTickets;
import gulliverblocks.platform.Services;
import net.minecraft.core.registries.Registries;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.registries.RegisterEvent;

@Mod(GulliverBlocks.MOD_ID)
public final class GulliverBlocksNeoForge {
    public GulliverBlocksNeoForge(IEventBus modBus, ModContainer container) {
        Services.set(new NeoForgePlatform());
        gulliverblocks.hands.HandEvents.set(new NeoForgeHandEvents()); // P4: break/use events for lattice blocks
        if (gulliverblocks.debug.SelfTest.ENABLED) NeoForgeHandEvents.probe();
        GulliverBlocks.init();
        modBus.addListener(GulliverBlocksNeoForge::onRegister);
        modBus.addListener(NeoForgeNetworking::register);
        NeoForge.EVENT_BUS.addListener((RegisterCommandsEvent e) -> GBCommands.register(e.getDispatcher(), e.getBuildContext()));
        // The ratio law (9.2, MixinPlayerDestroySpeed) replaces Gulliver's "speed x size" (D244): Gulliver applies its factor
        // through this event inside getDestroySpeed, so it is undone here, last, before the law is applied at the return.
        NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.LOWEST,
                (net.neoforged.neoforge.event.entity.player.PlayerEvent.BreakSpeed e) -> {
                    double size = gulliverblocks.api.Bodies.external(e.getEntity());
                    if (size != 1.0D && size > 0.0D) e.setNewSpeed((float) (e.getNewSpeed() / size));
                });
        if (FMLEnvironment.getDist().isClient()) {
            gulliverblocks.client.GulliverBlocksClient.init();
            NeoForgeClientHands.init(); // P4: lattice actions to the server
            NeoForgeClientConfig.init(container); // P8: the mod list's Config button
            //#if MC >= 1.21.2
            NeoForgeClientModels.init(modBus); // R6 wand: the Lattice Wand's item model type
            //#else
            //$$ // (no item model types before 1.21.4: the wand is drawn by MixinItemRendererWandClassic)
            //#endif
        }
    }

    private static void onRegister(RegisterEvent event) {
        event.register(Registries.BLOCK, helper -> GBBlocks.register(helper::register));
        event.register(Registries.ITEM, helper -> GBItems.register(helper::register));
        // P8: what 1.x left in saves stays readable (ids of the old mod), and is converted when read.
        event.register(Registries.ITEM, helper -> gulliverblocks.migrate.Legacy.registerItems(helper::register));
        event.register(Registries.DATA_COMPONENT_TYPE, helper -> gulliverblocks.migrate.Legacy.registerComponents(helper::register));
        event.register(Registries.CREATIVE_MODE_TAB, helper -> GBItems.registerTab(helper::register));
        //#if MC >= 1.21.2
        event.register(Registries.TICKET_TYPE, helper -> GBTickets.register(helper::register));
        //#endif
        event.register(Registries.DATA_COMPONENT_TYPE, helper -> GBComponents.register(helper::register));
    }
}
