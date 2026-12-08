package gulliverblocks.debug;

import com.mojang.authlib.GameProfile;
import gulliverblocks.GBConfig;
import gulliverblocks.compat.LevelLists;
import gulliverblocks.hands.HandEvents;
import gulliverblocks.hands.Hands;
import gulliverblocks.hands.LatticeBlockHitResult;
import gulliverblocks.lattice.LatticeChunkTracker;
import gulliverblocks.lattice.LatticeLevel;
import gulliverblocks.lattice.LatticeWorld;
import gulliverblocks.lattice.octree.LatticeOctree.Cell;
import gulliverblocks.lattice.octree.CellStore.Box;
import gulliverblocks.lattice.octree.LatticeOctree;
import gulliverblocks.network.GBPayload;
import gulliverblocks.network.LatticePayloads;
import gulliverblocks.platform.Services;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.BiConsumer;

import static gulliverblocks.debug.SelfTest.check;

/**
 * Round 4 compat (docs/status/R4-compat.md): the config options of
 * DESIGN.md 19 that the server enforces (split cells per chunk, the
 * per-player bandwidth cap) and the level allow/deny list of 17.
 */
public final class SelfTestCompat implements SelfTestPart {
    static final int X = SelfTestPart.origin(12), Z = X, Y = 104;
    private static final BlockState STONE = Blocks.STONE.defaultBlockState();

    @Override
    public String name() {
        return "R4 compat";
    }

    /** Stands in for another mod's code: its calls of getAllLevels are judged by the lists. */
    static final class Probe {
        static int[] levels(MinecraftServer server) {
            int[] n = new int[2];
            for (ServerLevel l : server.getAllLevels()) n[l instanceof LatticeLevel ? 1 : 0]++;
            return n;
        }
    }

    private static int[] ownView(MinecraftServer server) {
        int[] n = new int[2];
        for (ServerLevel l : server.getAllLevels()) n[l instanceof LatticeLevel ? 1 : 0]++;
        return n;
    }

    /** Places a 1/2 stone in the lower corner of a world cell. */
    private static String half(LatticeWorld w, int x, int y, int z) {
        return w.place(-1, x << 1, y << 1, z << 1, STONE, true);
    }

    @Override
    public void place(MinecraftServer server, ServerLevel world, LatticeWorld w, int tick) {
        if (tick == 1) {
            SelfTest.forceArea(world, X - 16, Z - 16, X + 47, Z + 47, true);
        } else if (tick == 20) {
            splitCap(world, w);
            levelLists(server);
            // Three 1/8 stones in three lattice chunks, 4 world blocks apart, for the bandwidth check.
            for (int i = 0; i < 3; i++) {
                check(w.place(-3, (X + 24 + 4 * i) << 3, Y << 3, (Z + 24) << 3, STONE, true) == null, "R4 compat: place 1/8 stone " + i);
            }
            SelfTest.settle(w);
        } else if (tick == 40) {
            bandwidth(server, world, w);
        } else if (tick == 60) {
            // Only in a run with Open Parties and Claims on the classpath (-Pcompat=opac).
            if (Services.platform().isModLoaded("openpartiesandclaims")) claims(server, world, w);
        } else if (tick == 430) {
            SelfTest.forceArea(world, X - 16, Z - 16, X + 47, Z + 47, false);
        }
    }

