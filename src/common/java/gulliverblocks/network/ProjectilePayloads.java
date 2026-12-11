package gulliverblocks.network;

import gulliverblocks.GulliverBlocks;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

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
}
