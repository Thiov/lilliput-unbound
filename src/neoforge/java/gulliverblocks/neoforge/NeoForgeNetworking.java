package gulliverblocks.neoforge;

import gulliverblocks.network.GBNetwork;
import gulliverblocks.network.GBPayload;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/** Registers Gulliver Blocks' packet table with NeoForge's payload system (Gulliver's pattern). */
final class NeoForgeNetworking {
    private NeoForgeNetworking() {}

    static void register(RegisterPayloadHandlersEvent event) {
        // optional(): vanilla clients may still join a Gulliver Blocks server.
        PayloadRegistrar registrar = event.registrar("1").optional();
        for (GBNetwork.Spec<?> spec : GBNetwork.CLIENTBOUND) clientbound(registrar, spec);
    }

    private static <T extends GBPayload> void clientbound(PayloadRegistrar registrar, GBNetwork.Spec<T> spec) {
        registrar.playToClient(spec.payloadType(), spec.codec(), (payload, ctx) -> GBNetwork.handleClientbound(payload));
    }
}
