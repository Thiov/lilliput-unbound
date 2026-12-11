package gulliverblocks.network;

import io.netty.buffer.Unpooled;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import org.junit.jupiter.api.Test;

import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** DESIGN.md 21.5 "Network": every lattice packet survives encode/decode unchanged. */
class LatticePayloadsTest {
    private static <T extends GBPayload> T roundTrip(GBNetwork.Spec<T> spec, GBPayload p) {
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        spec.codec().encode(buf, spec.type().cast(p));
        T back = spec.codec().decode(buf);
        assertEquals(0, buf.readableBytes(), spec.id() + " left bytes unread");
        return back;
    }

    @SuppressWarnings("unchecked")
    private static <T extends GBPayload> GBNetwork.Spec<T> spec(Class<T> type) {
        for (GBNetwork.Spec<?> s : GBNetwork.CLIENTBOUND) if (s.type() == type) return (GBNetwork.Spec<T>) s;
        throw new AssertionError("no spec for " + type);
    }

    private static final LatticeKey[] KEYS = {
            new LatticeKey(-3, 0, 0), new LatticeKey(-3, -2, 5), new LatticeKey(-1, 1, -1), new LatticeKey(3, 0, 0),
            new LatticeKey(5, 0, 0), new LatticeKey(-5, Integer.MAX_VALUE >> 20, Integer.MIN_VALUE >> 20)};

    @Test
    void everyPacketIsInTheTableOnce() {
        assertEquals(16, GBNetwork.CLIENTBOUND.size()); // + R6 sign editor and lattice particles (D321, D325), projectile scale (D345), entity home (D343), R7 scaled effects (D379), R9 stuck arrows (D406)
        assertEquals(GBNetwork.CLIENTBOUND.size(), GBNetwork.CLIENTBOUND.stream().map(GBNetwork.Spec::id).distinct().count());
    }

    @Test
    void chunkRoundTrip() {
        Random r = new Random(1);
        for (LatticeKey key : KEYS) {
            byte[] data = new byte[r.nextInt(5000)];
            r.nextBytes(data);
            var p = new LatticePayloads.Chunk(key, new LatticePayloads.Shape(-1536, 3072, 3072, 1024), 105, -8_388_609, 8_388_607,
                    r.nextBoolean(), ChunkCodec.deflate(data));
            var back = roundTrip(spec(LatticePayloads.Chunk.class), p);
            assertEquals(p, back);
            assertArrayEquals(data, ChunkCodec.inflate(back.data()));
        }
    }

    @Test
    void stuckArrowsRoundTrip() {
        for (byte[] l : new byte[][]{{}, {-3}, {-3, 0, 2, -5}}) {
            var p = new ProjectilePayloads.Stuck(77, l);
            var back = roundTrip(spec(ProjectilePayloads.Stuck.class), p);
            assertEquals(p.entityId(), back.entityId());
            assertArrayEquals(l, back.lattices());
        }
    }

    @Test
    void projectileScaleRoundTrip() {
        for (int k : new int[]{-5, -3, -1, 1, 3, 5}) {
            var p = new ProjectilePayloads.Scale(1234 + k, new java.util.UUID(k * 31L, -k * 17L), k);
            assertEquals(p, roundTrip(spec(ProjectilePayloads.Scale.class), p));
        }
    }

    @Test
    void blockUpdateRoundTrip() {
        Random r = new Random(2);
        for (LatticeKey key : KEYS) {
            var p = new LatticePayloads.BlockUpdate(key, r.nextLong(), r.nextInt(1 << 20));
            assertEquals(p, roundTrip(spec(LatticePayloads.BlockUpdate.class), p));
        }
    }

    @Test
    void sectionUpdateRoundTrip() {
        Random r = new Random(3);
        for (LatticeKey key : KEYS) {
            int n = 1 + r.nextInt(4096);
            short[] pos = new short[n];
            int[] states = new int[n];
            for (int i = 0; i < n; i++) {
                pos[i] = LatticePayloads.SectionUpdate.pack(r.nextInt(16), r.nextInt(16), r.nextInt(16));
                states[i] = r.nextInt(1 << 24);
            }
            var p = new LatticePayloads.SectionUpdate(key, r.nextLong(), pos, states);
            assertEquals(p, roundTrip(spec(LatticePayloads.SectionUpdate.class), p));
        }
    }

