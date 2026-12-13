package gulliverblocks.fabric;

import gulliverblocks.network.GBNetwork;
import gulliverblocks.network.GBPayload;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
//#if MC >= 1.20.5
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
//#endif

/** Registers Lilliput Unbound' packet table with Fabric's networking API (Gulliver's pattern). */
public final class FabricNetworking {
    private FabricNetworking() {}

    public static void registerCommon() {
        for (GBNetwork.Spec<?> spec : GBNetwork.CLIENTBOUND) registerClientbound(spec);
        for (GBNetwork.Spec<?> spec : GBNetwork.SERVERBOUND) registerServerbound(spec);
    }

    private static <T extends GBPayload> void registerServerbound(GBNetwork.Spec<T> spec) {
        //#if MC >= 1.20.5
        PayloadTypeRegistry.serverboundPlay().register(spec.payloadType(), spec.codec());
        net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking.registerGlobalReceiver(spec.payloadType(),
                (payload, ctx) -> GBNetwork.handleServerbound(payload, ctx.player()));
        //#else
        //$$ net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking.registerGlobalReceiver(spec.id(), (server, player, handler, buf, sender) -> {
        //$$     T payload = spec.reader().apply(buf);
        //$$     server.execute(() -> GBNetwork.handleServerbound(payload, player));
        //$$ });
        //#endif
    }

    public static void registerClient() {
        for (GBNetwork.Spec<?> spec : GBNetwork.CLIENTBOUND) registerClientReceiver(spec);
        // R5 frames: any serverbound packet
        GBNetwork.toServer = new GBNetwork.ToServer() {
            @Override
            public boolean available(net.minecraft.network.protocol.common.custom.CustomPacketPayload.Type<?> type) {
                //#if MC >= 1.20.5
                return ClientPlayNetworking.canSend(type);
                //#else
                //$$ return ClientPlayNetworking.canSend(type.id());
                //#endif
            }

            @Override
            public void send(GBPayload payload) {
                //#if MC >= 1.20.5
                ClientPlayNetworking.send(payload);
                //#else
                //$$ ClientPlayNetworking.send(payload.type().id(), buffer(payload));
                //#endif
            }
        };
        // P4: lattice actions to the server
        gulliverblocks.hands.LatticeAction.setSender(new gulliverblocks.hands.LatticeAction.Sender() {
            @Override
            public boolean available() {
                //#if MC >= 1.20.5
                return ClientPlayNetworking.canSend(gulliverblocks.hands.LatticeAction.ID);
                //#else
                //$$ return ClientPlayNetworking.canSend(gulliverblocks.hands.LatticeAction.ID.id());
                //#endif
            }

            @Override
            public void send(gulliverblocks.hands.LatticeAction action) {
                //#if MC >= 1.20.5
                ClientPlayNetworking.send(action);
                //#else
                //$$ ClientPlayNetworking.send(action.type().id(), buffer(action));
                //#endif
            }
        });
    }

    private static <T extends GBPayload> void registerClientbound(GBNetwork.Spec<T> spec) {
        //#if MC >= 1.20.5
        PayloadTypeRegistry.clientboundPlay().register(spec.payloadType(), spec.codec());
        //#else
        //$$ // (before 1.20.5 a channel is its id: nothing to register)
        //#endif
    }

    private static <T extends GBPayload> void registerClientReceiver(GBNetwork.Spec<T> spec) {
        //#if MC >= 1.20.5
        ClientPlayNetworking.registerGlobalReceiver(spec.payloadType(), (payload, ctx) -> GBNetwork.handleClientbound(payload));
        //#else
        //$$ ClientPlayNetworking.registerGlobalReceiver(spec.id(), (client, handler, buf, sender) -> {
        //$$     T payload = spec.reader().apply(buf);
        //$$     client.execute(() -> GBNetwork.handleClientbound(payload));
        //$$ });
        //#endif
    }
    //#if MC < 1.20.5
    //$$
    //$$ /** A packet's bytes, for the channel of its id (D471). */
    //$$ static net.minecraft.network.FriendlyByteBuf buffer(GBPayload payload) {
    //$$     net.minecraft.network.FriendlyByteBuf buf = net.fabricmc.fabric.api.networking.v1.PacketByteBufs.create();
    //$$     payload.write(buf);
    //$$     return buf;
    //$$ }
    //#endif
}
