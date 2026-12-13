package gulliverblocks.forge;

import gulliverblocks.client.GBConfigScreen;
import gulliverblocks.client.GulliverBlocksClient;
import gulliverblocks.hands.LatticeAction;
import gulliverblocks.network.GBNetwork;
import gulliverblocks.network.GBPayload;
import net.minecraft.client.Minecraft;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraftforge.client.ConfigScreenHandler;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.network.PacketDistributor;

/** Client only: what the NeoForgeClient* classes do there. Kept apart so a dedicated server never loads it. */
final class GulliverBlocksForgeClient {
    private GulliverBlocksForgeClient() {}

    //#if MC >= 1.21.2
    static void init(FMLJavaModLoadingContext context) {
    //#else
    //$$ static void init(FMLJavaModLoadingContext context, net.minecraftforge.eventbus.api.IEventBus modBus) {
    //#endif
        GulliverBlocksClient.init();
        sender(); // P4: lattice actions to the server
        // P8: the mod list's Config button
        context.registerExtensionPoint(ConfigScreenHandler.ConfigScreenFactory.class,
                () -> new ConfigScreenHandler.ConfigScreenFactory((mc, parent) -> new GBConfigScreen(parent)));
        // The Lattice Wand's look (R6 wand, D360)
        //#if MC >= 1.21.2
        // Forge has no event for item model types: the id map itself, as on Fabric.
        gulliverblocks.mixin.client.ItemModelsAccessorR6W.gb$r6wItemModelTypes()
                .put(gulliverblocks.client.WandItemModel.TYPE, gulliverblocks.client.WandItemModel.Unbaked.MAP_CODEC);
        //#else
        //$$ // before 1.21.2 its extra models (D455)
        //$$ modBus.addListener((net.minecraftforge.client.event.ModelEvent.RegisterAdditional e) -> gulliverblocks.client.WandRendererClassic.MODELS
        //$$         .forEach(id -> e.register(net.minecraft.client.resources.model.ModelResourceLocation.inventory(id))));
        //$$ gulliverblocks.client.WandRendererClassic.models = id -> Minecraft.getInstance().getModelManager()
        //$$         .getModel(net.minecraft.client.resources.model.ModelResourceLocation.inventory(id));
        //#endif
    }

    private static boolean present() {
        var c = Minecraft.getInstance().getConnection();
        return c != null && ForgeNetworking.CHANNEL.isRemotePresent(c.getConnection());
    }

    private static void sender() {
        // R5 frames: any serverbound packet
        GBNetwork.toServer = new GBNetwork.ToServer() {
            @Override
            public boolean available(CustomPacketPayload.Type<?> type) {
                return present();
            }

            @Override
            public void send(GBPayload payload) {
                ForgeNetworking.CHANNEL.send(payload, PacketDistributor.SERVER.noArg());
            }
        };
        LatticeAction.setSender(new LatticeAction.Sender() {
            @Override
            public boolean available() {
                return present();
            }

            @Override
            public void send(LatticeAction action) {
                ForgeNetworking.CHANNEL.send(action, PacketDistributor.SERVER.noArg());
            }
        });
    }
}
