package gulliverblocks.neoforge;

import gulliverblocks.network.GBNetwork;
import gulliverblocks.network.GBPayload;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/** Registers Lilliput Unbound' packet table with NeoForge's payload system (Gulliver's pattern). */
final class NeoForgeNetworking {
    private NeoForgeNetworking() {}

    static void register(RegisterPayloadHandlersEvent event) {
        // optional(): vanilla clients may still join a Lilliput Unbound server.
        PayloadRegistrar registrar = event.registrar("1").optional();
        for (GBNetwork.Spec<?> spec : GBNetwork.CLIENTBOUND) clientbound(registrar, spec);
        for (GBNetwork.Spec<?> spec : GBNetwork.SERVERBOUND) serverbound(registrar, spec);
    }

    private static <T extends GBPayload> void serverbound(PayloadRegistrar registrar, GBNetwork.Spec<T> spec) {
        registrar.playToServer(spec.payloadType(), spec.codec(), (payload, ctx) -> {
            if (ctx.player() instanceof net.minecraft.server.level.ServerPlayer sp) GBNetwork.handleServerbound(payload, sp);
        });
    }

    private static <T extends GBPayload> void clientbound(PayloadRegistrar registrar, GBNetwork.Spec<T> spec) {
        registrar.playToClient(spec.payloadType(), spec.codec(), (payload, ctx) -> GBNetwork.handleClientbound(payload));
    }
}
