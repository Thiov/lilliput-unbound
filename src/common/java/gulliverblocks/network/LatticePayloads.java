package gulliverblocks.network;

import gulliverblocks.GulliverBlocks;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import org.jspecify.annotations.Nullable;

import java.util.Arrays;
import java.util.Objects;

/**
 * The lattice packets of DESIGN.md 15, server to client. Block states, block
 * entity types and blocks travel as their vanilla registry ids, sections and
 * light inside {@link Chunk} as vanilla's own chunk-with-light packet bytes
 * ({@link ChunkCodec}), so the client decodes exactly what vanilla would.
 */
public final class LatticePayloads {
    private LatticePayloads() {}

    /**
     * The vertical layout of a lattice level (LatticeGeometry without k), so
     * the client can build the same level on the first chunk it receives.
     */
    public record Shape(int minY, int height, int logicalHeight, int yOffset) {
        void write(FriendlyByteBuf buf) {
            buf.writeVarInt(minY);
            buf.writeVarInt(height);
            buf.writeVarInt(logicalHeight);
            buf.writeVarInt(yOffset);
        }

        static Shape read(FriendlyByteBuf buf) {
            return new Shape(buf.readVarInt(), buf.readVarInt(), buf.readVarInt(), buf.readVarInt());
        }
    }

    /**
     * One lattice chunk with its block entities and light. {@code radius} is
     * the view radius in lattice chunks the server tracks for this lattice
     * (the client sizes its chunk storage with it); {@code band} marks a seam
     * band chunk (a mirror of the neighbouring tile, kept for culling and
     * smooth lighting across the seam, never drawn).
     */
    public record Chunk(LatticeKey key, Shape shape, int radius, int x, int z, boolean band, byte[] data)
            implements GBPayload {
        public static final CustomPacketPayload.Type<Chunk> ID = new CustomPacketPayload.Type<>(GulliverBlocks.id("lattice_chunk"));

        @Override
        public void write(FriendlyByteBuf buf) {
            key.write(buf);
            shape.write(buf);
            buf.writeVarInt(radius);
            buf.writeInt(x);
            buf.writeInt(z);
            buf.writeBoolean(band);
            buf.writeByteArray(data);
        }

        public static Chunk read(FriendlyByteBuf buf) {
            return new Chunk(LatticeKey.read(buf), Shape.read(buf), buf.readVarInt(), buf.readInt(), buf.readInt(),
                    buf.readBoolean(), buf.readByteArray(ChunkCodec.MAX_PACKED));
        }

        @Override
        public Type<Chunk> type() {
            return ID;
        }

        @Override
        public boolean equals(Object o) {
            return o instanceof Chunk c && key.equals(c.key) && shape.equals(c.shape) && radius == c.radius && x == c.x
                    && z == c.z && band == c.band && Arrays.equals(data, c.data);
        }

        @Override
        public int hashCode() {
            return Objects.hash(key, shape, radius, x, z, band, Arrays.hashCode(data));
        }
    }

    /** One block changed: vanilla's block-update encoding (position, state id). */
    public record BlockUpdate(LatticeKey key, long pos, int state) implements GBPayload {
        public static final CustomPacketPayload.Type<BlockUpdate> ID = new CustomPacketPayload.Type<>(GulliverBlocks.id("lattice_block"));

        @Override
        public void write(FriendlyByteBuf buf) {
            key.write(buf);
            buf.writeLong(pos);
            buf.writeVarInt(state);
        }

        public static BlockUpdate read(FriendlyByteBuf buf) {
            return new BlockUpdate(LatticeKey.read(buf), buf.readLong(), buf.readVarInt());
        }

        @Override
        public Type<BlockUpdate> type() {
            return ID;
        }
    }

    /**
     * Several blocks of one section changed: vanilla's section-blocks encoding
     * (section position, then one var-long per block: state id &lt;&lt; 12 |
     * section-relative x &lt;&lt; 8 | z &lt;&lt; 4 | y).
     */
    public record SectionUpdate(LatticeKey key, long section, short[] positions, int[] states) implements GBPayload {
        public static final CustomPacketPayload.Type<SectionUpdate> ID = new CustomPacketPayload.Type<>(GulliverBlocks.id("lattice_section"));
        /** A section has 4096 blocks; more entries than that is a broken packet. */
        static final int MAX_ENTRIES = 4096;

        public SectionUpdate {
            if (positions.length != states.length) throw new IllegalArgumentException("positions and states differ in length");
        }

        @Override
        public void write(FriendlyByteBuf buf) {
            key.write(buf);
            buf.writeLong(section);
            buf.writeVarInt(positions.length);
            for (int i = 0; i < positions.length; i++) buf.writeVarLong((long) states[i] << 12 | (positions[i] & 0xFFF));
        }

        public static SectionUpdate read(FriendlyByteBuf buf) {
            LatticeKey key = LatticeKey.read(buf);
            long section = buf.readLong();
            int n = buf.readVarInt();
            if (n < 0 || n > MAX_ENTRIES) throw new IllegalArgumentException("Bad lattice section update size " + n);
            short[] positions = new short[n];
            int[] states = new int[n];
            for (int i = 0; i < n; i++) {
                long v = buf.readVarLong();
                positions[i] = (short) (v & 0xFFF);
                states[i] = (int) (v >>> 12);
            }
            return new SectionUpdate(key, section, positions, states);
        }

        /** Vanilla's packing of a section-relative position. */
        public static short pack(int x, int y, int z) {
            return (short) ((x & 15) << 8 | (z & 15) << 4 | (y & 15));
        }

        @Override
        public Type<SectionUpdate> type() {
            return ID;
        }