    private static void splitCap(ServerLevel world, LatticeWorld w) {
        int saved = GBConfig.INSTANCE.maxSplitCellsPerChunk;
        int cx = X >> 4, cz = Z >> 4;
        int base = w.splitCells(cx, cz);
        try {
            GBConfig.INSTANCE.maxSplitCellsPerChunk = base + 3;
            boolean placed = true;
            for (int i = 0; i < 3; i++) placed &= half(w, X + 1 + 2 * i, Y, Z + 1) == null;
            check(placed && w.splitCells(cx, cz) == base + 3,
                    "R4 compat: three 1/2 stones split three world cells of the chunk (" + w.splitCells(cx, cz) + " split, cap " + (base + 3) + ")");
            String refused = half(w, X + 7, Y, Z + 1);
            check(LatticeOctree.SPLIT_CAP.equals(refused) && world.getBlockState(new BlockPos(X + 7, Y, Z + 1)).isAir()
                            && w.splitCells(cx, cz) == base + 3,
                    "R4 compat: at maxSplitCellsPerChunk a fourth world cell isn't split (" + refused + ")");
            check(w.place(-1, ((X + 1) << 1) + 1, Y << 1, (Z + 1) << 1, STONE, true) == null && w.splitCells(cx, cz) == base + 3,
                    "R4 compat: a cell that is split already still takes blocks");
            check(half(w, X + 17, Y, Z + 1) == null, "R4 compat: the cap is per chunk: the next chunk still takes a 1/2 stone");
            // Vanilla logic writing into the 1/2 level (a fluid flowing out, a piston) can't split a fourth cell either.
            LatticeLevel l = w.tileAt(-1, (X + 1) << 1, (Z + 1) << 1);
            BlockPos fine = l.levelPos((X + 9) << 1, Y << 1, (Z + 1) << 1);
            boolean wrote = l.setBlock(fine, STONE, 3);
            check(!wrote && world.getBlockState(new BlockPos(X + 9, Y, Z + 1)).isAir() && w.splitCells(cx, cz) == base + 3,
                    "R4 compat: a vanilla write into the 1/2 level doesn't split a fourth cell at the cap");
            // The 1.x migration places without the cap: content that exists is never dropped.
            check(w.placeQuiet(-1, (X + 11) << 1, Y << 1, (Z + 1) << 1, STONE, true) == null && w.splitCells(cx, cz) == base + 4,
                    "R4 compat: the 1.x migration's placing isn't capped");
            check(w.remove(-1, (X + 11) << 1, Y << 1, (Z + 1) << 1) == null && w.remove(-1, (X + 5) << 1, Y << 1, (Z + 1) << 1) == null
                            && w.splitCells(cx, cz) == base + 2,
                    "R4 compat: removed pieces join their cells back and free the budget (" + w.splitCells(cx, cz) + " split)");
            check(half(w, X + 7, Y, Z + 1) == null && w.splitCells(cx, cz) == base + 3, "R4 compat: then the refused cell splits");
            GBConfig.INSTANCE.maxSplitCellsPerChunk = saved;
            boolean vanilla = l.setBlock(fine, STONE, 3);
            check(vanilla && w.splitCells(cx, cz) == base + 4, "R4 compat: with the default cap the vanilla write splits its cell");
        } finally {
            GBConfig.INSTANCE.maxSplitCellsPerChunk = saved;
        }
        SelfTest.noViolations(w, new Box(X - 2, Y - 2, Z - 2, X + 20, Y + 3, Z + 4), "R4 compat: the octree is valid after the cap checks");
    }

    private static void levelLists(MinecraftServer server) {
        GBConfig c = GBConfig.INSTANCE;
        List<String> deny = c.latticeLevelsDeny, allow = c.latticeLevelsAllow;
        try {
            int[] all = ownView(server);
            check(all[0] >= 1 && all[1] >= 1, "R4 compat: the server's level list holds lattice levels (" + all[0] + " dimensions, " + all[1] + " lattice levels)");
            LevelLists.setProbe(Probe.class);
            int[] before = Probe.levels(server);
            check(before[1] == all[1], "R4 compat: code that isn't on the deny list sees them all");
            c.latticeLevelsDeny = new ArrayList<>(List.of(Probe.class.getName()));
            LevelLists.reload();
            int[] denied = Probe.levels(server);
            int[] own = ownView(server);
            check(denied[1] == 0 && denied[0] == all[0], "R4 compat: code on latticeLevelsDeny gets the dimensions without lattice levels ("
                    + denied[0] + " + " + denied[1] + ")");
            check(own[1] == all[1], "R4 compat: the game and this mod still see every level");
            c.latticeLevelsAllow = new ArrayList<>(List.of("gulliverblocks.debug."));
            LevelLists.reload();
            check(Probe.levels(server)[1] == all[1], "R4 compat: latticeLevelsAllow takes an entry out again");
        } finally {
            c.latticeLevelsDeny = deny;
            c.latticeLevelsAllow = allow;
            LevelLists.setProbe(null);
            LevelLists.reload();
        }
    }

