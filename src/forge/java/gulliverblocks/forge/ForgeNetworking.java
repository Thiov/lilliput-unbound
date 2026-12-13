package gulliverblocks.forge;

import gulliverblocks.GulliverBlocks;
import gulliverblocks.network.GBNetwork;
import gulliverblocks.network.GBPayload;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraftforge.network.Channel;
import net.minecraftforge.network.ChannelBuilder;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.payload.PayloadFlow;
import net.minecraftforge.network.payload.PayloadProtocol;

/** Lilliput Unbound' packet table as one Forge payload channel (Gulliver's pattern). */
public final class ForgeNetworking {
    private ForgeNetworking() {}

    static final Channel<CustomPacketPayload> CHANNEL;

    static {
        // optional(): vanilla clients may still join a Lilliput Unbound server.
        PayloadProtocol<RegistryFriendlyByteBuf, CustomPacketPayload> play = ChannelBuilder
                .named(GulliverBlocks.id("main"))
                .networkProtocolVersion(1)
                .optional()
                .payloadChannel()
                .play();
        PayloadFlow<RegistryFriendlyByteBuf, CustomPacketPayload> flow = play.clientbound();
        for (GBNetwork.Spec<?> spec : GBNetwork.CLIENTBOUND) flow = clientbound(flow, spec);
        flow = flow.serverbound();
        for (GBNetwork.Spec<?> spec : GBNetwork.SERVERBOUND) flow = serverbound(flow, spec);
        CHANNEL = flow.build();
    }

    /** Forces the channel to be built during mod construction. */
    static void init() {}

    /** A clientbound payload as the packet Forge sends for it (vanilla's payload packet can't encode a channel's own payload). */
    @SuppressWarnings("unchecked")
    public static Packet<ClientGamePacketListener> packet(GBPayload payload) {
        return (Packet<ClientGamePacketListener>) (Packet<?>) NetworkDirection.PLAY_TO_CLIENT.buildPacket(CHANNEL, payload);
    }

    private static <T extends GBPayload> PayloadFlow<RegistryFriendlyByteBuf, CustomPacketPayload> clientbound(
            PayloadFlow<RegistryFriendlyByteBuf, CustomPacketPayload> flow, GBNetwork.Spec<T> spec) {
        return flow.addMain(spec.payloadType(), spec.codec().<RegistryFriendlyByteBuf>cast(),
                (payload, ctx) -> GBNetwork.handleClientbound(payload));
    }

    private static <T extends GBPayload> PayloadFlow<RegistryFriendlyByteBuf, CustomPacketPayload> serverbound(
            PayloadFlow<RegistryFriendlyByteBuf, CustomPacketPayload> flow, GBNetwork.Spec<T> spec) {
        return flow.addMain(spec.payloadType(), spec.codec().<RegistryFriendlyByteBuf>cast(), (payload, ctx) -> {
            if (ctx.getSender() != null) GBNetwork.handleServerbound(payload, ctx.getSender());
        });
    }
}
