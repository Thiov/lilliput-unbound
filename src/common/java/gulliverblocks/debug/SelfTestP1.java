package gulliverblocks.debug;

import com.mojang.authlib.GameProfile;
import gulliverblocks.lattice.LatticeChunkTracker;
import gulliverblocks.lattice.LatticeLevel;
import gulliverblocks.lattice.LatticeWorld;
import gulliverblocks.network.ChunkCodec;
import gulliverblocks.network.GBNetwork;
import gulliverblocks.network.GBPayload;
import gulliverblocks.network.LatticeKey;
import gulliverblocks.network.LatticePayloads;
import io.netty.buffer.Unpooled;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.protocol.game.ClientboundLevelChunkWithLightPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntityTypes;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static gulliverblocks.debug.SelfTest.check;

/**
 * P1's server half (DESIGN.md 15, 21.5): which lattice chunks a viewer is
 * sent, that they are vanilla's chunk encoding of the lattice chunk, and
 * that block changes, block events and leaving the range reach the viewer.
 * No client is attached (D37): the viewer is a server player outside the
 * player list whose packets are captured.
 */
public final class SelfTestP1 implements SelfTestPart {
    static final int X = SelfTestPart.origin(7), Z = X, Y = 104;
    private final List<GBPayload> captured = new ArrayList<>();
    private ServerPlayer viewer;

    @Override
    public String name() {
        return "P1";
    }

    private static int fine(int world) {
        return world << 3;
    }

    @Override
    public void place(MinecraftServer server, ServerLevel world, LatticeWorld w, int tick) {
        if (tick == 1) {
            SelfTest.forceArea(world, X - 32, Z - 32, X + 31, Z + 31, true);
        } else if (tick == 20) {
            check(w.place(-3, fine(X), fine(Y), fine(Z), Blocks.STONE.defaultBlockState(), true) == null, "P1: place a 1/8 stone");
            check(w.place(-3, fine(X) + 2, fine(Y), fine(Z) + 2, Blocks.CHEST.defaultBlockState(), true) == null, "P1: place a 1/8 chest");
            check(w.place(1, (X >> 1) + 4, Y >> 1, (Z >> 1) + 4, Blocks.STONE.defaultBlockState(), true) == null, "P1: place a 2x stone");
            SelfTest.settle(w);
        } else if (tick == 40) {
            rangeChecks(world, w);
            encodingChecks(world, w, "");
            viewer = new ServerPlayer(server, world, new GameProfile(UUID.nameUUIDFromBytes("gb_p1".getBytes()), "gb_p1_viewer"),
                    ClientInformation.createDefault());
            viewer.setPos(X + 0.5D, Y, Z + 0.5D);
            LatticeChunkTracker.setSink((p, payload) -> {
                if (p == viewer) captured.add(payload);
            });
            LatticeChunkTracker.updateFor(server, viewer);
            LatticeLevel l = w.tileAt(-3, fine(X), fine(Z));
            LatticeLevel big = w.lattice(1);
            check(sentChunk(l, l.toLocalChunkX(fine(X) >> 4), l.toLocalChunkZ(fine(Z) >> 4)),
                    "P1: a viewer next to the 1/8 stone is sent its lattice chunk (" + summary() + ")");
            check(big != null && sentChunk(big, ((X >> 1) + 4) >> 4, ((Z >> 1) + 4) >> 4),
                    "P1: and the 2x stone's lattice chunk (" + summary() + ")");
            captured.clear();
            // A block change and a block event in the 1/8 chunk the viewer sees.
            check(w.place(-3, fine(X), fine(Y) + 1, fine(Z), Blocks.TORCH.defaultBlockState(), false) == null, "P1: place a 1/8 torch on the stone");
            l.blockEvent(l.levelPos(fine(X) + 2, fine(Y), fine(Z) + 2), Blocks.CHEST, 1, 1);
            l.destroyBlockProgress(4711, l.levelPos(fine(X), fine(Y), fine(Z)), 5);
            l.levelEvent(null, net.minecraft.world.level.block.LevelEvent.SOUND_DISPENSER_DISPENSE, l.levelPos(fine(X), fine(Y), fine(Z)), 0);
        } else if (tick == 43) {
            LatticeLevel l = w.tileAt(-3, fine(X), fine(Z));
            BlockPos torch = l.levelPos(fine(X), fine(Y) + 1, fine(Z));
            BlockPos chest = l.levelPos(fine(X) + 2, fine(Y), fine(Z) + 2);
            int torchId = Block.getId(Blocks.TORCH.defaultBlockState());
            boolean update = false, event = false, breaking = false, levelEvent = false;
            BlockPos stone = l.levelPos(fine(X), fine(Y), fine(Z));
            LatticeKey key = new LatticeKey(-3, l.tileX(), l.tileZ());
            for (GBPayload p : captured) {
                if (p instanceof LatticePayloads.BlockUpdate b && b.key().equals(key) && b.pos() == torch.asLong() && b.state() == torchId) update = true;
                if (p instanceof LatticePayloads.SectionUpdate s && s.key().equals(key)) {
                    for (int i = 0; i < s.positions().length; i++) {
                        if (s.positions()[i] == LatticePayloads.SectionUpdate.pack(torch.getX(), torch.getY(), torch.getZ()) && s.states()[i] == torchId)
                            update = true;
                    }
                }
                if (p instanceof LatticePayloads.BlockEvent e && e.key().equals(key) && e.pos() == chest.asLong() && e.b0() == 1) event = true;
                if (p instanceof LatticePayloads.BlockDestruction d && d.key().equals(key) && d.id() == 4711 && d.pos() == stone.asLong()
                        && d.progress() == 5) breaking = true;
                if (p instanceof LatticePayloads.LevelEvent le && le.key().equals(key) && le.pos() == stone.asLong()
                        && le.event() == net.minecraft.world.level.block.LevelEvent.SOUND_DISPENSER_DISPENSE) levelEvent = true;
            }
            check(update, "P1: the viewer gets the 1/8 torch as a lattice block update (" + summary() + ")");
            check(event, "P1: and the 1/8 chest's lid event (" + summary() + ")");
            check(breaking, "P1: and the breaking progress of the 1/8 stone (" + summary() + ")");
            check(levelEvent, "P1: and a level event at the 1/8 stone (" + summary() + ")");
            // Leaving the range forgets everything that was sent.
            int sent = 0;
            for (var e : LatticeChunkTracker.sentTo(viewer).values()) sent += e.size();
            captured.clear();
            viewer.setPos(X + 64 * 16 + 0.5D, Y, Z + 0.5D);
            LatticeChunkTracker.updateFor(server, viewer);
            long forgets = captured.stream().filter(p -> p instanceof LatticePayloads.Forget).count();
            check(sent > 0 && forgets == sent && LatticeChunkTracker.sentTo(viewer).isEmpty(),
                    "P1: walking 64 chunks away forgets all " + sent + " lattice chunks (" + forgets + " forgets)");
            LatticeChunkTracker.forget(viewer);
            LatticeChunkTracker.setSink(null);
            viewer = null;
        } else if (tick == 60) {
            SelfTest.forceArea(world, X - 32, Z - 32, X + 31, Z + 31, false);
        } else if (tick == 150) {
            seamBands(world, w);
        }
    }