    @Test
    void sectionPackingIsVanillas() {
        // ClientboundSectionBlocksUpdatePacket / SectionPos.sectionRelativePos: x << 8 | z << 4 | y.
        assertEquals((short) 0x0000, LatticePayloads.SectionUpdate.pack(0, 0, 0));
        assertEquals((short) 0x0F00, LatticePayloads.SectionUpdate.pack(15, 0, 0));
        assertEquals((short) 0x00F0, LatticePayloads.SectionUpdate.pack(0, 0, 15));
        assertEquals((short) 0x000F, LatticePayloads.SectionUpdate.pack(0, 15, 0));
        assertEquals((short) 0x0FFF, LatticePayloads.SectionUpdate.pack(-1, -1, -1));
    }

    @Test
    void oversizedSectionUpdateIsRefused() {
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        new LatticeKey(-3, 0, 0).write(buf);
        buf.writeLong(0);
        buf.writeVarInt(4097);
        assertThrows(IllegalArgumentException.class, () -> LatticePayloads.SectionUpdate.read(buf));
    }

    @Test
    void blockEntityDataRoundTrip() {
        CompoundTag tag = new CompoundTag();
        tag.putString("CustomName", "\"a 1/8 chest\"");
        tag.putInt("x", -8_388_608);
        CompoundTag inner = new CompoundTag();
        inner.putByte("Count", (byte) 3);
        tag.put("Item", inner);
        for (LatticeKey key : KEYS) {
            var p = new LatticePayloads.BlockEntityData(key, 123456789L, 17, tag);
            assertEquals(p, roundTrip(spec(LatticePayloads.BlockEntityData.class), p));
        }
        var none = new LatticePayloads.BlockEntityData(KEYS[0], 1L, 2, null);
        assertEquals(none, roundTrip(spec(LatticePayloads.BlockEntityData.class), none));
    }

    @Test
    void blockEventRoundTrip() {
        for (LatticeKey key : KEYS) {
            for (int b = 0; b < 256; b += 51) {
                var p = new LatticePayloads.BlockEvent(key, -987654321L, 42, b, 255 - b);
                assertEquals(p, roundTrip(spec(LatticePayloads.BlockEvent.class), p));
            }
        }
    }

    @Test
    void blockDestructionRoundTrip() {
        for (LatticeKey key : KEYS) {
            for (int progress = -1; progress <= 10; progress++) {
                var p = new LatticePayloads.BlockDestruction(key, 1234, -42L, progress);
                assertEquals(p, roundTrip(spec(LatticePayloads.BlockDestruction.class), p));
            }
        }
    }

    @Test
    void levelEventRoundTrip() {
        for (LatticeKey key : KEYS) {
            var p = new LatticePayloads.LevelEvent(key, 2001, 0x7FFF_FFFF_FFFFL, -1);
            assertEquals(p, roundTrip(spec(LatticePayloads.LevelEvent.class), p));
        }
    }

    @Test
    void lightRoundTrip() {
        Random r = new Random(7);
        for (LatticeKey key : KEYS) {
            byte[] data = new byte[300];
            r.nextBytes(data);
            var p = new LatticePayloads.Light(key, -524_289, 524_288, data);
            assertEquals(p, roundTrip(spec(LatticePayloads.Light.class), p));
        }
    }

    @Test
    void forgetRoundTrip() {
        for (LatticeKey key : KEYS) {
            var p = new LatticePayloads.Forget(key, -524_289, 524_288);
            assertEquals(p, roundTrip(spec(LatticePayloads.Forget.class), p));
        }
    }

    @Test
    void deflateRoundTripAndLimits() {
        byte[] empty = new byte[0];
        assertArrayEquals(empty, ChunkCodec.inflate(ChunkCodec.deflate(empty)));
        byte[] zeros = new byte[1 << 20];
        byte[] packed = ChunkCodec.deflate(zeros);
        assertArrayEquals(zeros, ChunkCodec.inflate(packed));
        // Mostly empty sections compress well below the payload limit.
        assertEquals(true, packed.length < ChunkCodec.MAX_PACKED / 64, "packed " + packed.length);
        assertThrows(IllegalArgumentException.class, () -> ChunkCodec.inflate(new byte[]{1, 2, 3, 4}));
        byte[] truncated = java.util.Arrays.copyOf(packed, packed.length / 2);
        assertThrows(IllegalArgumentException.class, () -> ChunkCodec.inflate(truncated));
    }
}
