package gulliverblocks.network;

import gulliverblocks.network.LatticePayloads.BlockEntityData;
import gulliverblocks.network.LatticePayloads.BlockEvent;
import gulliverblocks.network.LatticePayloads.BlockUpdate;
import gulliverblocks.network.LatticePayloads.Chunk;
import gulliverblocks.network.LatticePayloads.Forget;
import gulliverblocks.network.LatticePayloads.SectionUpdate;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

import java.util.List;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * Loader-neutral packet table (DESIGN.md 15), Gulliver's pattern: each
 * loader walks {@link #CLIENTBOUND} to register its channels and routes
 * received packets to {@link #handleClientbound}, which the client
 * entrypoint points at the client lattice levels. P1 has no serverbound
 * packets; interactions (LatticeBlockHitResult) come with P4.
 */
public final class GBNetwork {
    private GBNetwork() {}

    public record Spec<T extends GBPayload>(CustomPacketPayload.Type<T> payloadType, Class<T> type, Function<FriendlyByteBuf, T> reader) {
        public Identifier id() {
            return payloadType.id();
        }

        public StreamCodec<FriendlyByteBuf, T> codec() {
            return StreamCodec.ofMember((T p, FriendlyByteBuf b) -> p.write(b), reader::apply);
        }
    }

    public static final List<Spec<?>> CLIENTBOUND = List.of(
            new Spec<>(Chunk.ID, Chunk.class, Chunk::read),
            new Spec<>(BlockUpdate.ID, BlockUpdate.class, BlockUpdate::read),
            new Spec<>(SectionUpdate.ID, SectionUpdate.class, SectionUpdate::read),
            new Spec<>(BlockEntityData.ID, BlockEntityData.class, BlockEntityData::read),
            new Spec<>(BlockEvent.ID, BlockEvent.class, BlockEvent::read),
            new Spec<>(LatticePayloads.BlockDestruction.ID, LatticePayloads.BlockDestruction.class, LatticePayloads.BlockDestruction::read),
            new Spec<>(LatticePayloads.LevelEvent.ID, LatticePayloads.LevelEvent.class, LatticePayloads.LevelEvent::read),
            new Spec<>(LatticePayloads.Light.ID, LatticePayloads.Light.class, LatticePayloads.Light::read),
            new Spec<>(Forget.ID, Forget.class, Forget::read),
            new Spec<>(FrameHandshake.Rules.ID, FrameHandshake.Rules.class, FrameHandshake.Rules::read), // R5 frames
            new Spec<>(EffectPayloads.SignEditor.ID, EffectPayloads.SignEditor.class, EffectPayloads.SignEditor::read), // R6 effects (D321)
            new Spec<>(EffectPayloads.Particles.ID, EffectPayloads.Particles.class, EffectPayloads.Particles::read), // R6 effects (D325)
            new Spec<>(EffectPayloads.Sound.ID, EffectPayloads.Sound.class, EffectPayloads.Sound::read), // R13 pitch beyond vanilla's limits (D532)
            new Spec<>(ProjectilePayloads.Scale.ID, ProjectilePayloads.Scale.class, ProjectilePayloads.Scale::read), // R6 projectiles (D345)
            new Spec<>(ProjectilePayloads.Stuck.ID, ProjectilePayloads.Stuck.class, ProjectilePayloads.Stuck::read), // R9 stuck arrows (D406)
            new Spec<>(EntityPayloads.Home.ID, EntityPayloads.Home.class, EntityPayloads.Home::read), // R6 entities (D343)
            new Spec<>(ProjectilePayloads.Effect.ID, ProjectilePayloads.Effect.class, ProjectilePayloads.Effect::read)); // R7 entities (D379)

    public static final List<Spec<?>> SERVERBOUND = List.of(
            new Spec<>(gulliverblocks.hands.LatticeAction.ID, gulliverblocks.hands.LatticeAction.class, gulliverblocks.hands.LatticeAction::read), // P4
            new Spec<>(FrameHandshake.Hello.ID, FrameHandshake.Hello.class, FrameHandshake.Hello::read), // R5 frames
            new Spec<>(WandDial.ID, WandDial.class, WandDial::read)); // the wand's size dial (D303)

    /** Serverbound packets, on the server thread (P4). */
    public static void handleServerbound(GBPayload payload, net.minecraft.server.level.ServerPlayer player) {
        if (payload instanceof gulliverblocks.hands.LatticeAction a) gulliverblocks.hands.LatticeAction.handle(a, player);
        else if (payload instanceof FrameHandshake.Hello h) FrameHandshake.handle(h, player);
        else if (payload instanceof WandDial d) gulliverblocks.hands.Wand.turnDial(player, d.delta());
    }

    /** How the client sends a serverbound packet; each loader's client entrypoint supplies one (R5 frames). */
    public interface ToServer {
        /** Whether the server we are connected to takes this packet. */
        boolean available(CustomPacketPayload.Type<?> type);

        void send(GBPayload payload);
    }

    public static volatile ToServer toServer = new ToServer() {
        @Override
        public boolean available(CustomPacketPayload.Type<?> type) {
            return false;
        }

        @Override
        public void send(GBPayload payload) {
        }
    };

    /** Installed by the client entrypoint; runs on the client thread. */
    private static Consumer<GBPayload> clientHandler = p -> {};

    public static void setClientHandler(Consumer<GBPayload> handler) {
        clientHandler = handler;
    }

    public static void handleClientbound(GBPayload payload) {
        clientHandler.accept(payload);
    }
}
