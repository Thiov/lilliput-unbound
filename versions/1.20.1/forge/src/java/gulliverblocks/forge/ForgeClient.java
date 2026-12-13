package gulliverblocks.forge;

import gulliverblocks.client.GBConfigScreen;
import gulliverblocks.client.WandRendererClassic;
import gulliverblocks.hands.LatticeAction;
import gulliverblocks.network.GBNetwork;
import gulliverblocks.network.GBPayload;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraftforge.client.ConfigScreenHandler;
import net.minecraftforge.client.event.ModelEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.ModLoadingContext;

/** Client only: the client's start, the packets to the server, the mod list's Config button and the wand's extra models (D455). */
final class ForgeClient {
    private ForgeClient() {}

    static void init(IEventBus modBus) {
        gulliverblocks.client.GulliverBlocksClient.init();
        GBNetwork.toServer = new GBNetwork.ToServer() {
            @Override
            public boolean available(CustomPacketPayload.Type<?> type) {
                return present();
            }

            @Override
            public void send(GBPayload payload) {
                ForgeNetworking.CHANNEL.sendToServer(payload);
            }
        };
        LatticeAction.setSender(new LatticeAction.Sender() {
            @Override
            public boolean available() {
                return present();
            }

            @Override
            public void send(LatticeAction action) {
                ForgeNetworking.CHANNEL.sendToServer(action);
            }
        });
        ModLoadingContext.get().registerExtensionPoint(ConfigScreenHandler.ConfigScreenFactory.class,
                () -> new ConfigScreenHandler.ConfigScreenFactory((mc, parent) -> new GBConfigScreen(parent)));
        modBus.addListener((ModelEvent.RegisterAdditional e) -> WandRendererClassic.MODELS.forEach(e::register));
        WandRendererClassic.models = id -> Minecraft.getInstance().getModelManager().getModel(id);
    }

    private static boolean present() {
        ClientPacketListener c = Minecraft.getInstance().getConnection();
        return c != null && ForgeNetworking.present(c.getConnection());
    }
}