    /**
     * Claims (DESIGN.md 17) against the real Open Parties and Claims: a chunk is claimed for one player through
     * the mod's API (by reflection: no compile dependency), then another player breaks 1/2 stones inside and
     * outside it through {@link Hands#breakBlock}, which fires the loader's break event at the world block.
     */
    private static void claims(MinecraftServer server, ServerLevel world, LatticeWorld w) {
        try {
            Class<?> apiClass = Class.forName("xaero.pac.common.server.api.OpenPACServerAPI");
            Object api = apiClass.getMethod("get", MinecraftServer.class).invoke(null, server);
            Object claims = apiClass.getMethod("getServerClaimsManager").invoke(api);
            Class<?> manager = Class.forName("xaero.pac.common.server.claims.api.IServerClaimsManagerAPI");
            UUID owner = UUID.nameUUIDFromBytes("gb_r4x_owner".getBytes());
            Identifier dimension = world.dimension().identifier();
            int cx = (X + 32) >> 4, cz = (Z + 32) >> 4;
            Object claim = manager.getMethod("claim", Identifier.class, UUID.class, int.class, int.class, int.class, boolean.class)
                    .invoke(claims, dimension, owner, 0, cx, cz, false);
            Object read = manager.getMethod("get", Identifier.class, int.class, int.class).invoke(claims, dimension, cx, cz);
            check(claim != null && read != null, "R4 compat (OPAC): chunk " + cx + "," + cz + " is claimed for another player (" + read + ")");
            Object free = manager.getMethod("get", Identifier.class, int.class, int.class).invoke(claims, dimension, (X - 16) >> 4, (Z - 16) >> 4);
            check(free == null, "R4 compat (OPAC): the chunk beside the test area is unclaimed");

            Cell inside = new Cell(-1, (X + 34) << 1, Y << 1, (Z + 34) << 1), outside = new Cell(-1, (X - 8) << 1, Y << 1, (Z - 8) << 1);
            check(w.place(-1, inside.x(), inside.y(), inside.z(), STONE, true) == null
                    && w.place(-1, outside.x(), outside.y(), outside.z(), STONE, true) == null, "R4 compat (OPAC): two 1/2 stones placed");
            ServerPlayer stranger = new ServerPlayer(server, world, new GameProfile(UUID.nameUUIDFromBytes("gb_r4x_stranger".getBytes()), "gb_r4x_stranger"),
                    ClientInformation.createDefault()) {
                @Override
                public void sendSystemMessage(net.minecraft.network.chat.Component message, boolean overlay) {
                }
            };
            stranger.setPos(X + 34.25D, Y + 1, Z + 34.25D);
            boolean brokeInside = Hands.breakBlock(stranger, new LatticeBlockHitResult(new Vec3(X + 34.25D, Y + 0.5D, Z + 34.25D), Direction.UP, inside, false));
            boolean stillThere = w.at(inside).state().is(Blocks.STONE);
            check(!brokeInside && stillThere, "R4 compat (OPAC): a stranger can't break a 1/2 stone inside the claim (broke " + brokeInside
                    + ", still there " + stillThere + ")");
            stranger.setPos(X - 7.75D, Y + 1, Z - 7.75D);
            boolean brokeOutside = Hands.breakBlock(stranger, new LatticeBlockHitResult(new Vec3(X - 7.75D, Y + 0.5D, Z - 7.75D), Direction.UP, outside, false));
            check(brokeOutside && !w.at(outside).state().is(Blocks.STONE), "R4 compat (OPAC): outside the claim the same player breaks one (broke "
                    + brokeOutside + ")");
            boolean attack = HandEvents.get().allowAttack(stranger, world, new BlockPos(X + 34, Y, Z + 34), Direction.UP);
            var use = HandEvents.get().beforeUse(stranger, world, net.minecraft.world.InteractionHand.MAIN_HAND,
                    new net.minecraft.world.phys.BlockHitResult(new Vec3(X + 34.25D, Y + 0.5D, Z + 34.25D), Direction.UP, new BlockPos(X + 34, Y, Z + 34), false));
            check(use.cancelled() != null || !use.block(), "R4 compat (OPAC): the use event at the claimed world block is refused (attack allowed: "
                    + attack + ", use " + use + ")");
            var useFree = HandEvents.get().beforeUse(stranger, world, net.minecraft.world.InteractionHand.MAIN_HAND,
                    new net.minecraft.world.phys.BlockHitResult(new Vec3(X - 7.75D, Y + 0.5D, Z - 7.75D), Direction.UP, new BlockPos(X - 8, Y, Z - 8), false));
            check(useFree.cancelled() == null && useFree.block(), "R4 compat (OPAC): and allowed outside the claim (" + useFree + ")");
            manager.getMethod("unclaim", Identifier.class, int.class, int.class).invoke(claims, dimension, cx, cz);
        } catch (ReflectiveOperationException | RuntimeException e) {
            Throwable cause = e.getCause() != null ? e.getCause() : e;
            check(false, "R4 compat (OPAC): the claims check ran (" + cause + ")");
        }
    }