    /**
     * Next to the 1/8 tile seam of the base self-test (absolute x 2^24, world
     * x 2,097,152), a viewer is sent both tiles' chunks there, and the band
     * copies are flagged as bands (D63).
     */
    private static void seamBands(ServerLevel world, LatticeWorld w) {
        double x = (1 << 24) >> 3, z = 4097.5D;
        int own = 0, bands = 0, flagged = 0;
        for (Map.Entry<LatticeLevel, LongArrayList> e : LatticeChunkTracker.chunksInRange(world, x, z, 2).entrySet()) {
            LatticeLevel l = e.getKey();
            if (l.lattice() != -3) continue;
            for (long c : e.getValue()) {
                int cx = ChunkPos.getX(c), cz = ChunkPos.getZ(c);
                boolean band = l.isBandChunk(cx, cz);
                if (band) bands++;
                else own++;
                LevelChunk chunk = l.getChunkSource().getChunkNow(cx, cz);
                LatticePayloads.Chunk p = chunk == null ? null : LatticeChunkTracker.chunkPayload(l, chunk, 10);
                if (p != null && p.band() == band) flagged++;
            }
        }
        check(own > 0 && bands > 0 && flagged == own + bands, "P1: at the 1/8 tile seam a viewer gets own chunks and flagged band copies ("
                + own + " own, " + bands + " band, " + flagged + " flagged right)");
    }

    @Override
    public void verify(MinecraftServer server, ServerLevel world, LatticeWorld w, int tick) {
        if (tick == 1) {
            SelfTest.forceArea(world, X - 32, Z - 32, X + 31, Z + 31, true);
        } else if (tick == 40) {
            rangeChecks(world, w);
            encodingChecks(world, w, " after the restart");
        } else if (tick == 60) {
            SelfTest.forceArea(world, X - 32, Z - 32, X + 31, Z + 31, false);
        }
    }

    private boolean sentChunk(LatticeLevel l, int cx, int cz) {
        LatticeKey key = new LatticeKey(l.lattice(), l.tileX(), l.tileZ());
        for (GBPayload p : captured) if (p instanceof LatticePayloads.Chunk c && c.key().equals(key) && c.x() == cx && c.z() == cz) return true;
        return false;
    }

    private String summary() {
        StringBuilder sb = new StringBuilder();
        for (GBPayload p : captured) {
            if (sb.length() > 300) break;
            sb.append(p.type().id().getPath()).append(' ');
        }
        return captured.size() + " packets: " + sb.toString().trim();
    }

