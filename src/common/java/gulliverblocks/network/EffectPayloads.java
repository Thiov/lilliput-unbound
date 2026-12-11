package gulliverblocks.network;

import gulliverblocks.GulliverBlocks;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.game.ClientboundLevelParticlesPacket;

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
}
