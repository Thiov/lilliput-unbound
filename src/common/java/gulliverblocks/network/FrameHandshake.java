package gulliverblocks.network;

import gulliverblocks.GulliverBlocks;
import gulliverblocks.lattice.LatticeWorld;
import gulliverblocks.platform.Services;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;

import java.util.Collections;
import java.util.Set;
import java.util.WeakHashMap;

/**
 * Who predicts Scale Frames (R5 frames, D252). A player's own movement is
 * computed by its client and checked by the server, so a player may only be
 * framed when both sides frame it by the same rules.
 *
 * The client says {@link Hello} once per connection, with the version of
 * its frame prediction; the server answers {@link Rules} with its own
 * version and the lattices it has enabled. A side frames players only when
 * the other side's version is its own: the server from the moment it reads
 * a matching Hello, the client from the moment it reads matching Rules. A
 * client without the mod's prediction (an older build, a build without the
 * channel) never says Hello and its player stays unframed on both sides,
 * moving by Gulliver's own rules as before (D240).
 */
public final class FrameHandshake {
    /** Version of the frame rules both sides must share: selection, regions, the client view. */
    public static final int VERSION = 1;

    private FrameHandshake() {}

    public record Hello(int version) implements GBPayload {
        public static final CustomPacketPayload.Type<Hello> ID = new CustomPacketPayload.Type<>(GulliverBlocks.id("frame_hello"));

        @Override
        public void write(FriendlyByteBuf buf) {
            buf.writeVarInt(version);
        }

        public static Hello read(FriendlyByteBuf buf) {
            return new Hello(buf.readVarInt());
        }

        @Override
        public Type<Hello> type() {
            return ID;
        }
    }

    public record Rules(int version, int minLattice, int maxLattice) implements GBPayload {
        public static final CustomPacketPayload.Type<Rules> ID = new CustomPacketPayload.Type<>(GulliverBlocks.id("frame_rules"));

        @Override
        public void write(FriendlyByteBuf buf) {
            buf.writeVarInt(version);
            buf.writeByte(minLattice);
            buf.writeByte(maxLattice);
        }

        public static Rules read(FriendlyByteBuf buf) {
            return new Rules(buf.readVarInt(), buf.readByte(), buf.readByte());
        }

        @Override
        public Type<Rules> type() {
            return ID;
        }
    }

    /** The connections (ServerGamePacketListenerImpl) whose client predicts frames; server thread only. */
    private static final Set<Object> PREDICTING = Collections.newSetFromMap(new WeakHashMap<>());

    /** Server thread: the client's Hello. */
    static void handle(Hello hello, ServerPlayer player) {
        if (player.connection == null) return;
        // Players keep Gulliver's own movement unless the server frames them (config framePlayers, D270): no Rules, so
        // the client never predicts, and the server never frames a player it doesn't count as predicting.
        if (!gulliverblocks.GBConfig.INSTANCE.framePlayers) {
            PREDICTING.remove(player.connection);
            return;
        }
        if (hello.version() == VERSION) PREDICTING.add(player.connection);
        else PREDICTING.remove(player.connection);
        LatticeWorld w = LatticeWorld.of(player.level());
        Services.platform().sendToPlayer(player, new Rules(VERSION, w.minLattice(), w.maxLattice()));
    }

    /** Whether this server player's client predicts frames by this server's rules. */
    public static boolean predicts(Entity e) {
        return !PREDICTING.isEmpty() && e instanceof ServerPlayer p && p.connection != null && PREDICTING.contains(p.connection);
    }

    /** Self-tests: a connection that counts as predicting (or not) without the packets. */
    public static void setPredicting(ServerPlayer player, boolean predicting) {
        if (player.connection == null) return;
        if (predicting) PREDICTING.add(player.connection);
        else PREDICTING.remove(player.connection);
    }

    public static void init() {
        gulliverblocks.frame.ScaleFrame.playerPredicts = FrameHandshake::predicts;
    }
}
