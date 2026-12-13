package gulliverblocks.network;

import gulliverblocks.GulliverBlocks;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.game.ClientboundLevelParticlesPacket;
import net.minecraft.network.protocol.game.ClientboundSoundEntityPacket;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import org.jspecify.annotations.Nullable;

/**
 * Round 6 sounds, effects and menus (D320-D329), server to client: the sign editor of a lattice sign and the
 * particles a lattice level sends.
 */
public final class EffectPayloads {
    private EffectPayloads() {}

    /**
     * Open the sign editor on a sign of a client lattice level (D321): vanilla's open-sign-editor packet names a
     * position of the client's world, where a lattice sign is not.
     */
    public record SignEditor(LatticeKey key, long pos, boolean front) implements GBPayload {
        public static final CustomPacketPayload.Type<SignEditor> ID = new CustomPacketPayload.Type<>(GulliverBlocks.id("lattice_sign_editor"));

        @Override
        public void write(FriendlyByteBuf buf) {
            key.write(buf);
            buf.writeLong(pos);
            buf.writeBoolean(front);
        }

        public static SignEditor read(FriendlyByteBuf buf) {
            return new SignEditor(LatticeKey.read(buf), buf.readLong(), buf.readBoolean());
        }

        @Override
        public Type<SignEditor> type() {
            return ID;
        }
    }

    /**
     * Particles a lattice level sent (D325): vanilla's particle packet, already at the world position with spread
     * and speed in world units, drawn at the size of lattice {@code lattice} (6.7).
     */
    public record Particles(int lattice, ClientboundLevelParticlesPacket packet) implements GBPayload {
        public static final CustomPacketPayload.Type<Particles> ID = new CustomPacketPayload.Type<>(GulliverBlocks.id("lattice_particles"));

        @Override
        public void write(FriendlyByteBuf buf) {
            buf.writeByte(lattice);
            ClientboundLevelParticlesPacket.STREAM_CODEC.encode((RegistryFriendlyByteBuf) buf, packet);
        }

        public static Particles read(FriendlyByteBuf buf) {
            int k = buf.readByte();
            return new Particles(k, ClientboundLevelParticlesPacket.STREAM_CODEC.decode((RegistryFriendlyByteBuf) buf));
        }

        @Override
        public Type<Particles> type() {
            return ID;
        }
    }

    /**
     * A lattice's sound whose pitch for this listener lies beyond vanilla's limits (half to double): vanilla's own
     * packet, at a fixed place or following an entity, which the client plays at its real pitch (D398, D532).
     */
    public record Sound(@Nullable ClientboundSoundPacket at, @Nullable ClientboundSoundEntityPacket follow) implements GBPayload {
        public static final CustomPacketPayload.Type<Sound> ID = new CustomPacketPayload.Type<>(GulliverBlocks.id("lattice_sound"));

        @Override
        public void write(FriendlyByteBuf buf) {
            buf.writeBoolean(at != null);
            if (at != null) {
                ClientboundSoundPacket.STREAM_CODEC.encode((RegistryFriendlyByteBuf) buf, at);
            } else {
                ClientboundSoundEntityPacket.STREAM_CODEC.encode((RegistryFriendlyByteBuf) buf, follow);
            }
        }

        public static Sound read(FriendlyByteBuf buf) {
            if (buf.readBoolean()) {
                ClientboundSoundPacket at = ClientboundSoundPacket.STREAM_CODEC.decode((RegistryFriendlyByteBuf) buf);
                return new Sound(at, null);
            }
            ClientboundSoundEntityPacket follow = ClientboundSoundEntityPacket.STREAM_CODEC.decode((RegistryFriendlyByteBuf) buf);
            return new Sound(null, follow);
        }

        @Override
        public Type<Sound> type() {
            return ID;
        }
    }
}
