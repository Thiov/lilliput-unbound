package gulliverblocks.forge;

import gulliverblocks.GulliverBlocks;
import gulliverblocks.command.GBCommands;
import gulliverblocks.init.GBBlocks;
import gulliverblocks.init.GBComponents;
import gulliverblocks.init.GBItems;
import gulliverblocks.init.GBTickets;
import gulliverblocks.platform.Services;
import net.minecraft.core.registries.Registries;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
//#if MC >= 1.21.2
import net.minecraftforge.eventbus.api.bus.BusGroup;
import net.minecraftforge.eventbus.api.listener.Priority;
//#else
//$$ import net.minecraftforge.common.MinecraftForge;
//$$ import net.minecraftforge.eventbus.api.EventPriority;
//$$ import net.minecraftforge.eventbus.api.IEventBus;
//#endif
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.fml.loading.FMLEnvironment;
import net.minecraftforge.registries.RegisterEvent;

/** Forge's entrypoint: one event bus per event (EventBus 7) from 1.21.6 on, the mod and game buses (EventBus 6) on 1.21.1. */
@Mod(GulliverBlocks.MOD_ID)
public final class GulliverBlocksForge {
    public GulliverBlocksForge(FMLJavaModLoadingContext context) {
        Services.set(new ForgePlatform());
        gulliverblocks.hands.HandEvents.set(new ForgeHandEvents()); // P4: break/use events for lattice blocks
        if (gulliverblocks.debug.SelfTest.ENABLED) ForgeHandEvents.probe();
        GulliverBlocks.init();
        ForgeNetworking.init();
        //#if MC >= 1.21.2
        BusGroup modBus = context.getModBusGroup();
        RegisterEvent.getBus(modBus).addListener(GulliverBlocksForge::onRegister);
        RegisterCommandsEvent.BUS.addListener(e -> GBCommands.register(e.getDispatcher(), e.getBuildContext()));
        // As on NeoForge (D244): Gulliver applies its "speed x size" through this event, undone here before the ratio law.
        PlayerEvent.BreakSpeed.BUS.addListener(Priority.LOWEST, e -> {
            unscaleGulliver(e);
            return false;
        });
        if (FMLEnvironment.dist == Dist.CLIENT) GulliverBlocksForgeClient.init(context);
        //#else
        //$$ IEventBus modBus = context.getModEventBus();
        //$$ modBus.addListener(GulliverBlocksForge::onRegister);
        //$$ MinecraftForge.EVENT_BUS.addListener((RegisterCommandsEvent e) -> GBCommands.register(e.getDispatcher(), e.getBuildContext()));
        //$$ // As on NeoForge (D244): Gulliver applies its "speed x size" through this event, undone here before the ratio law.
        //$$ MinecraftForge.EVENT_BUS.addListener(EventPriority.LOWEST, (PlayerEvent.BreakSpeed e) -> unscaleGulliver(e));
        //$$ if (FMLEnvironment.dist == Dist.CLIENT) GulliverBlocksForgeClient.init(context, modBus);
        //#endif
    }

    private static void unscaleGulliver(PlayerEvent.BreakSpeed e) {
        double size = gulliverblocks.api.Bodies.external(e.getEntity());
        if (size != 1.0D && size > 0.0D) e.setNewSpeed((float) (e.getNewSpeed() / size));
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
