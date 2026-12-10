package gulliverblocks.neoforge;

import gulliverblocks.hands.LatticeAction;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;

/** Client only: how the client sends lattice actions (and whether the server takes them). */
final class NeoForgeClientHands {
    private NeoForgeClientHands() {}

    static void init() {
        // R5 frames: any serverbound packet
        gulliverblocks.network.GBNetwork.toServer = new gulliverblocks.network.GBNetwork.ToServer() {
            @Override
            public boolean available(net.minecraft.network.protocol.common.custom.CustomPacketPayload.Type<?> type) {
                ClientPacketListener c = Minecraft.getInstance().getConnection();
                return c != null && c.hasChannel(type);
            }

            @Override
            public void send(gulliverblocks.network.GBPayload payload) {
                ClientPacketDistributor.sendToServer(payload);
            }
        };
        LatticeAction.setSender(new LatticeAction.Sender() {
            @Override
            public boolean available() {
                ClientPacketListener c = Minecraft.getInstance().getConnection();
                return c != null && c.hasChannel(LatticeAction.ID);
            }

            @Override
            public void send(LatticeAction action) {
                ClientPacketDistributor.sendToServer(action);
            }
        });
    }
}
