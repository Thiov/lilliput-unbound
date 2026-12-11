package gulliverblocks.network;

import gulliverblocks.GulliverBlocks;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.game.ClientboundExplodePacket;
import net.minecraft.network.protocol.game.ClientboundLevelEventPacket;
import org.jspecify.annotations.Nullable;

import java.util.UUID;

/** Round 6 projectiles (D345-D349), server to client. */
public final class ProjectilePayloads {
    private ProjectilePayloads() {}

    /**
     * The lattice a projectile is matter of (its home, D345), sent right after the entity to every player that
     * starts tracking it: entity tags aren't synced, and the client draws the projectile, its trail and its impact
     * at that size (D345). The UUID guards against a reused entity id.
     */
    public record Scale(int entityId, UUID uuid, int lattice) implements GBPayload {
        public static final CustomPacketPayload.Type<Scale> ID = new CustomPacketPayload.Type<>(GulliverBlocks.id("projectile_scale"));

        @Override
        public void write(FriendlyByteBuf buf) {
            buf.writeVarInt(entityId);
            buf.writeUUID(uuid);
            buf.writeByte(lattice);
        }

        public static Scale read(FriendlyByteBuf buf) {
            return new Scale(buf.readVarInt(), buf.readUUID(), buf.readByte());
        }

        @Override
        public Type<Scale> type() {
            return ID;
        }
    }

    /**
     * The lattices of the arrows stuck in a body, in the order they stuck (play-test 7, D406): vanilla syncs only
     * their count. Empty: none of them is scaled any more.
     */
    public record Stuck(int entityId, byte[] lattices) implements GBPayload {
        public static final CustomPacketPayload.Type<Stuck> ID = new CustomPacketPayload.Type<>(GulliverBlocks.id("stuck_arrows"));

        @Override
        public void write(FriendlyByteBuf buf) {
            buf.writeVarInt(entityId);
            buf.writeByteArray(lattices);
        }

        public static Stuck read(FriendlyByteBuf buf) {
            return new Stuck(buf.readVarInt(), buf.readByteArray(64));
        }

        @Override
        public Type<Stuck> type() {
            return ID;
        }
    }

    /**
     * An effect of a scaled source, drawn at its size (round 7, D379): vanilla's explosion packet of a scaled explosion,
     * or vanilla's level event of a scaled potion's splash with the exact position the event belongs to (a level event
     * names a world block). Exactly one of the two packets is set.
     */
    public record Effect(int lattice, double x, double y, double z, @Nullable ClientboundExplodePacket explosion,
                         @Nullable ClientboundLevelEventPacket event) implements GBPayload {
        public static final CustomPacketPayload.Type<Effect> ID = new CustomPacketPayload.Type<>(GulliverBlocks.id("scaled_effect"));

        @Override
        public void write(FriendlyByteBuf buf) {
            buf.writeByte(lattice);
            buf.writeDouble(x);
            buf.writeDouble(y);
            buf.writeDouble(z);
            buf.writeBoolean(explosion != null);
            if (explosion != null) ClientboundExplodePacket.STREAM_CODEC.encode((RegistryFriendlyByteBuf) buf, explosion);
            else ClientboundLevelEventPacket.STREAM_CODEC.encode(buf, event);
        }

        public static Effect read(FriendlyByteBuf buf) {
            int k = buf.readByte();
            double x = buf.readDouble(), y = buf.readDouble(), z = buf.readDouble();
            if (buf.readBoolean()) return new Effect(k, x, y, z, ClientboundExplodePacket.STREAM_CODEC.decode((RegistryFriendlyByteBuf) buf), null);
            return new Effect(k, x, y, z, null, ClientboundLevelEventPacket.STREAM_CODEC.decode(buf));
        }

        @Override
        public Type<Effect> type() {
            return ID;
        }
    }
}