    private static void bandwidth(MinecraftServer server, ServerLevel world, LatticeWorld w) {
        ServerPlayer viewer = new ServerPlayer(server, world, new GameProfile(UUID.nameUUIDFromBytes("gb_r4x".getBytes()), "gb_r4x_viewer"),
                ClientInformation.createDefault());
        viewer.setPos(X + 24.5D, Y, Z + 24.5D);
        List<LatticePayloads.Chunk> chunks = new ArrayList<>();
        BiConsumer<ServerPlayer, GBPayload> before = LatticeChunkTracker.sink();
        int saved = GBConfig.INSTANCE.latticeBandwidthKB;
        try {
            LatticeChunkTracker.setSink((p, payload) -> {
                if (p == viewer) {
                    if (payload instanceof LatticePayloads.Chunk ch) chunks.add(ch);
                } else if (before != null) {
                    before.accept(p, payload);
                }
            });
            LatticeLevel l = w.tileAt(-3, (X + 24) << 3, (Z + 24) << 3);
            long[] stone = new long[3];
            for (int i = 0; i < 3; i++) {
                stone[i] = ChunkPos.pack(l.toLocalChunkX(((X + 24 + 4 * i) << 3) >> 4), l.toLocalChunkZ(((Z + 24) << 3) >> 4));
            }
            // 1 KB/s is 51 bytes per tick: one tick's worth lets exactly one chunk out, the nearest.
            GBConfig.INSTANCE.latticeBandwidthKB = 1;
            LatticeChunkTracker.grant(viewer, 1);
            LatticeChunkTracker.updateFor(server, viewer);
            check(chunks.size() == 1 && ChunkPos.pack(chunks.get(0).x(), chunks.get(0).z()) == stone[0]
                            && chunks.get(0).key().lattice() == -3,
                    "R4 compat: with the bandwidth used up after one chunk, only the nearest chunk is sent (" + chunks.size() + " sent, "
                            + (chunks.isEmpty() ? 0 : chunks.get(0).data().length) + " bytes)");
            LatticeChunkTracker.updateFor(server, viewer);
            check(chunks.size() == 1, "R4 compat: the others wait while nothing is left (" + chunks.size() + " sent)");
            LatticeChunkTracker.grant(viewer, 1);
            LatticeChunkTracker.updateFor(server, viewer);
            var sent = LatticeChunkTracker.sentTo(viewer).get(l);
            check(chunks.size() == 2 && sent != null && !sent.contains(stone[2]),
                    "R4 compat: the next tick's worth sends one more, the farthest still waits (" + chunks.size() + " sent)");
            GBConfig.INSTANCE.latticeBandwidthKB = saved;
            LatticeChunkTracker.grant(viewer, 20);
            LatticeChunkTracker.updateFor(server, viewer);
            sent = LatticeChunkTracker.sentTo(viewer).get(l);
            long bytes = 0;
            for (LatticePayloads.Chunk ch : chunks) bytes += ch.data().length;
            check(sent != null && sent.contains(stone[0]) && sent.contains(stone[1]) && sent.contains(stone[2]),
                    "R4 compat: with the default 256 KB/s everything in range follows (" + chunks.size() + " chunks, " + bytes + " bytes)");
        } finally {
            GBConfig.INSTANCE.latticeBandwidthKB = saved;
            LatticeChunkTracker.setSink(before);
            LatticeChunkTracker.forget(viewer);
        }
    }

    @Override
    public void verify(MinecraftServer server, ServerLevel world, LatticeWorld w, int tick) {
        if (tick == 1) {
            SelfTest.forceArea(world, X - 16, Z - 16, X + 47, Z + 47, true);
        } else if (tick == 20) {
            int cx = X >> 4, cz = Z >> 4;
            int now = w.splitCells(cx, cz);
            check(now >= 4, "R4 compat: after the restart the chunk's split cells are counted from its blocks (" + now + ")");
            int saved = GBConfig.INSTANCE.maxSplitCellsPerChunk;
            try {
                GBConfig.INSTANCE.maxSplitCellsPerChunk = now;
                check(LatticeOctree.SPLIT_CAP.equals(half(w, X + 13, Y, Z + 1)), "R4 compat: and the cap holds against that count");
            } finally {
                GBConfig.INSTANCE.maxSplitCellsPerChunk = saved;
            }
            check(GBConfig.INSTANCE.maxSplitCellsPerChunk == 4096 && GBConfig.INSTANCE.latticeBandwidthKB == 256
                            && GBConfig.INSTANCE.latticeRenderDistance == 32 && GBConfig.INSTANCE.latticeLevelsDeny.isEmpty(),
                    "R4 compat: the run's config file (written without the new keys) gave their defaults");
        } else if (tick == 90) {
            SelfTest.forceArea(world, X - 16, Z - 16, X + 47, Z + 47, false);
        }
    }
}
