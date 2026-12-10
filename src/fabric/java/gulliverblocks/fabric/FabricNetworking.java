package gulliverblocks.fabric;

import gulliverblocks.network.GBNetwork;
import gulliverblocks.network.GBPayload;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;

/** Registers Gulliver Blocks' packet table with Fabric's networking API (Gulliver's pattern). */
public final class FabricNetworking {
    private FabricNetworking() {}

    public static void registerCommon() {
        for (GBNetwork.Spec<?> spec : GBNetwork.CLIENTBOUND) registerClientbound(spec);
        for (GBNetwork.Spec<?> spec : GBNetwork.SERVERBOUND) registerServerbound(spec);
    }

    private static <T extends GBPayload> void registerServerbound(GBNetwork.Spec<T> spec) {
        PayloadTypeRegistry.serverboundPlay().register(spec.payloadType(), spec.codec());
        net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking.registerGlobalReceiver(spec.payloadType(),
                (payload, ctx) -> GBNetwork.handleServerbound(payload, ctx.player()));
    }

    public static void registerClient() {
        for (GBNetwork.Spec<?> spec : GBNetwork.CLIENTBOUND) registerClientReceiver(spec);
        // R5 frames: any serverbound packet
        GBNetwork.toServer = new GBNetwork.ToServer() {
            @Override
            public boolean available(net.minecraft.network.protocol.common.custom.CustomPacketPayload.Type<?> type) {
                return ClientPlayNetworking.canSend(type);
            }

            @Override
            public void send(GBPayload payload) {
                ClientPlayNetworking.send(payload);
            }
        };
        // P4: lattice actions to the server
        gulliverblocks.hands.LatticeAction.setSender(new gulliverblocks.hands.LatticeAction.Sender() {
            @Override
            public boolean available() {
                return ClientPlayNetworking.canSend(gulliverblocks.hands.LatticeAction.ID);
            }

            @Override
            public void send(gulliverblocks.hands.LatticeAction action) {
                ClientPlayNetworking.send(action);
            }
        });
    }

    private static <T extends GBPayload> void registerClientbound(GBNetwork.Spec<T> spec) {
        PayloadTypeRegistry.clientboundPlay().register(spec.payloadType(), spec.codec());
    }

    private static <T extends GBPayload> void registerClientReceiver(GBNetwork.Spec<T> spec) {
        ClientPlayNetworking.registerGlobalReceiver(spec.payloadType(), (payload, ctx) -> GBNetwork.handleClientbound(payload));
    }
}
