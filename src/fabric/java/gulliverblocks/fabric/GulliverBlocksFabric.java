package gulliverblocks.fabric;

import gulliverblocks.GulliverBlocks;
import gulliverblocks.command.GBCommands;
import gulliverblocks.init.GBBlocks;
import gulliverblocks.init.GBComponents;
import gulliverblocks.init.GBItems;
import gulliverblocks.init.GBTickets;
import gulliverblocks.platform.Services;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;

public final class GulliverBlocksFabric implements ModInitializer {
    @Override
    public void onInitialize() {
        Services.set(new FabricPlatform());
        gulliverblocks.hands.HandEvents.set(new FabricHandEvents()); // P4: break/use events for lattice blocks
        if (gulliverblocks.debug.SelfTest.ENABLED) FabricHandEvents.probe();
        GulliverBlocks.init();
        GBBlocks.register((id, block) -> Registry.register(BuiltInRegistries.BLOCK, id, block));
        GBItems.register((id, item) -> Registry.register(BuiltInRegistries.ITEM, id, item));
        GBItems.registerTab((id, tab) -> Registry.register(BuiltInRegistries.CREATIVE_MODE_TAB, id, tab));
        //#if MC >= 1.21.2
        GBTickets.register((id, type) -> Registry.register(BuiltInRegistries.TICKET_TYPE, id, type));
        //#endif
        //#if MC >= 1.20.5
        GBComponents.register((id, type) -> Registry.register(BuiltInRegistries.DATA_COMPONENT_TYPE, id, type));
        //#else
        //$$ // stacks keep NBT: the "components" are tag keys with an id, nothing to register (D470)
        //$$ GBComponents.register((id, type) -> type.id(id));
        //#endif
        // P8: what 1.x left in saves stays readable (ids of the old mod), and is converted when read.
        gulliverblocks.migrate.Legacy.registerItems((id, item) -> Registry.register(BuiltInRegistries.ITEM, id, item));
        //#if MC >= 1.20.5
        gulliverblocks.migrate.Legacy.registerComponents((id, type) -> Registry.register(BuiltInRegistries.DATA_COMPONENT_TYPE, id, type));
        //#else
        //$$ gulliverblocks.migrate.Legacy.registerComponents((id, type) -> type.id(id));
        //#endif
        FabricNetworking.registerCommon();
        CommandRegistrationCallback.EVENT.register((dispatcher, context, environment) -> GBCommands.register(dispatcher, context));
    }
}
