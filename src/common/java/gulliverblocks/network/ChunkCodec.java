package gulliverblocks.network;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.protocol.game.ClientboundLevelChunkWithLightPacket;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.lighting.LevelLightEngine;

import java.io.ByteArrayOutputStream;
import java.util.zip.DataFormatException;
import java.util.zip.Deflater;
import java.util.zip.Inflater;

/**
 * A lattice chunk's payload: vanilla's chunk-with-light packet for the
 * lattice level's chunk (sections with their palettes, heightmaps, block
 * entities, sky and block light), deflated. Deflating keeps a tall lattice
 * chunk (192 sections at 1/8) far below the 1 MiB custom payload limit.
 */
public final class ChunkCodec {
    /** Largest packed payload accepted. */
    public static final int MAX_PACKED = 1 << 20;
    /** Largest unpacked chunk accepted (a full 1/8 chunk column with all light is about 1 MB). */
    static final int MAX_UNPACKED = 16 << 20;

    private ChunkCodec() {}

    public static byte[] encode(LevelChunk chunk, LevelLightEngine light, RegistryAccess registries) {
        ByteBuf raw = Unpooled.buffer();
        try {
            ClientboundLevelChunkWithLightPacket.STREAM_CODEC.encode(new RegistryFriendlyByteBuf(raw, registries),
                    new ClientboundLevelChunkWithLightPacket(chunk, light, null, null));
            byte[] bytes = new byte[raw.readableBytes()];
            raw.readBytes(bytes);
            return deflate(bytes);
        } finally {
            raw.release();
        }
    }

    public static ClientboundLevelChunkWithLightPacket decode(byte[] packed, RegistryAccess registries) {
        ByteBuf raw = Unpooled.wrappedBuffer(inflate(packed));
        try {
            return ClientboundLevelChunkWithLightPacket.STREAM_CODEC.decode(new RegistryFriendlyByteBuf(raw, registries));
        } finally {
            raw.release();
        }
    }

    /** Light of one chunk column: vanilla's light-update packet (null filters: every section), deflated. */
    public static byte[] encodeLight(net.minecraft.world.level.ChunkPos pos, LevelLightEngine light, java.util.@org.jspecify.annotations.Nullable BitSet sky,
                                     java.util.@org.jspecify.annotations.Nullable BitSet block) {
        ByteBuf raw = Unpooled.buffer();
        try {
            net.minecraft.network.protocol.game.ClientboundLightUpdatePacket.STREAM_CODEC.encode(new net.minecraft.network.FriendlyByteBuf(raw),
                    new net.minecraft.network.protocol.game.ClientboundLightUpdatePacket(pos, light, sky, block));
            byte[] bytes = new byte[raw.readableBytes()];
            raw.readBytes(bytes);
            return deflate(bytes);
        } finally {
            raw.release();
        }
    }

    public static net.minecraft.network.protocol.game.ClientboundLightUpdatePacket decodeLight(byte[] packed) {
        ByteBuf raw = Unpooled.wrappedBuffer(inflate(packed));
        try {
            return net.minecraft.network.protocol.game.ClientboundLightUpdatePacket.STREAM_CODEC.decode(new net.minecraft.network.FriendlyByteBuf(raw));
        } finally {
            raw.release();
        }
    }

    public static byte[] deflate(byte[] bytes) {
        Deflater d = new Deflater(Deflater.BEST_SPEED);
        try {
            d.setInput(bytes);
            d.finish();
            ByteArrayOutputStream out = new ByteArrayOutputStream(Math.max(64, bytes.length / 4));
            byte[] buf = new byte[8192];
            while (!d.finished()) out.write(buf, 0, d.deflate(buf));
            return out.toByteArray();
        } finally {
            d.end();
        }
    }

    public static byte[] inflate(byte[] packed) {
        Inflater i = new Inflater();
        try {
            i.setInput(packed);
            ByteArrayOutputStream out = new ByteArrayOutputStream(Math.max(64, packed.length * 4));
            byte[] buf = new byte[8192];
            while (!i.finished()) {
                int n = i.inflate(buf);
                if (n == 0 && !i.finished() && (i.needsInput() || i.needsDictionary()))
                    throw new IllegalArgumentException("Truncated lattice chunk");
                out.write(buf, 0, n);
                if (out.size() > MAX_UNPACKED) throw new IllegalArgumentException("Lattice chunk too large");
            }
            return out.toByteArray();
        } catch (DataFormatException e) {
            throw new IllegalArgumentException("Broken lattice chunk", e);
        } finally {
            i.end();
        }
    }
}