    private static void rangeChecks(ServerLevel world, LatticeWorld w) {
        LatticeLevel l = w.tileAt(-3, fine(X), fine(Z));
        LatticeLevel big = w.lattice(1);
        check(l != null && big != null, "P1: the 1/8 tile and the 2x level exist");
        if (l == null || big == null) return;
        long fineChunk = ChunkPos.pack(l.toLocalChunkX(fine(X) >> 4), l.toLocalChunkZ(fine(Z) >> 4));
        long bigChunk = ChunkPos.pack(((X >> 1) + 4) >> 4, ((Z >> 1) + 4) >> 4);
        Map<LatticeLevel, LongArrayList> near = LatticeChunkTracker.chunksInRange(world, X + 0.5D, Z + 0.5D, 2);
        check(near.containsKey(l) && near.get(l).contains(fineChunk), "P1: the 1/8 chunk with data is in range of a viewer beside it");
        check(near.containsKey(big) && near.get(big).contains(bigChunk), "P1: the 2x chunk with data is in range too");
        Map<LatticeLevel, LongArrayList> far = LatticeChunkTracker.chunksInRange(world, X + 64 * 16 + 0.5D, Z + 0.5D, 10);
        check(!(far.containsKey(l) && far.get(l).contains(fineChunk)) && !(far.containsKey(big) && far.get(big).contains(bigChunk)),
                "P1: neither is in range 64 chunks away with view distance 10");
    }

    /** The chunk payload is vanilla's chunk encoding of the lattice chunk: decode it and compare every block. */
    private static void encodingChecks(ServerLevel world, LatticeWorld w, String when) {
        LatticeLevel l = w.tileAt(-3, fine(X), fine(Z));
        if (l == null) return;
        int cx = l.toLocalChunkX(fine(X) >> 4), cz = l.toLocalChunkZ(fine(Z) >> 4);
        LevelChunk chunk = l.getChunkSource().getChunkNow(cx, cz);
        check(chunk != null, "P1: the 1/8 chunk is loaded" + when);
        if (chunk == null) return;
        LatticePayloads.Chunk p = LatticeChunkTracker.chunkPayload(l, chunk, 10);
        check(p != null && p.data().length < ChunkCodec.MAX_PACKED, "P1: the 1/8 chunk encodes" + when + " ("
                + (p == null ? "failed" : p.data().length + " bytes packed") + ")");
        if (p == null) return;
        // Through the payload codec, as the network would carry it.
        FriendlyByteBuf buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), l.registryAccess());
        @SuppressWarnings("unchecked")
        GBNetwork.Spec<LatticePayloads.Chunk> spec = (GBNetwork.Spec<LatticePayloads.Chunk>) GBNetwork.CLIENTBOUND.getFirst();
        spec.codec().encode(buf, p);
        LatticePayloads.Chunk back = spec.codec().decode(buf);
        check(back.equals(p) && buf.readableBytes() == 0, "P1: the chunk payload survives its codec" + when);
        ClientboundLevelChunkWithLightPacket packet = ChunkCodec.decode(back.data(), l.registryAccess());
        //#if MC >= 26.3
        check(packet.x() == cx && packet.z() == cz, "P1: the packet is for the chunk it was made from");
        //#else
        //$$ check(packet.getX() == cx && packet.getZ() == cz, "P1: the packet is for the chunk it was made from");
        //#endif
        FriendlyByteBuf sections = packet.chunkData().getReadBuffer();
        int diffs = 0, blocks = 0;
        for (int si = 0; si < chunk.getSectionsCount(); si++) {
            LevelChunkSection mine = chunk.getSection(si);
            LevelChunkSection read = new LevelChunkSection(l.palettedContainerFactory());
            read.read(sections);
            for (int y = 0; y < 16; y++)
                for (int z = 0; z < 16; z++)
                    for (int x = 0; x < 16; x++) {
                        BlockState a = mine.getBlockState(x, y, z), b = read.getBlockState(x, y, z);
                        if (!a.isAir()) blocks++;
                        if (a != b) diffs++;
                    }
        }
        check(diffs == 0 && blocks >= 2, "P1: every block of the 1/8 chunk decodes to the same state" + when + " (" + blocks
                + " non-air, " + diffs + " different)");
        int[] chests = {0};
        //#if MC >= 26.3
        packet.chunkData().forEachBlockEntityTag(cx, cz, (pos, type, tag) -> {
            if (type == BlockEntityTypes.CHEST) chests[0]++;
        });
        //#else
        //$$ packet.chunkData().getBlockEntitiesTagsConsumer(cx, cz).accept((pos, type, tag) -> {
        //$$     if (type == BlockEntityTypes.CHEST) chests[0]++;
        //$$ });
        //#endif
        check(chests[0] == 1, "P1: the 1/8 chest's block entity is in the chunk packet" + when + " (" + chests[0] + ")");
        check(packet.lightData() != null, "P1: and its light" + when);
    }
}
