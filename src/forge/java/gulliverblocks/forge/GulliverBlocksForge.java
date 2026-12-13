package gulliverblocks.forge;

import gulliverblocks.GulliverBlocks;
import gulliverblocks.command.GBCommands;
import gulliverblocks.init.GBBlocks;
import gulliverblocks.init.GBComponents;
import gulliverblocks.init.GBItems;
import gulliverblocks.platform.Services;
import net.minecraft.core.registries.Registries;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.fml.loading.FMLEnvironment;
import net.minecraftforge.registries.RegisterEvent;

/** Minecraft 1.20.1: Forge, and NeoForge 1.20.1 (a fork of it with the same API). */
@Mod(GulliverBlocks.MOD_ID)
public final class GulliverBlocksForge {
    public GulliverBlocksForge() {
        IEventBus modBus = FMLJavaModLoadingContext.get().getModEventBus();
        Services.set(new ForgePlatform());
        gulliverblocks.hands.HandEvents.set(new ForgeHandEvents()); // P4: break/use events for lattice blocks
        if (gulliverblocks.debug.SelfTest.ENABLED) ForgeHandEvents.probe();
        GulliverBlocks.init();
        // stacks keep NBT: the "components" are tag keys with an id, nothing to register (D470)
        GBComponents.register((id, type) -> type.id(id));
        gulliverblocks.migrate.Legacy.registerComponents((id, type) -> type.id(id));
        ForgeNetworking.init();
        modBus.addListener(GulliverBlocksForge::onRegister);
        MinecraftForge.EVENT_BUS.addListener((RegisterCommandsEvent e) -> GBCommands.register(e.getDispatcher(), e.getBuildContext()));
        // The ratio law (9.2, MixinPlayerDestroySpeed) replaces Gulliver's "speed x size" (D244), as on NeoForge.
        MinecraftForge.EVENT_BUS.addListener(EventPriority.LOWEST, (net.minecraftforge.event.entity.player.PlayerEvent.BreakSpeed e) -> {
            double size = gulliverblocks.api.Bodies.external(e.getEntity());
            if (size != 1.0D && size > 0.0D) e.setNewSpeed((float) (e.getNewSpeed() / size));
        });
        if (FMLEnvironment.dist == Dist.CLIENT) ForgeClient.init(modBus);
    }

    private static void onRegister(RegisterEvent event) {
        event.register(Registries.BLOCK, helper -> GBBlocks.register(helper::register));
        event.register(Registries.ITEM, helper -> GBItems.register(helper::register));
        // P8: what 1.x left in saves stays readable (ids of the old mod), and is converted when read.
        event.register(Registries.ITEM, helper -> gulliverblocks.migrate.Legacy.registerItems(helper::register));
        event.register(Registries.CREATIVE_MODE_TAB, helper -> GBItems.registerTab(helper::register));
    }
}
