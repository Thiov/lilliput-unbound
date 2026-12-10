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
 *
 * Rules also says how the server frames players (R5 fluid frames, D277):
 * {@link #MODE_FULL}, the whole movement in the frame (config framePlayers),
 * or {@link #MODE_FLUID}, Gulliver's own movement in the world with only
 * the fluid update framed (the default, D270 and D274). Either way a side
 * does it only when the other side does.
 */
public final class FrameHandshake {
    /** Version of the frame rules both sides must share: selection, regions, the client view. */
    public static final int VERSION = 2;
    /** Players move in their Scale Frame (config framePlayers). */
    public static final int MODE_FULL = 1;
    /** Players keep their own movement; small ones read fluids in their Scale Frame (R5 fluid frames, D274). */
    public static final int MODE_FLUID = 2;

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

    public record Rules(int version, int minLattice, int maxLattice, int mode) implements GBPayload {
        public static final CustomPacketPayload.Type<Rules> ID = new CustomPacketPayload.Type<>(GulliverBlocks.id("frame_rules"));

        @Override
        public void write(FriendlyByteBuf buf) {
            buf.writeVarInt(version);
            buf.writeByte(minLattice);
            buf.writeByte(maxLattice);
            buf.writeByte(mode);
        }

        public static Rules read(FriendlyByteBuf buf) {
            int version = buf.readVarInt(), min = buf.readByte(), max = buf.readByte();
            // version 1 had no mode (and is never acted on: the versions differ)
            return new Rules(version, min, max, buf.isReadable() ? buf.readByte() : MODE_FULL);
        }

        @Override
        public Type<Rules> type() {
            return ID;
        }
    }

    /** The connections (ServerGamePacketListenerImpl) whose client predicts frames; server thread only. */
    private static final Set<Object> PREDICTING = Collections.newSetFromMap(new WeakHashMap<>());
    /** The connections whose client frames its player's fluid update like this server (D274); server thread only. */
    private static final Set<Object> FLUID = Collections.newSetFromMap(new WeakHashMap<>());

    /** Server thread: the client's Hello. */
    static void handle(Hello hello, ServerPlayer player) {
        if (player.connection == null) return;
        PREDICTING.remove(player.connection);
        FLUID.remove(player.connection);
        // A client with other rules gets no answer (an older one couldn't read it) and stays unframed on both sides.
        if (hello.version() != VERSION) return;
        // Players keep Gulliver's own movement unless the server frames them (config framePlayers, D270); then only
        // the fluid update of a small player runs in its frame (D274). The client does what Rules says.
        boolean full = gulliverblocks.GBConfig.INSTANCE.framePlayers;
        (full ? PREDICTING : FLUID).add(player.connection);
        LatticeWorld w = LatticeWorld.of(player.level());
        Services.platform().sendToPlayer(player, new Rules(VERSION, w.minLattice(), w.maxLattice(), full ? MODE_FULL : MODE_FLUID));
    }

    /** Whether this server player's fluid update is framed (its client does the same). */
    public static boolean fluidOnly(Entity e) {
        return !FLUID.isEmpty() && e instanceof ServerPlayer p && p.connection != null && FLUID.contains(p.connection);
    }

    /** Whether this server player's client predicts frames by this server's rules. */
    public static boolean predicts(Entity e) {
        return !PREDICTING.isEmpty() && e instanceof ServerPlayer p && p.connection != null && PREDICTING.contains(p.connection);
    }

    /** Self-tests: a connection that counts as predicting (or not) without the packets. */
    public static void setPredicting(ServerPlayer player, boolean predicting) {
        if (player.connection == null) return;
        FLUID.remove(player.connection);
        if (predicting) PREDICTING.add(player.connection);
        else PREDICTING.remove(player.connection);
    }

    public static void init() {
        gulliverblocks.frame.ScaleFrame.playerPredicts = FrameHandshake::predicts;
        gulliverblocks.frame.ScaleFrame.fluidOnly = FrameHandshake::fluidOnly;
    }
}
