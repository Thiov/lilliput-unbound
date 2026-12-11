package gulliverblocks.network;

import gulliverblocks.GulliverBlocks;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Round 6 entity items (D340-D344), server to client. */
public final class EntityPayloads {
    private EntityPayloads() {}

    /**
     * The home lattice of a scaled thing (a boat, a cart, a crystal, a frame, a painting, a knot; D343), sent with the
     * entity's pairing packets right after it is added: the client sizes, boxes and draws it at that lattice.
     */
    public record Home(int entity, int lattice) implements GBPayload {
        public static final CustomPacketPayload.Type<Home> ID = new CustomPacketPayload.Type<>(GulliverBlocks.id("entity_home"));

        @Override
        public void write(FriendlyByteBuf buf) {
            buf.writeVarInt(entity);
            buf.writeByte(lattice);
        }

        public static Home read(FriendlyByteBuf buf) {
            return new Home(buf.readVarInt(), buf.readByte());
        }

        @Override
        public Type<Home> type() {
            return ID;
        }
    }
}