        @Override
        public boolean equals(Object o) {
            return o instanceof SectionUpdate s && key.equals(s.key) && section == s.section && Arrays.equals(positions, s.positions)
                    && Arrays.equals(states, s.states);
        }

        @Override
        public int hashCode() {
            return Objects.hash(key, section, Arrays.hashCode(positions), Arrays.hashCode(states));
        }
    }

    /** A block entity's update tag (vanilla's block-entity-data packet, by type registry id). */
    public record BlockEntityData(LatticeKey key, long pos, int blockEntityType, @Nullable CompoundTag tag) implements GBPayload {
        public static final CustomPacketPayload.Type<BlockEntityData> ID = new CustomPacketPayload.Type<>(GulliverBlocks.id("lattice_block_entity"));

        @Override
        public void write(FriendlyByteBuf buf) {
            key.write(buf);
            buf.writeLong(pos);
            buf.writeVarInt(blockEntityType);
            buf.writeNbt(tag);
        }

        public static BlockEntityData read(FriendlyByteBuf buf) {
            return new BlockEntityData(LatticeKey.read(buf), buf.readLong(), buf.readVarInt(), buf.readNbt());
        }

        @Override
        public Type<BlockEntityData> type() {
            return ID;
        }
    }

    /** A block event (chest lid, note block, piston): vanilla's block-event encoding. */
    public record BlockEvent(LatticeKey key, long pos, int block, int b0, int b1) implements GBPayload {
        public static final CustomPacketPayload.Type<BlockEvent> ID = new CustomPacketPayload.Type<>(GulliverBlocks.id("lattice_block_event"));

        @Override
        public void write(FriendlyByteBuf buf) {
            key.write(buf);
            buf.writeLong(pos);
            buf.writeVarInt(block);
            buf.writeByte(b0);
            buf.writeByte(b1);
        }

        public static BlockEvent read(FriendlyByteBuf buf) {
            return new BlockEvent(LatticeKey.read(buf), buf.readLong(), buf.readVarInt(), buf.readUnsignedByte(), buf.readUnsignedByte());
        }

        @Override
        public Type<BlockEvent> type() {
            return ID;
        }
    }

    /** Breaking progress of a lattice block (vanilla's block-destruction encoding; progress outside 0..9 clears it). */
    public record BlockDestruction(LatticeKey key, int id, long pos, int progress) implements GBPayload {
        public static final CustomPacketPayload.Type<BlockDestruction> ID = new CustomPacketPayload.Type<>(GulliverBlocks.id("lattice_destruction"));

        @Override
        public void write(FriendlyByteBuf buf) {
            key.write(buf);
            buf.writeVarInt(id);
            buf.writeLong(pos);
            buf.writeByte(progress);
        }

        public static BlockDestruction read(FriendlyByteBuf buf) {
            return new BlockDestruction(LatticeKey.read(buf), buf.readVarInt(), buf.readLong(), buf.readByte());
        }

        @Override
        public Type<BlockDestruction> type() {
            return ID;
        }
    }

    /** A level event (door and dispenser sounds, block-break effects): vanilla's level-event encoding. */
    public record LevelEvent(LatticeKey key, int event, long pos, int data) implements GBPayload {
        public static final CustomPacketPayload.Type<LevelEvent> ID = new CustomPacketPayload.Type<>(GulliverBlocks.id("lattice_level_event"));

        @Override
        public void write(FriendlyByteBuf buf) {
            key.write(buf);
            buf.writeInt(event);
            buf.writeLong(pos);
            buf.writeInt(data);
        }

        public static LevelEvent read(FriendlyByteBuf buf) {
            return new LevelEvent(LatticeKey.read(buf), buf.readInt(), buf.readLong(), buf.readInt());
        }

        @Override
        public Type<LevelEvent> type() {
            return ID;
        }
    }

    /**
     * Light of one lattice chunk column (D163): vanilla's light-update
     * packet data (the changed sections, or all of them), deflated. Sent
     * when the server's light engine has finished a change (the chunk
     * packet carries the light of the moment it was sent) and for the eight
     * chunks around every sent chunk, which have no data of their own but
     * hold the light that crosses the chunk border.
     */
    public record Light(LatticeKey key, int x, int z, byte[] data) implements GBPayload {
        public static final CustomPacketPayload.Type<Light> ID = new CustomPacketPayload.Type<>(GulliverBlocks.id("lattice_light"));

        @Override
        public void write(FriendlyByteBuf buf) {
            key.write(buf);
            buf.writeInt(x);
            buf.writeInt(z);
            buf.writeByteArray(data);
        }

        public static Light read(FriendlyByteBuf buf) {
            return new Light(LatticeKey.read(buf), buf.readInt(), buf.readInt(), buf.readByteArray(ChunkCodec.MAX_PACKED));
        }

        @Override
        public Type<Light> type() {
            return ID;
        }

        @Override
        public boolean equals(Object o) {
            return o instanceof Light l && key.equals(l.key) && x == l.x && z == l.z && Arrays.equals(data, l.data);
        }

        @Override
        public int hashCode() {
            return Objects.hash(key, x, z, Arrays.hashCode(data));
        }
    }

    /** A lattice chunk left the player's range (or lost its data): drop it. */
    public record Forget(LatticeKey key, int x, int z) implements GBPayload {
        public static final CustomPacketPayload.Type<Forget> ID = new CustomPacketPayload.Type<>(GulliverBlocks.id("lattice_forget"));

        @Override
        public void write(FriendlyByteBuf buf) {
            key.write(buf);
            buf.writeInt(x);
            buf.writeInt(z);
        }

        public static Forget read(FriendlyByteBuf buf) {
            return new Forget(LatticeKey.read(buf), buf.readInt(), buf.readInt());
        }

        @Override
        public Type<Forget> type() {
            return ID;
        }
    }
}
