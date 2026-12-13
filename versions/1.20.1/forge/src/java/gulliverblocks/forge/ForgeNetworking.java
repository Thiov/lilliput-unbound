package gulliverblocks.forge;

import gulliverblocks.GulliverBlocks;
import gulliverblocks.network.GBNetwork;
import gulliverblocks.network.GBPayload;
import net.minecraft.network.Connection;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;
import org.jspecify.annotations.Nullable;

/** Lilliput's packet table as one Forge 1.20.1 SimpleChannel (D471); a side without the mod may still join. */
final class ForgeNetworking {
    private ForgeNetworking() {}

    // Message ids follow the packet table's order: bump whenever it changes.
    private static final String VERSION = "1";

    static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(GulliverBlocks.id("main"),
            () -> VERSION, NetworkRegistry.acceptMissingOr(VERSION), NetworkRegistry.acceptMissingOr(VERSION));

    private static int index;

    static void init() {
        for (GBNetwork.Spec<?> spec : GBNetwork.CLIENTBOUND) register(spec, NetworkDirection.PLAY_TO_CLIENT);
        for (GBNetwork.Spec<?> spec : GBNetwork.SERVERBOUND) register(spec, NetworkDirection.PLAY_TO_SERVER);
    }

    private static <T extends GBPayload> void register(GBNetwork.Spec<T> spec, NetworkDirection dir) {
        CHANNEL.messageBuilder(spec.type(), index++, dir)
                .encoder((msg, buf) -> msg.write(buf))
                .decoder(buf -> spec.reader().apply(buf))
                .consumerMainThread((msg, ctx) -> {
                    if (dir == NetworkDirection.PLAY_TO_CLIENT) GBNetwork.handleClientbound(msg);
                    else if (ctx.get().getSender() != null) GBNetwork.handleServerbound(msg, ctx.get().getSender());
                })
                .add();
    }

    /** Whether the other side of this connection has the channel (a self-test player's dummy connection has no netty channel). */
    static boolean present(@Nullable Connection connection) {
        return connection != null && connection.channel() != null && CHANNEL.isRemotePresent(connection);
    }

    static void toPlayer(net.minecraft.server.level.ServerPlayer player, GBPayload payload) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), payload);
    }
}
