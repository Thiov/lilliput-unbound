//#if MC >= 26.3
package gulliverblocks.debug;

import gulliverblocks.GulliverBlocks;
import gulliverblocks.api.ItemScale;
import gulliverblocks.lattice.LatticeWorld;
import gulliverblocks.lattice.octree.LatticeOctree.Cell;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.QuartPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.network.Filterable;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.Container;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.WrittenBookContent;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeResolver;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FenceBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.IronBarsBlock;
import net.minecraft.world.level.block.LecternBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.RedstoneWireBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.WallBlock;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.entity.SignText;
import net.minecraft.world.level.block.entity.SignTextSlot;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoorHingeSide;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.storage.LevelData;
import net.minecraft.world.level.storage.LevelResource;
import org.jspecify.annotations.Nullable;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.Set;

/**
 * The owner's showcase world (round 12, play-test 8, docs/SHOWCASE-WORLD.md): a dedicated server started with
 * {@code -Dlilliput_unbound.showworld=true} ({@code scripts/showcase-world.sh}) picks a flat, grassy site by the
 * generator's own noise (plains or meadow, water and a hill near it), levels it to a ground whose top is aligned to
 * 8 blocks, and builds every feature as a row of the same build at all seven sizes, 1/8 to 8x, smallest by the main
 * street: houses with furniture, redstone (door, button, plate, lever, dust, lamp), ponds with waterfalls and a boat
 * of the pond's size, farms, archery targets and mob pens. Around the spawn plaza (kit chests, the guide book, the
 * Press): a 1/8 village set into the real grass, the cross-scale redstone demos (D427's reach), the cross-scale
 * water joins and a boat lake. It sets survival rules, writes the viewpoints for {@code client/ShowcaseWorldShots}
 * into the world folder, saves and stops. Not part of the self-test. The round-9 test park (debug/TestPark) is
 * separate and unchanged.
 */
public final class ShowcaseWorld {
    public static final boolean ENABLED = Boolean.getBoolean("lilliput_unbound.showworld");
    static final int[] KS = {-3, -2, -1, 0, 1, 2, 3};
    static final String[] SIZE = {"1/8", "1/4", "1/2", "1x normal", "2x", "4x", "8x"};
    /** The site around the plaza (relative, inclusive) and the leveled margin around it. */
    private static final int SX0 = -160, SX1 = 160, SZ0 = -200, SZ1 = 40, MARGIN = 18;

    /** Terrain and decoration writes: clients told, no shape updates (nothing pops off and drops), no drops. */
    private static final int QUIET = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS;
    private static int start = -1;
    private static boolean done;
    /** Plaza (spawn) x and z, both multiples of 8; the ground's top block y (G + 1 is a multiple of 8). */
    private static int PX, PZ, G;
    private static final List<String> problems = new ArrayList<>();
    private static final List<String> report = new ArrayList<>();
    /** Absolute x0, z0, x1, z1 (inclusive) where nothing is decorated. */
    private static final List<int[]> reserved = new ArrayList<>();
    private static final List<String> shots = new ArrayList<>();
    private static final List<Runnable> spawns = new ArrayList<>();
    private static final List<Row> rows = new ArrayList<>();
    private static long phaseStart;

    private ShowcaseWorld() {}

    public static void onTickEnd(MinecraftServer server) {
        if (!ENABLED || done) return;
        if (start < 0) {
            if (server.getTickCount() < 40) return;
            start = server.getTickCount();
        }
        int t = server.getTickCount() - start;
        ServerLevel world = server.overworld();
        try {
            switch (t) {
                case 0 -> {
                    String range = System.getProperty("lilliput_unbound.showworld.probe", "");
                    if (!range.isEmpty()) {
                        probe(server, world, range);
                        return;
                    }
                    timed("site", () -> prepare(server, world));
                }
                case 1 -> timed("trees", () -> {
                    clearTrees(world);
                    clearEntities(world, "before shaping the ground");
                });
                case 2 -> timed("ground", () -> ground(world));
                case 3 -> clearEntities(world, "after shaping the ground");
                case 4 -> timed("plaza and paths", () -> plaza(world, LatticeWorld.of(world)));
                case 6 -> timed("rows east", () -> rowsOf(world, LatticeWorld.of(world), 1));
                case 8 -> timed("rows west", () -> rowsOf(world, LatticeWorld.of(world), -1));
                case 10 -> timed("village", () -> village(world, LatticeWorld.of(world)));
                case 12 -> timed("redstone demos", () -> redstoneHub(world, LatticeWorld.of(world)));
                case 14 -> timed("water joins and lake", () -> waterHub(world, LatticeWorld.of(world)));
                case 16 -> timed("decoration", () -> decorate(server, world));
                case 30 -> clearEntities(world, "after building");
                case 60 -> timed("mobs and boats", () -> spawnAll());
                case 160 -> finish(server, world);
                default -> {
                }
            }
        } catch (Throwable e) {
            GulliverBlocks.LOGGER.error("showcase world failed", e);
            GulliverBlocks.LOGGER.info("LILLIPUT UNBOUND SHOWWORLD FAIL {}", e);
            done = true;
            server.halt(false);
        }
    }

    private static void timed(String what, Runnable r) {
        long t0 = System.nanoTime();
        r.run();
        String line = String.format(Locale.ROOT, "%s: %d ms", what, (System.nanoTime() - t0) / 1_000_000L);
        report.add(line);
        GulliverBlocks.LOGGER.info("showcase world {}", line);
    }

    private static void command(MinecraftServer server, String cmd) {
        server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(), cmd);
    }

    private static void problem(String p) {
        if (problems.size() < 60) problems.add(p);
    }

    // ------------------------------------------------------------------ the site

    private static void prepare(MinecraftServer server, ServerLevel world) {
        chooseSite(world);
        SelfTest.forceArea(world, PX + SX0 - MARGIN - 8, PZ + SZ0 - MARGIN - 8, PX + SX1 + MARGIN + 8, PZ + SZ1 + MARGIN + 8, true);
        try {
            java.lang.reflect.Field f = net.minecraft.world.level.storage.PrimaryLevelData.class.getDeclaredField("settings");
            f.setAccessible(true);
            if (server.getWorldData() instanceof net.minecraft.world.level.storage.PrimaryLevelData data)
                f.set(data, ((net.minecraft.world.level.LevelSettings) f.get(data)).withAllowCommands(true));
        } catch (ReflectiveOperationException e) {
            problem("cheats not switched on: " + e);
        }
        for (String c : new String[]{"gamerule keep_inventory true", "gamerule spawn_phantoms false", "gamerule advance_weather false",
                "gamerule advance_time true", "gamerule respawn_radius 0", "weather clear", "time set 1000", "difficulty normal",
                "defaultgamemode survival"})
            command(server, c);
    }

    /** 0 other land, 1 plains-like, 2 woods, 3 water, 4 unwanted. */
    private static int kind(Holder<Biome> b, boolean below) {
        if (below || b.is(Biomes.RIVER) || b.is(Biomes.OCEAN) || b.is(Biomes.DEEP_OCEAN) || b.is(Biomes.LUKEWARM_OCEAN)
                || b.is(Biomes.DEEP_LUKEWARM_OCEAN) || b.is(Biomes.WARM_OCEAN) || b.is(Biomes.COLD_OCEAN) || b.is(Biomes.DEEP_COLD_OCEAN)
                || b.is(Biomes.BEACH)) return 3;
        if (b.is(Biomes.PLAINS) || b.is(Biomes.SUNFLOWER_PLAINS) || b.is(Biomes.MEADOW)) return 1;
        if (b.is(Biomes.FOREST) || b.is(Biomes.FLOWER_FOREST) || b.is(Biomes.BIRCH_FOREST) || b.is(Biomes.CHERRY_GROVE)) return 2;
        return 4;
    }

    private record Site(double score, int x, int z, int spread, int median, double bad, double wet, int water, int hill, int woods) {
        @Override
        public String toString() {
            return String.format(Locale.ROOT, "score %.1f at %d, %d: ground %d, spread %d, %.0f%% unwanted biomes, %.0f%% water inside, "
                    + "water %d, hill +%d, woods %d around", score, x, z, median, spread, bad * 100, wet * 100, water, hill, woods);
        }
    }

    /**
     * The best plaza by the generator's noise within {@code radius} of (bx, bz) (no chunk is generated): the site's
     * samples on plains-like land with little height spread, water, a hill and woods within 120 blocks of it.
     */
    private static @Nullable Site bestSite(ServerLevel world, RandomState rs, int bx, int bz, int radius, int step) {
        int sea = world.getSeaLevel();
        ChunkGenerator gen = world.getChunkSource().getGenerator();
        BiomeResolver biomes = gen.getBiomeSource().createCachingResolver(rs);
        int n = 2 * radius / step + 1;
        int[][] h = new int[n][n], kd = new int[n][n];
        for (int i = 0; i < n; i++)
            for (int j = 0; j < n; j++) {
                int x = bx - radius + i * step, z = bz - radius + j * step;
                int hh = gen.getBaseHeight(x, z, Heightmap.Types.OCEAN_FLOOR_WG, world, rs);
                h[i][j] = hh;
                kd[i][j] = kind(biomes.getNoiseBiome(QuartPos.fromBlock(x), QuartPos.fromBlock(Math.max(hh, sea)), QuartPos.fromBlock(z)), hh < sea);
            }
        int i0 = Math.floorDiv(SX0, step), i1 = Math.floorDiv(SX1, step) + 1, j0 = Math.floorDiv(SZ0, step), j1 = Math.floorDiv(SZ1, step) + 1;
        int ring = 120 / step + 1;
        Site best = null;
        int[] hs = new int[(i1 - i0 + 1) * (j1 - j0 + 1)];
        for (int ci = -i0 + ring; ci < n - i1 - ring; ci++)
            for (int cj = -j0 + ring; cj < n - j1 - ring; cj++) {
                int c = 0, bad = 0, woods = 0, wet = 0;
                for (int i = ci + i0; i <= ci + i1; i++)
                    for (int j = cj + j0; j <= cj + j1; j++) {
                        int k = kd[i][j];
                        if (k == 3) wet++;
                        else if (k == 4 || k == 0) bad++;
                        else if (k == 2) woods++;
                        hs[c++] = h[i][j];
                    }
                double fw = (double) wet / c, fb = (double) bad / c;
                if (fw > 0.08D || fb > 0.5D) continue;
                int[] sorted = Arrays.copyOf(hs, c);
                Arrays.sort(sorted);
                int p10 = sorted[c / 10], p90 = sorted[c * 9 / 10], med = sorted[c / 2];
                if (p90 - p10 > 24 || med < sea + 1) continue;
                double score = 100 - 120.0D * fb - 300.0D * fw - 25.0D * woods / c - 3.0D * (p90 - p10) - 0.5D * Math.max(0, med - (sea + 24));
                int water = 0, forest = 0, hill = 0;
                for (int i = ci + i0 - ring; i <= ci + i1 + ring; i++)
                    for (int j = cj + j0 - ring; j <= cj + j1 + ring; j++) {
                        if (i >= ci + i0 && i <= ci + i1 && j >= cj + j0 && j <= cj + j1) continue;
                        if (kd[i][j] == 3) water++;
                        if (kd[i][j] == 2) forest++;
                        hill = Math.max(hill, h[i][j] - med);
                    }
                score += Math.min(water, 14) * 1.5D + Math.min(hill, 20) + Math.min(forest, 12) * 0.8D;
                score -= Math.hypot((ci - n / 2) * step, (cj - n / 2) * step) / 150.0D;
                if (best == null || score > best.score())
                    best = new Site(score, bx - radius + ci * step, bz - radius + cj * step, p90 - p10, med, fb, fw, water, hill, forest);
            }
        return best;
    }

    /** Picks the plaza (overridable with {@code -Dlilliput_unbound.showworld.at=x,z}). */
    private static void chooseSite(ServerLevel world) {
        String at = System.getProperty("lilliput_unbound.showworld.at", "");
        BlockPos sp = world.getRespawnData().pos();
        int cx, cz;
        if (!at.isEmpty()) {
            String[] p = at.split(",");
            cx = Integer.parseInt(p[0].trim());
            cz = Integer.parseInt(p[1].trim());
            report.add("site given: " + cx + ", " + cz);
        } else {
            Site s = bestSite(world, world.getChunkSource().randomState(), sp.getX(), sp.getZ(), Integer.getInteger("lilliput_unbound.showworld.radius", 1200), 24);
            if (s == null) {
                cx = sp.getX();
                cz = sp.getZ();
                report.add("no good site found; building at the world spawn");
            } else {
                cx = s.x();
                cz = s.z();
                report.add("site " + s + " (world spawn " + sp.getX() + ", " + sp.getZ() + ")");
            }
        }
        PX = Math.floorDiv(cx, 8) * 8;
        PZ = Math.floorDiv(cz, 8) * 8;
    }

    /**
     * {@code -Dlilliput_unbound.showworld.probe=from,to}: the best site of each numeric seed in the range, by the
     * noise alone (a seed's world is never generated), logged; then the server stops. Used to pick the seed.
     */
    private static void probe(MinecraftServer server, ServerLevel world, String range) {
        String[] p = range.split(",");
        long from = Long.parseLong(p[0].trim()), to = Long.parseLong(p[1].trim());
        var settings = ((net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator) world.getChunkSource().getGenerator()).generatorSettings().value();
        var noises = world.registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.NOISE);
        List<String> out = new ArrayList<>();
        for (long seed = from; seed <= to; seed++) {
            Site s = bestSite(world, RandomState.create(noises, seed, settings), 0, 0, Integer.getInteger("lilliput_unbound.showworld.radius", 800), 32);
            String line = "probe seed " + seed + ": " + (s == null ? "no site" : s.toString());
            out.add(line);
            GulliverBlocks.LOGGER.info("showcase world {}", line);
        }
        try {
            Files.write(server.getWorldPath(LevelResource.ROOT).resolve("showcase-probe.txt"), out, StandardCharsets.UTF_8);
        } catch (java.io.IOException ignored) {
        }
        GulliverBlocks.LOGGER.info("LILLIPUT UNBOUND SHOWWORLD DONE (probe)");
        done = true;
        server.halt(false);
    }

    private static boolean isGround(BlockState s) {
        if (s.isAir() || s.is(BlockTags.LOGS) || s.is(BlockTags.LEAVES) || !s.getFluidState().isEmpty()) return false;
        if (s.is(Blocks.PUMPKIN) || s.is(Blocks.MELON) || s.is(Blocks.BEE_NEST) || s.is(Blocks.BROWN_MUSHROOM_BLOCK) || s.is(Blocks.RED_MUSHROOM_BLOCK)
                || s.is(Blocks.MUSHROOM_STEM)) return false;
        return s.isSolid();
    }

    private static int groundAt(ServerLevel world, int x, int z) {
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        int y = world.getHeight(Heightmap.Types.WORLD_SURFACE, x, z) - 1;
        while (y > world.getMinY() && !isGround(world.getBlockState(m.set(x, y, z)))) y--;
        return y;
    }

    /** Every tree with a log in the site or its margin goes whole (logs and leaves joined to it), without updates. */
    private static void clearTrees(ServerLevel world) {
        int x0 = PX + SX0 - MARGIN, x1 = PX + SX1 + MARGIN, z0 = PZ + SZ0 - MARGIN, z1 = PZ + SZ1 + MARGIN;
        // the ground level first: the median of the real ground over the site, G + 1 rounded to a multiple of 8
        List<Integer> gs = new ArrayList<>();
        for (int x = PX + SX0; x <= PX + SX1; x += 8)
            for (int z = PZ + SZ0; z <= PZ + SZ1; z += 8) gs.add(groundAt(world, x, z));
        gs.sort(null);
        int med = gs.get(gs.size() / 2);
        G = Math.round((med + 1) / 8.0F) * 8 - 1;
        if (G < world.getSeaLevel() + 1) G += 8;
        report.add(String.format(Locale.ROOT, "plaza %d %d, ground median %d (p10 %d, p90 %d), level G = %d", PX, PZ, med,
                gs.get(gs.size() / 10), gs.get(gs.size() * 9 / 10), G));
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        Set<Long> seen = new HashSet<>();
        ArrayDeque<BlockPos> queue = new ArrayDeque<>();
        int removed = 0;
        BlockState air = Blocks.AIR.defaultBlockState();
        for (int x = x0; x <= x1; x++)
            for (int z = z0; z <= z1; z++) {
                int top = world.getHeight(Heightmap.Types.WORLD_SURFACE, x, z);
                for (int y = top; y >= G - 16; y--) {
                    BlockState s = world.getBlockState(m.set(x, y, z));
                    if (isGround(s)) break;
                    if (!s.is(BlockTags.LOGS) && !(s.is(BlockTags.LEAVES) && !s.getValue(BlockStateProperties.PERSISTENT))) continue;
                    if (!seen.add(m.asLong())) continue;
                    queue.add(m.immutable());
                    while (!queue.isEmpty() && removed < 400000) {
                        BlockPos p = queue.poll();
                        world.setBlock(p, air, QUIET);
                        removed++;
                        for (int dx = -1; dx <= 1; dx++)
                            for (int dy = -1; dy <= 1; dy++)
                                for (int dz = -1; dz <= 1; dz++) {
                                    BlockPos q = p.offset(dx, dy, dz);
                                    if (q.getX() < x0 - 12 || q.getX() > x1 + 12 || q.getZ() < z0 - 12 || q.getZ() > z1 + 12) continue;
                                    BlockState qs = world.getBlockState(q);
                                    boolean tree = qs.is(BlockTags.LOGS) || (qs.is(BlockTags.LEAVES) && !qs.getValue(BlockStateProperties.PERSISTENT))
                                            || qs.is(Blocks.VINE) || qs.is(Blocks.COCOA) || qs.is(Blocks.BEE_NEST);
                                    if (tree && seen.add(q.asLong())) queue.add(q);
                                }
                    }
                }
            }
        report.add("tree blocks removed: " + removed);
    }

    /** Natural animals and loose items in the site and its margin go (animals would be buried by the leveled ground). */
    private static void clearEntities(ServerLevel world, String when) {
        net.minecraft.world.phys.AABB box = new net.minecraft.world.phys.AABB(PX + SX0 - MARGIN - 4, world.getMinY(), PZ + SZ0 - MARGIN - 4,
                PX + SX1 + MARGIN + 5, world.getMaxY(), PZ + SZ1 + MARGIN + 5);
        int mobs = 0, items = 0;
        for (Entity e : world.getEntities((Entity) null, box, e -> e instanceof Mob || e instanceof net.minecraft.world.entity.item.ItemEntity
                || e instanceof net.minecraft.world.entity.item.FallingBlockEntity)) {
            if (e instanceof Mob) mobs++;
            else items++;
            e.discard();
        }
        report.add("removed " + when + ": " + mobs + " mobs, " + items + " items and falling blocks");
    }

    /** The site at G (a grass top), the margin blended into the natural ground, everything above cleared. */
    private static void ground(ServerLevel world) {
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        BlockState air = Blocks.AIR.defaultBlockState(), dirt = Blocks.DIRT.defaultBlockState(), grass = Blocks.GRASS_BLOCK.defaultBlockState();
        int x0 = PX + SX0, x1 = PX + SX1, z0 = PZ + SZ0, z1 = PZ + SZ1, cut = 0, fill = 0;
        for (int x = x0 - MARGIN; x <= x1 + MARGIN; x++)
            for (int z = z0 - MARGIN; z <= z1 + MARGIN; z++) {
                int d = Math.max(0, Math.max(Math.max(x0 - x, x - x1), Math.max(z0 - z, z - z1)));
                int g = groundAt(world, x, z);
                boolean wet = !world.getFluidState(m.set(x, g + 1, z)).isEmpty();
                if (d > 0 && wet) continue;
                int t = d == 0 ? G : (int) Math.round(G + (g - G) * (d / (MARGIN + 1.0D)));
                // filled: dirt from the old ground up; the top is grass; everything above it (cut ground, plants) goes
                for (int y = g + 1; y < t; y++) {
                    world.setBlock(m.set(x, y, z), dirt, QUIET);
                    fill++;
                }
                if (t > g && world.getBlockState(m.set(x, g, z)).is(Blocks.GRASS_BLOCK)) world.setBlock(m, dirt, QUIET);
                if (d == 0 || t != g || !world.getBlockState(m.set(x, t, z)).is(BlockTags.DIRT))
                    world.setBlock(m.set(x, t, z), grass, QUIET);
                int top = Math.max(t, Math.max(g, world.getHeight(Heightmap.Types.WORLD_SURFACE, x, z)));
                for (int y = t + 1; y <= top + 1; y++) {
                    BlockState now = world.getBlockState(m.set(x, y, z));
                    if (now.isAir()) continue;
                    if (d > 0 && y > g + 2) break; // the margin keeps what stands above its old ground (nothing: trees went before)
                    world.setBlock(m, air, QUIET);
                    if (y <= g) cut++;
                }
            }
        report.add("ground: cut " + cut + " blocks, filled " + fill);
    }

    // ------------------------------------------------------------------ helpers

    private static void reserve(int x0, int z0, int x1, int z1) {
        reserved.add(new int[]{Math.min(x0, x1), Math.min(z0, z1), Math.max(x0, x1), Math.max(z0, z1)});
    }

    private static boolean isReserved(int x, int z, int pad) {
        for (int[] r : reserved)
            if (x >= r[0] - pad && x <= r[2] + pad && z >= r[1] - pad && z <= r[3] + pad) return true;
        return false;
    }

    private static List<Component> lines(String... l) {
        List<Component> out = new ArrayList<>();
        for (int i = 0; i < 4; i++) out.add(Component.literal(i < l.length ? l[i] : ""));
        return out;
    }

    private static void text(ServerLevel world, BlockPos at, String... l) {
        if (world.getBlockEntity(at) instanceof SignBlockEntity s) {
            List<Component> c = lines(l);
            s.setText(new SignText(c, c, DyeColor.BLACK, false), SignTextSlot.FRONT);
            s.setText(new SignText(c, c, DyeColor.BLACK, false), SignTextSlot.BACK);
        } else problem("no sign at " + at);
    }

    /** A standing sign; rotation 0 faces south (read from the south), 4 west, 8 north, 12 east. */
    private static void sign(ServerLevel world, int x, int y, int z, int rotation, String... l) {
        BlockPos at = new BlockPos(x, y, z);
        world.setBlock(at, Blocks.OAK_SIGN.defaultBlockState().setValue(BlockStateProperties.ROTATION_16, rotation), Block.UPDATE_ALL);
        text(world, at, l);
    }

    /** A wall sign hanging on the block behind it (facing: the side it is read from). */
    private static void wallSign(ServerLevel world, int x, int y, int z, Direction facing, String... l) {
        BlockPos at = new BlockPos(x, y, z);
        world.setBlock(at, Blocks.OAK_WALL_SIGN.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, facing), Block.UPDATE_ALL);
        text(world, at, l);
    }

    private static ItemStack at(Item item, int count, int k) {
        return k == 0 ? new ItemStack(item, count) : ItemScale.with(new ItemStack(item, count), k);
    }

    private static void fillChest(@Nullable Container c, String where, ItemStack... items) {
        if (c == null) {
            problem("no container at " + where);
            return;
        }
        for (int i = 0; i < items.length && i < c.getContainerSize(); i++) c.setItem(i, items[i]);
    }

    private static void chest(ServerLevel world, BlockPos pos, Direction facing, ItemStack... items) {
        world.setBlock(pos, Blocks.CHEST.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, facing), Block.UPDATE_ALL);
        fillChest(world.getBlockEntity(pos) instanceof Container c ? c : null, pos.toString(), items);
    }

    private static void lanternPost(ServerLevel world, int x, int z) {
        world.setBlock(new BlockPos(x, G + 1, z), Blocks.OAK_FENCE.defaultBlockState(), Block.UPDATE_ALL);
        world.setBlock(new BlockPos(x, G + 2, z), Blocks.LANTERN.defaultBlockState(), Block.UPDATE_ALL);
    }

    private static void path(ServerLevel world, int x0, int z0, int x1, int z1) {
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        for (int x = Math.min(x0, x1); x <= Math.max(x0, x1); x++)
            for (int z = Math.min(z0, z1); z <= Math.max(z0, z1); z++) {
                if (!world.getBlockState(m.set(x, G, z)).is(Blocks.GRASS_BLOCK)) continue;
                world.setBlock(m, Blocks.DIRT_PATH.defaultBlockState(), QUIET);
                if (!world.getBlockState(m.set(x, G + 1, z)).isAir() && world.getBlockState(m).canBeReplaced())
                    world.setBlock(m, Blocks.AIR.defaultBlockState(), QUIET);
            }
        reserve(x0, z0, x1, z1);
    }

    private static void shot(String name, double x, double y, double z, double yaw, double pitch, int fov) {
        shots.add(String.format(Locale.ROOT, "%s %.2f %.2f %.2f %.1f %.1f %d", name, x, y, z, yaw, pitch, fov));
    }

    private static BlockState st(Block b) {
        return b.defaultBlockState();
    }

    private static BlockState facing(Block b, Direction d) {
        return b.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, d);
    }

    private static BlockState stairs(Block b, Direction d) {
        return facing(b, d).setValue(BlockStateProperties.HALF, Half.BOTTOM);
    }

    private static BlockState door(Block b, Direction d, boolean upper) {
        return facing(b, d).setValue(BlockStateProperties.DOUBLE_BLOCK_HALF, upper ? DoubleBlockHalf.UPPER : DoubleBlockHalf.LOWER)
                .setValue(BlockStateProperties.DOOR_HINGE, DoorHingeSide.LEFT);
    }

    private static BlockState bed(DyeColor color, Direction d, boolean head) {
        return facing(Blocks.BED.pick(color), d).setValue(BlockStateProperties.BED_PART, head ? BedPart.HEAD : BedPart.FOOT);
    }

    private static BlockState attached(Block b, AttachFace face, Direction d) {
        return facing(b, d).setValue(BlockStateProperties.ATTACH_FACE, face);
    }

    private static BlockState age(Block b, int age) {
        BlockState s = b.defaultBlockState();
        if (s.hasProperty(BlockStateProperties.AGE_7)) return s.setValue(BlockStateProperties.AGE_7, Math.min(age, 7));
        if (s.hasProperty(BlockStateProperties.AGE_3)) return s.setValue(BlockStateProperties.AGE_3, Math.min(age, 3));
        return s;
    }

    private static @Nullable Entity entity(ServerLevel world, EntityType<?> type, double x, double y, double z, float yaw, int k) {
        Entity e = type.create(world, EntitySpawnReason.COMMAND);
        if (e == null) {
            problem("no entity " + type);
            return null;
        }
        if (!(e instanceof LivingEntity)) gulliverblocks.matter.EntityItems.applyHome(e, k);
        e.snapTo(x, y, z, yaw, 0.0F);
        if (e instanceof LivingEntity l) {
            l.setYHeadRot(yaw);
            l.setYBodyRot(yaw);
        }
        if (e instanceof Mob mob) mob.setPersistenceRequired();
        // sized before it is added: a body never stands at 1x inside a small pen's fences or a case's glass
        if (e instanceof LivingEntity l) gulliverblocks.matter.Exporter.bodyOfLattice(l, k);
        if (!world.addFreshEntity(e)) problem("entity not added: " + type);
        return e;
    }

    /** A build at scale 2^k: cells relative to a world origin block (a multiple of 2^k for k > 0), optionally mirrored north-south. */
    private static final class T {
        final LatticeWorld w;
        final int k, ox, oy, oz, depth;
        final boolean flip;
        final List<int[]> shaped = new ArrayList<>();

        T(LatticeWorld w, int k, int ox, int oy, int oz) {
            this(w, k, ox, oy, oz, false, 0);
        }

        T(LatticeWorld w, int k, int ox, int oy, int oz, boolean flip, int depth) {
            this.w = w;
            this.k = k;
            this.ox = ox;
            this.oy = oy;
            this.oz = oz;
            this.flip = flip;
            this.depth = depth;
        }

        double s() {
            return Math.scalb(1.0D, k);
        }

        private int abs(int origin, int c) {
            return k < 0 ? (origin << -k) + c : (origin >> k) + c;
        }

        int ax(int x) {
            return abs(ox, x);
        }

        int ay(int y) {
            return abs(oy, y);
        }

        int az(int z) {
            return abs(oz, flip ? depth - 1 - z : z);
        }

        void set(int x, int y, int z, BlockState state) {
            BlockState s = flip ? state.mirror(Mirror.LEFT_RIGHT) : state;
            int cx = ax(x), cy = ay(y), cz = az(z);
            String err = s.isAir() ? w.remove(k, cx, cy, cz) : w.place(k, cx, cy, cz, s, true);
            if (err != null) problem("k " + k + " " + s.getBlock() + " at cell " + cx + "," + cy + "," + cz + ": " + err);
            else if (s.getBlock() instanceof FenceBlock || s.getBlock() instanceof FenceGateBlock || s.getBlock() instanceof IronBarsBlock
                    || s.getBlock() instanceof WallBlock || s.getBlock() instanceof RedstoneWireBlock || s.getBlock() instanceof StairBlock)
                shaped.add(new int[]{cx, cy, cz});
        }

        void fill(int x0, int y0, int z0, int x1, int y1, int z1, BlockState s) {
            for (int x = x0; x <= x1; x++)
                for (int y = y0; y <= y1; y++)
                    for (int z = z0; z <= z1; z++) set(x, y, z, s);
        }

        @Nullable Container container(int x, int y, int z) {
            LatticeWorld.At a = w.at(new Cell(k, ax(x), ay(y), az(z)));
            return a != null && a.level().getBlockEntity(a.pos()) instanceof Container c ? c : null;
        }

        /** World coordinates of a point given in cells (x, z measured like cells: 0 is the build's west/north edge). */
        double wx(double x) {
            return ox + x * s();
        }

        double wy(double y) {
            return oy + y * s();
        }

        double wz(double z) {
            return oz + (flip ? depth - z : z) * s();
        }

        /** Fences, walls, bars, dust and stairs placed before their neighbours take their shape from them now. */
        void fixShapes() {
            for (int[] c : shaped) {
                LatticeWorld.At a = w.at(new Cell(k, c[0], c[1], c[2]));
                if (a == null) continue;
                BlockState now = Block.updateFromNeighbourShapes(a.state(), a.level(), a.pos());
                if (now != a.state() && !now.isAir()) w.place(k, c[0], c[1], c[2], now, true);
            }
            shaped.clear();
        }
    }

    // ------------------------------------------------------------------ the builds (cells; the front faces south)

    private record Wood(Block planks, Block log, Block door, Block roofStairs, Block roofPlanks, Block fence, Block plate, Block chair) {}

    private static final Wood OAK = new Wood(Blocks.OAK_PLANKS, Blocks.OAK_LOG, Blocks.OAK_DOOR, Blocks.SPRUCE_STAIRS, Blocks.SPRUCE_PLANKS,
            Blocks.OAK_FENCE, Blocks.OAK_PRESSURE_PLATE, Blocks.OAK_STAIRS);
    private static final Wood SPRUCE = new Wood(Blocks.SPRUCE_PLANKS, Blocks.SPRUCE_LOG, Blocks.SPRUCE_DOOR, Blocks.DARK_OAK_STAIRS, Blocks.DARK_OAK_PLANKS,
            Blocks.SPRUCE_FENCE, Blocks.SPRUCE_PRESSURE_PLATE, Blocks.SPRUCE_STAIRS);
    private static final Wood BIRCH = new Wood(Blocks.BIRCH_PLANKS, Blocks.BIRCH_LOG, Blocks.BIRCH_DOOR, Blocks.SPRUCE_STAIRS, Blocks.SPRUCE_PLANKS,
            Blocks.BIRCH_FENCE, Blocks.BIRCH_PRESSURE_PLATE, Blocks.BIRCH_STAIRS);

    /**
     * A house, 7 x 7 cells (walls 7 x 6, three high, a pitched roof, the doormat and outside torches on the seventh
     * row): bed, chest, furnace, crafting table, a table (fence and plate) with two chairs (stairs), a hanging
     * lantern, a wall torch, eight windows, a door; a stone button by the door instead of the right torch.
     */
    private static void house(T t, Wood wd, DyeColor bedColor, boolean button) {
        BlockState planks = st(wd.planks), log = st(wd.log), glass = st(Blocks.GLASS), roof = st(wd.roofPlanks);
        t.fill(0, -1, 0, 6, -1, 5, planks);
        for (int x = 0; x <= 6; x++)
            for (int z = 0; z <= 5; z++)
                for (int y = 0; y <= 2; y++)
                    if (x == 0 || x == 6 || z == 0 || z == 5) t.set(x, y, z, (x == 0 || x == 6) && (z == 0 || z == 5) ? log : planks);
        for (int[] p : new int[][]{{0, 1, 2}, {0, 1, 3}, {6, 1, 2}, {6, 1, 3}, {2, 1, 0}, {4, 1, 0}, {1, 1, 5}, {5, 1, 5}}) t.set(p[0], p[1], p[2], glass);
        t.set(3, 0, 5, door(wd.door, Direction.NORTH, false));
        t.set(3, 1, 5, door(wd.door, Direction.NORTH, true));
        for (int x = 0; x <= 6; x++) {
            t.set(x, 3, 0, stairs(wd.roofStairs, Direction.SOUTH));
            t.set(x, 3, 5, stairs(wd.roofStairs, Direction.NORTH));
            for (int z = 1; z <= 4; z++) t.set(x, 3, z, roof);
            t.set(x, 4, 1, stairs(wd.roofStairs, Direction.SOUTH));
            t.set(x, 4, 4, stairs(wd.roofStairs, Direction.NORTH));
            t.set(x, 4, 2, roof);
            t.set(x, 4, 3, roof);
            t.set(x, 5, 2, stairs(wd.roofStairs, Direction.SOUTH));
            t.set(x, 5, 3, stairs(wd.roofStairs, Direction.NORTH));
        }
        t.set(1, 0, 2, bed(bedColor, Direction.NORTH, false));
        t.set(1, 0, 1, bed(bedColor, Direction.NORTH, true));
        t.set(2, 0, 1, facing(Blocks.CHEST, Direction.SOUTH));
        t.set(4, 0, 1, facing(Blocks.FURNACE, Direction.SOUTH));
        t.set(5, 0, 1, st(Blocks.CRAFTING_TABLE));
        t.set(4, 0, 3, st(wd.fence));
        t.set(4, 1, 3, st(wd.plate));
        t.set(3, 0, 3, stairs(wd.chair, Direction.WEST));
        t.set(5, 0, 3, stairs(wd.chair, Direction.EAST));
        t.set(3, 2, 2, st(Blocks.LANTERN).setValue(BlockStateProperties.HANGING, true));
        t.set(5, 1, 4, facing(Blocks.WALL_TORCH, Direction.WEST));
        t.set(2, 1, 6, facing(Blocks.WALL_TORCH, Direction.SOUTH));
        t.set(4, 1, 6, button ? attached(Blocks.STONE_BUTTON, AttachFace.WALL, Direction.SOUTH) : facing(Blocks.WALL_TORCH, Direction.SOUTH));
        t.set(3, -1, 6, st(Blocks.DIRT_PATH));
        t.fixShapes();
        fillChest(t.container(2, 0, 1), "house chest k " + t.k, at(Items.BREAD, 8, t.k), at(Items.TORCH, 16, t.k), at(Items.APPLE, 4, t.k),
                at(Items.OAK_PLANKS, 32, t.k), at(Items.WHEAT_SEEDS, 8, t.k));
    }

    /** Redstone, 7 x 4 cells: an iron door in a stone-brick wall opened by a plate in front or a button beside it; a lever, three dust and a lamp. */
    private static void redstone(T t) {
        BlockState bricks = st(Blocks.STONE_BRICKS);
        for (int x : new int[]{0, 1, 3, 4}) for (int y = 0; y <= 2; y++) t.set(x, y, 1, bricks);
        t.set(2, 2, 1, bricks);
        t.set(2, 0, 1, door(Blocks.IRON_DOOR, Direction.NORTH, false));
        t.set(2, 1, 1, door(Blocks.IRON_DOOR, Direction.NORTH, true));
        t.set(3, 1, 2, attached(Blocks.STONE_BUTTON, AttachFace.WALL, Direction.SOUTH));
        t.set(2, 0, 2, st(Blocks.STONE_PRESSURE_PLATE));
        t.set(6, 0, 0, st(Blocks.REDSTONE_LAMP));
        t.set(6, 0, 1, st(Blocks.REDSTONE_WIRE));
        t.set(6, 0, 2, st(Blocks.REDSTONE_WIRE));
        t.set(6, 0, 3, st(Blocks.REDSTONE_WIRE));
        t.set(5, 0, 3, attached(Blocks.LEVER, AttachFace.FLOOR, Direction.NORTH));
        t.fixShapes();
    }

    /**
     * Water, 6 x 6 cells: a stone cliff three high with a source in a notch at its top; the fall lands in the west end of
     * a 4 x 3 pond with a sand floor (a boat floats in its east end, clear of the falling water, which would sink it).
     */
    private static void water(T t) {
        BlockState cobble = st(Blocks.COBBLESTONE), mossy = st(Blocks.MOSSY_COBBLESTONE), grass = st(Blocks.GRASS_BLOCK), water = st(Blocks.WATER);
        for (int x = 0; x <= 5; x++)
            for (int z = 0; z <= 5; z++) {
                if (z <= 1) t.set(x, -1, z, cobble);
                else if (x == 0 || x == 5 || z == 5) t.set(x, -1, z, grass);
                else {
                    t.set(x, -2, z, st(Blocks.SAND));
                    t.set(x, -1, z, water);
                }
            }
        for (int x = 0; x <= 5; x++)
            for (int z = 0; z <= 1; z++) {
                t.set(x, 0, z, (x + z) % 3 == 0 ? mossy : cobble);
                t.set(x, 1, z, (x + z) % 2 == 0 ? cobble : mossy);
                if (!(x == 1 && z == 1)) t.set(x, 2, z, grass);
            }
        t.set(0, 3, 0, st(Blocks.POPPY));
        t.set(5, 3, 0, st(Blocks.DANDELION));
        t.set(4, 3, 1, st(Blocks.CORNFLOWER));
        t.set(1, 2, 1, water);
    }

    /** A farm plot, 5 x 5 cells: farmland around one water cell; wheat at ages 7, 5, 3 and 1, a row of carrots and potatoes. */
    private static void farm(T t) {
        BlockState soil = st(Blocks.FARMLAND).setValue(BlockStateProperties.MOISTURE, 7);
        for (int x = 0; x <= 4; x++)
            for (int z = 0; z <= 4; z++) t.set(x, -1, z, x == 2 && z == 2 ? st(Blocks.WATER) : soil);
        int[] ages = {7, 5, 0, 3, 1};
        for (int x = 0; x <= 4; x++)
            for (int z = 0; z <= 4; z++) {
                if (x == 2 && z == 2) continue;
                if (z == 2) t.set(x, 0, z, age(x < 2 ? Blocks.CARROTS : Blocks.POTATOES, 7));
                else t.set(x, 0, z, age(Blocks.WHEAT, ages[z]));
            }
    }

    /** An archery butt, 3 x 2 cells: a hay wall three high, a target in front of its middle. */
    private static void archery(T t) {
        t.fill(0, 0, 0, 2, 2, 0, st(Blocks.HAY_BLOCK));
        t.set(1, 0, 1, st(Blocks.HAY_BLOCK));
        t.set(1, 1, 1, st(Blocks.TARGET));
    }

    /** A pen, 7 x 7 cells: a fence ring with a gate in front, lanterns on the corner posts, a hay bale. */
    private static void pen(T t) {
        BlockState fence = st(Blocks.OAK_FENCE);
        for (int i = 0; i <= 6; i++) {
            t.set(i, 0, 0, fence);
            t.set(0, 0, i, fence);
            t.set(6, 0, i, fence);
            t.set(i, 0, 6, i == 3 ? facing(Blocks.OAK_FENCE_GATE, Direction.SOUTH) : fence);
        }
        t.fixShapes();
        for (int[] p : new int[][]{{0, 0}, {6, 0}, {0, 6}, {6, 6}}) t.set(p[0], 1, p[1], st(Blocks.LANTERN));
        t.set(1, 0, 1, st(Blocks.HAY_BLOCK));
    }

    /**
     * A normal fence ring (inclusive corners) with a gate in its south side, around a small pen: Gulliver's tiny
     * animals jump nearly as high as normal ones (its jump law), so a pen's own small fence doesn't keep them in.
     */
    private static void outerFence(ServerLevel world, int x0, int z0, int x1, int z1) {
        List<BlockPos> ring = new ArrayList<>();
        for (int x = x0; x <= x1; x++) {
            ring.add(new BlockPos(x, G + 1, z0));
            ring.add(new BlockPos(x, G + 1, z1));
        }
        for (int z = z0 + 1; z < z1; z++) {
            ring.add(new BlockPos(x0, G + 1, z));
            ring.add(new BlockPos(x1, G + 1, z));
        }
        BlockPos gate = new BlockPos(Math.floorDiv(x0 + x1 + 1, 2), G + 1, z1);
        for (BlockPos p : ring)
            world.setBlock(p, p.equals(gate) ? facing(Blocks.OAK_FENCE_GATE, Direction.SOUTH) : st(Blocks.OAK_FENCE), Block.UPDATE_ALL);
        for (BlockPos p : ring) world.setBlock(p, Block.updateFromNeighbourShapes(world.getBlockState(p), world, p), Block.UPDATE_ALL);
    }

    // ------------------------------------------------------------------ the rows

    private interface Build {
        void build(ServerLevel world, T t, int i);
    }

    private record Member(int k, int i, int x, int z, int w, int d) {}

    private record Row(String id, int side, int front, int wc, int dc, String[] title, Build build, List<Member> members) {
        int x0() {
            return members.stream().mapToInt(Member::x).min().orElse(0);
        }

        int x1() {
            return members.stream().mapToInt(m -> m.x() + m.w()).max().orElse(0);
        }

        int back() {
            return front - members.stream().mapToInt(Member::d).max().orElse(0);
        }
    }

    private static Row row(String id, int side, int frontRel, int wc, int dc, String[] title, Build build) {
        List<Member> out = new ArrayList<>();
        int cursor = side > 0 ? PX + 8 : PX - 8, front = PZ + frontRel;
        for (int i = 0; i < KS.length; i++) {
            int k = KS[i];
            double s = Math.scalb(1.0D, k);
            int w = (int) Math.ceil(wc * s), d = (int) Math.ceil(dc * s), al = 1 << Math.max(k, 0);
            int gap = k < 0 ? 3 : k == 0 ? 4 : k == 1 ? 5 : 8, x;
            if (side > 0) {
                x = Math.floorDiv(cursor + al - 1, al) * al;
                cursor = x + w + gap;
            } else {
                x = Math.floorDiv(cursor - w, al) * al;
                cursor = x - gap;
            }
            out.add(new Member(k, i, x, front - d, w, d));
        }
        return new Row(id, side, front, wc, dc, title, build, out);
    }

    private static void defineRows() {
        rows.clear();
        rows.add(row("redstone", 1, -40, 7, 4, new String[]{"REDSTONE", "plate, button or", "lever at 1/8..8x", "(plates: 0.3x+)"},
                (world, t, i) -> redstone(t)));
        rows.add(row("water", 1, -80, 6, 6, new String[]{"WATER & BOATS", "a waterfall pond", "and its boat at", "every size"},
                (world, t, i) -> {
                    water(t);
                    double s = t.s();
                    spawns.add(() -> entity(world, EntityTypes.OAK_BOAT, t.wx(3.6D), t.wy(0.0D) + 0.02D * s, t.wz(3.7D), 90.0F, t.k));
                }));
        rows.add(row("houses", 1, -136, 7, 7, new String[]{"HOUSES", "the same house", "at 1/8 .. 8x:", "walk in, sleep"},
                (world, t, i) -> house(t, i % 3 == 1 ? SPRUCE : i % 3 == 2 ? BIRCH : OAK, DyeColor.values()[(i * 3 + 14) % 16], false)));
        rows.add(row("archery", -1, -40, 3, 2, new String[]{"ARCHERY", "targets 1/8..8x;", "bows of each size", "in the chest"},
                (world, t, i) -> archery(t)));
        rows.add(row("farms", -1, -64, 5, 5, new String[]{"FARMS", "wheat at ages", "7 5 3 1, carrots,", "potatoes; harvest"},
                (world, t, i) -> farm(t)));
        rows.add(row("pens", -1, -112, 7, 7, new String[]{"MOB PENS", "cow, sheep, pig,", "chicken at every", "size; feed, lead"},
                (world, t, i) -> {
                    pen(t);
                    if (t.k < 0) outerFence(world, t.ox - 1, t.oz - 1, t.ox + (int) Math.ceil(7 * t.s()), t.oz + (int) Math.ceil(7 * t.s()));
                    EntityType<?>[] kinds = {EntityTypes.COW, EntityTypes.SHEEP, EntityTypes.PIG, EntityTypes.CHICKEN};
                    int[][] spots = {{2, 2}, {4, 2}, {2, 4}, {4, 4}};
                    for (int a = 0; a < 4; a++) {
                        EntityType<?> kind = kinds[a];
                        double x = t.wx(spots[a][0] + 0.5D), z = t.wz(spots[a][1] + 0.5D), y = t.wy(0.0D);
                        spawns.add(() -> entity(world, kind, x, y, z, 0.0F, t.k));
                    }
                }));
    }

    private static void rowsOf(ServerLevel world, LatticeWorld w, int side) {
        for (Row r : rows) {
            if (r.side() != side) continue;
            long t0 = System.nanoTime();
            int x0 = r.x0(), x1 = r.x1(), street = PX + 2 * side;
            path(world, street, r.front() + 2, side > 0 ? x1 + 2 : x0 - 3, r.front() + 4);
            for (int x = street + 6 * side; side > 0 ? x <= x1 : x >= x0; x += 14 * side) lanternPost(world, x, r.front() + 5);
            sign(world, PX + 4 * side, G + 1, r.front() + 5, 0, r.title());
            for (Member m : r.members()) {
                T t = new T(w, m.k(), m.x(), G + 1, m.z());
                r.build().build(world, t, m.i());
                reserve(m.x() - 1, m.z() - 1, m.x() + m.w(), m.z() + m.d() + 1);
                sign(world, m.x() + m.w() / 2, G + 1, r.front() + 1, 0, "", SIZE[m.i()], "", "");
            }
            report.add(String.format(Locale.ROOT, "row %s: x %d..%d, z %d..%d, %d ms", r.id(), x0 - PX, x1 - PX, r.back() - PZ, r.front() - PZ,
                    (System.nanoTime() - t0) / 1_000_000L));
            rowShots(r);
        }
        if (side < 0) archeryKit(world);
    }

    private static void archeryKit(ServerLevel world) {
        Row r = rows.stream().filter(x -> x.id().equals("archery")).findFirst().orElseThrow();
        BlockPos c = new BlockPos(PX - 6, G + 1, r.front() + 6);
        chest(world, c, Direction.NORTH,
                at(Items.BOW, 1, -3), at(Items.BOW, 1, -2), at(Items.BOW, 1, -1), at(Items.BOW, 1, 0), at(Items.BOW, 1, 1), at(Items.BOW, 1, 2),
                at(Items.CROSSBOW, 1, -3), at(Items.CROSSBOW, 1, -1), at(Items.CROSSBOW, 1, 0), at(Items.CROSSBOW, 1, 1),
                at(Items.TRIDENT, 1, -3), at(Items.TRIDENT, 1, -1), at(Items.TRIDENT, 1, 0), at(Items.TRIDENT, 1, 1),
                at(Items.ARROW, 64, -3), at(Items.ARROW, 64, -2), at(Items.ARROW, 64, -1), at(Items.ARROW, 64, 0), at(Items.ARROW, 64, 1),
                at(Items.ARROW, 64, 2), at(Items.SPECTRAL_ARROW, 32, -3), at(Items.SPECTRAL_ARROW, 32, 0), at(Items.SNOWBALL, 16, -3),
                at(Items.SNOWBALL, 16, 0), at(Items.TARGET, 8, -3), at(Items.TARGET, 8, 0), at(Items.HAY_BLOCK, 8, -3));
        sign(world, PX - 7, G + 1, r.front() + 6, 0, "ARCHERY KIT", "bows, crossbows,", "tridents, arrows", "1/8 .. 4x");
    }

    private static void rowShots(Row r) {
        int x0 = r.x0(), x1 = r.x1(), side = r.side();
        double cx = (x0 + x1) / 2.0D, len = x1 - x0;
        shot(r.id() + "_all", cx, G + 56.0D, r.front() + 45.0D, 180, 35, 80);
        double sx = side > 0 ? PX + 3.5D : PX - 2.5D;
        shot(r.id() + "_along", sx, G + 3.2D, r.front() + 7.5D, side > 0 ? -112 : 112, 2, 75);
        Member a = r.members().get(0), b = r.members().get(3);
        double sm = (Math.min(a.x(), b.x()) + Math.max(a.x() + a.w(), b.x() + b.w())) / 2.0D;
        shot(r.id() + "_small", sm, G + 5.5D, r.front() + 10.0D, 180, 25, 70);
        Member c = r.members().get(1);
        double tm = (Math.min(a.x(), c.x()) + Math.max(a.x() + a.w(), c.x() + c.w())) / 2.0D;
        shot(r.id() + "_tiny", tm, G + 1.9D, r.front() + 2.6D, 180, 28, 60);
    }

    // ------------------------------------------------------------------ the plaza: spawn, kits, guide, Press

    private static ItemStack guide() {
        ItemStack book = new ItemStack(Items.WRITTEN_BOOK);
        String[] pages = {
                "LILLIPUT SHOWCASE\n\nEvery feature at\n1/8 1/4 1/2 1 2 4 8.\n\nRows go north from\nthe plaza, smallest\nby the street,\nbiggest at the end.",
                "YOUR SIZE\n\n/gulliver size @s 0.125\n(0.125 .. 8)\n\nCyan dye: shrink\nPurple dye: grow\n\nThe wand: sneak +\nuse sets you to\nits dial's size.",
                "THE PRESS\n\nDrop items on top,\nflip the lever:\n1 item -> 8 of the\nnext size down, or\n8 -> 1 up (use the\nPress to switch).\n\nTHE WAND\nUse on blocks to\nload, use to place.",
                "EAST: redstone,\nwater + boats,\nhouses.\n\nWEST: archery,\nfarms, mob pens.\n\nBy the plaza: the\n1/8 village (north),\nreach demos (east),\nwater joins and\nthe boat lake (west).",
                "RULES TO TRY\n\nA lever reaches like\nat its own size: a\n1/8 lever must be\nright by the door.\n\nYou press a plate\nat least 0.3x your\nsize.\n\nRide boats of your\nsize or bigger."};
        List<Filterable<Component>> list = new ArrayList<>();
        for (String p : pages) list.add(Filterable.passThrough(Component.literal(p)));
        book.set(DataComponents.WRITTEN_BOOK_CONTENT, new WrittenBookContent(Filterable.passThrough("Showcase Guide"), "Lilliput", 0, list, true));
        return book;
    }

    private static void plaza(ServerLevel world, LatticeWorld w) {
        defineRows();
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        // the floor, lanterns at the corners
        for (int x = PX - 10; x <= PX + 10; x++)
            for (int z = PZ - 7; z <= PZ + 8; z++) {
                boolean edge = x == PX - 10 || x == PX + 10 || z == PZ - 7 || z == PZ + 8;
                world.setBlock(m.set(x, G, z), edge ? st(Blocks.STONE_BRICKS) : st(Blocks.SMOOTH_STONE), QUIET);
            }
        reserve(PX - 11, PZ - 8, PX + 11, PZ + 9);
        for (int[] c : new int[][]{{-9, -6}, {9, -6}, {-9, 7}, {9, 7}}) lanternPost(world, PX + c[0], PZ + c[1]);
        // the kit stalls: a plank wall with wall signs over the chests, west and east
        String[][] westLabels = {{"START", "wand, Press,", "dye, guide,", "food, tools"}, {"1/8 GEAR", "tools, armor,", "bow, crossbow,", "trident, rod"},
                {"1/4 + 1/2 GEAR", "tools, armor,", "bows, boats", ""}, {"BIG GEAR", "2x 4x 8x tools,", "2x armor, bows", ""},
                {"BOATS & EGGS", "boats 1/8..8x,", "spawn eggs at", "1/8 1/2 2x"}};
        String[][] eastLabels = {{"SMALL BLOCKS", "1/8 1/4 1/2:", "build a base", ""}, {"BIG BLOCKS", "2x 4x 8x:", "build a giant's", "house"},
                {"REDSTONE", "dust, levers,", "lamps, pistons", "1/8 .. 2x"}, {"FARM & WATER", "seeds, bone meal", "buckets at", "every size"},
                {"TO PRESS", "things to turn", "into other sizes", "with the Press"}};
        for (int side = -1; side <= 1; side += 2) {
            int wall = PX + 10 * side, cx = PX + 9 * side;
            for (int z = PZ - 5; z <= PZ + 5; z++)
                for (int y = G + 1; y <= G + 3; y++) world.setBlock(m.set(wall, y, z), st(Blocks.SPRUCE_PLANKS), Block.UPDATE_ALL);
            Direction face = side < 0 ? Direction.EAST : Direction.WEST;
            for (int i = 0; i < 5; i++) {
                int z = PZ - 4 + 2 * i;
                String[] label = side < 0 ? westLabels[i] : eastLabels[i];
                wallSign(world, cx, G + 2, z, face, label);
                chest(world, new BlockPos(cx, G + 1, z), face, side < 0 ? westKit(i) : eastKit(i));
            }
        }
        // the guide: a lectern behind the spawn, a copy in the first chest; welcome signs in front
        BlockPos lectern = new BlockPos(PX, G + 1, PZ + 3);
        world.setBlock(lectern, facing(Blocks.LECTERN, Direction.NORTH), Block.UPDATE_ALL);
        LecternBlock.tryPlaceBook(null, world, lectern, world.getBlockState(lectern), guide());
        sign(world, PX - 2, G + 1, PZ - 4, 0, "LILLIPUT", "SHOWCASE", "every size", "1/8 .. 8x");
        sign(world, PX + 2, G + 1, PZ - 4, 0, "kits left and", "right; guide on", "the lectern", "behind you");
        sign(world, PX, G + 1, PZ + 6, 8, "/gulliver size", "@s 0.125", "cyan dye: shrink", "purple: grow");
        // the Press workshop, south-west of the spawn
        BlockPos press = new BlockPos(PX - 5, G + 1, PZ + 6);
        world.setBlock(press, facing(gulliverblocks.init.GBBlocks.PRESS, Direction.NORTH), Block.UPDATE_ALL);
        world.setBlock(press.east(), attached(Blocks.LEVER, AttachFace.FLOOR, Direction.NORTH), Block.UPDATE_ALL);
        chest(world, press.west(), Direction.NORTH, new ItemStack(Items.DIAMOND, 16), new ItemStack(Items.IRON_INGOT, 32), new ItemStack(Items.GOLD_INGOT, 16),
                new ItemStack(Items.COBBLESTONE, 64), new ItemStack(Items.OAK_LOG, 32), new ItemStack(Items.BREAD, 16), new ItemStack(Items.REDSTONE, 32),
                new ItemStack(Items.OAK_BOAT, 2), new ItemStack(Items.WATER_BUCKET), at(Items.DIAMOND, 64, -1), at(Items.DIAMOND, 64, -3),
                at(Items.COBBLESTONE, 64, -3), at(Items.IRON_INGOT, 64, -3), at(Items.OAK_PLANKS, 64, 1), new ItemStack(gulliverblocks.init.GBItems.LATTICE_WAND));
        world.setBlock(press.west(2), st(Blocks.CRAFTING_TABLE), Block.UPDATE_ALL);
        sign(world, PX - 3, G + 1, PZ + 7, 8, "THE PRESS", "items on top +", "lever: 1 -> 8", "use it: 8 -> 1");
        // paths: the street north, around the village, to the hubs
        path(world, PX - 1, PZ - 36, PX + 1, PZ - 198);
        path(world, PX - 13, PZ - 8, PX - 12, PZ - 38);
        path(world, PX + 12, PZ - 8, PX + 13, PZ - 38);
        path(world, PX - 12, PZ - 8, PX + 12, PZ - 8);
        path(world, PX + 11, PZ - 1, PX + 100, PZ + 1);
        path(world, PX - 11, PZ - 1, PX - 102, PZ + 1);
        for (int z = PZ - 46; z >= PZ - 196; z -= 16) lanternPost(world, PX + 3, z);
        for (int x = PX + 20; x <= PX + 96; x += 16) lanternPost(world, x, PZ + 2);
        for (int x = PX - 20; x >= PX - 100; x -= 16) lanternPost(world, x, PZ + 2);
        world.setRespawnData(LevelData.RespawnData.of(world.dimension(), new BlockPos(PX, G + 1, PZ), 180.0F, 0.0F));
        shot("spawn", PX + 0.5D, G + 2.62D, PZ + 0.5D, 180, 8, 70);
        shot("plaza_kits", PX + 0.5D, G + 7.0D, PZ - 9.0D, 0, 32, 75);
        shot("kits_west", PX - 4.0D, G + 2.8D, PZ + 0.5D, 90, 18, 75);
        shot("press_lectern", PX - 1.0D, G + 3.6D, PZ + 1.0D, 10, 30, 70);
        shot("overview", PX, G + 95.0D, PZ + 95.0D, 180, 38, 85);
        shot("overview_north", PX, G + 80.0D, PZ - 270.0D, 0, 30, 85);
    }

    private static ItemStack[] westKit(int i) {
        return switch (i) {
            case 0 -> new ItemStack[]{new ItemStack(gulliverblocks.init.GBItems.LATTICE_WAND), new ItemStack(gulliverblocks.init.GBItems.PRESS, 2), guide(),
                    new ItemStack(Items.DYE.pick(DyeColor.CYAN), 64), new ItemStack(Items.DYE.pick(DyeColor.PURPLE), 64), new ItemStack(Items.BREAD, 32),
                    new ItemStack(Items.COOKED_BEEF, 32), new ItemStack(Items.TORCH, 64), new ItemStack(Items.LANTERN, 16), new ItemStack(Items.IRON_PICKAXE),
                    new ItemStack(Items.IRON_AXE), new ItemStack(Items.IRON_SHOVEL), new ItemStack(Items.IRON_SWORD), new ItemStack(Items.BOW),
                    new ItemStack(Items.ARROW, 64), new ItemStack(Items.WATER_BUCKET), new ItemStack(Items.BED.pick(DyeColor.RED)),
                    new ItemStack(Items.CRAFTING_TABLE), new ItemStack(Items.FURNACE), new ItemStack(Items.CHEST, 4), new ItemStack(Items.OAK_PLANKS, 64),
                    new ItemStack(Items.RED_MUSHROOM, 16), new ItemStack(Items.BROWN_MUSHROOM, 16), new ItemStack(Items.PAPER, 16), new ItemStack(Items.SPYGLASS)};
            case 1 -> new ItemStack[]{at(Items.IRON_SWORD, 1, -3), at(Items.IRON_PICKAXE, 1, -3), at(Items.IRON_AXE, 1, -3), at(Items.IRON_SHOVEL, 1, -3),
                    at(Items.IRON_HOE, 1, -3), at(Items.IRON_HELMET, 1, -3), at(Items.IRON_CHESTPLATE, 1, -3), at(Items.IRON_LEGGINGS, 1, -3),
                    at(Items.IRON_BOOTS, 1, -3), at(Items.SHIELD, 1, -3), at(Items.BOW, 1, -3), at(Items.CROSSBOW, 1, -3), at(Items.TRIDENT, 1, -3),
                    at(Items.ARROW, 64, -3), at(Items.FISHING_ROD, 1, -3), at(Items.OAK_BOAT, 1, -3), at(Items.BREAD, 64, -3), at(Items.APPLE, 64, -3),
                    at(Items.COOKED_BEEF, 64, -3), at(Items.CAKE, 1, -3), at(Items.TORCH, 64, -3), at(Items.SNOWBALL, 16, -3), at(Items.EGG, 16, -3),
                    at(Items.ENDER_PEARL, 16, -3), at(Items.FIREWORK_ROCKET, 16, -3), at(Items.LEAD, 4, -3), at(Items.SHEARS, 1, -3)};
            case 2 -> new ItemStack[]{at(Items.IRON_SWORD, 1, -2), at(Items.IRON_PICKAXE, 1, -2), at(Items.IRON_AXE, 1, -2), at(Items.IRON_SHOVEL, 1, -2),
                    at(Items.IRON_HELMET, 1, -2), at(Items.IRON_CHESTPLATE, 1, -2), at(Items.IRON_LEGGINGS, 1, -2), at(Items.IRON_BOOTS, 1, -2),
                    at(Items.BOW, 1, -2), at(Items.ARROW, 64, -2), at(Items.OAK_BOAT, 1, -2), at(Items.BREAD, 64, -2),
                    at(Items.IRON_SWORD, 1, -1), at(Items.IRON_PICKAXE, 1, -1), at(Items.IRON_AXE, 1, -1), at(Items.IRON_SHOVEL, 1, -1),
                    at(Items.IRON_HELMET, 1, -1), at(Items.IRON_CHESTPLATE, 1, -1), at(Items.IRON_LEGGINGS, 1, -1), at(Items.IRON_BOOTS, 1, -1),
                    at(Items.BOW, 1, -1), at(Items.CROSSBOW, 1, -1), at(Items.ARROW, 64, -1), at(Items.OAK_BOAT, 1, -1), at(Items.BREAD, 64, -1),
                    at(Items.SHIELD, 1, -1), at(Items.FISHING_ROD, 1, -1)};
            case 3 -> new ItemStack[]{at(Items.IRON_SWORD, 1, 1), at(Items.IRON_PICKAXE, 1, 1), at(Items.IRON_AXE, 1, 1), at(Items.IRON_SHOVEL, 1, 1),
                    at(Items.IRON_HELMET, 1, 1), at(Items.IRON_CHESTPLATE, 1, 1), at(Items.IRON_LEGGINGS, 1, 1), at(Items.IRON_BOOTS, 1, 1),
                    at(Items.BOW, 1, 1), at(Items.CROSSBOW, 1, 1), at(Items.ARROW, 64, 1), at(Items.SHIELD, 1, 1), at(Items.BREAD, 64, 1),
                    at(Items.IRON_SWORD, 1, 2), at(Items.IRON_AXE, 1, 2), at(Items.IRON_PICKAXE, 1, 2), at(Items.BOW, 1, 2), at(Items.ARROW, 64, 2),
                    at(Items.IRON_SWORD, 1, 3), at(Items.IRON_AXE, 1, 3), at(Items.BREAD, 32, 2), at(Items.COOKED_BEEF, 32, 1)};
            default -> new ItemStack[]{at(Items.OAK_BOAT, 1, -3), at(Items.OAK_BOAT, 1, -2), at(Items.OAK_BOAT, 1, -1), at(Items.OAK_BOAT, 1, 0),
                    at(Items.OAK_BOAT, 1, 1), at(Items.OAK_BOAT, 1, 2), at(Items.OAK_BOAT, 1, 3),
                    at(Items.COW_SPAWN_EGG, 4, -3), at(Items.SHEEP_SPAWN_EGG, 4, -3), at(Items.PIG_SPAWN_EGG, 4, -3), at(Items.CHICKEN_SPAWN_EGG, 4, -3),
                    at(Items.COW_SPAWN_EGG, 4, -1), at(Items.SHEEP_SPAWN_EGG, 4, -1), at(Items.PIG_SPAWN_EGG, 4, -1), at(Items.CHICKEN_SPAWN_EGG, 4, -1),
                    at(Items.COW_SPAWN_EGG, 2, 1), at(Items.SHEEP_SPAWN_EGG, 2, 1), at(Items.PIG_SPAWN_EGG, 2, 1), at(Items.CHICKEN_SPAWN_EGG, 2, 1),
                    at(Items.VILLAGER_SPAWN_EGG, 2, -3), at(Items.VILLAGER_SPAWN_EGG, 2, 1), at(Items.ZOMBIE_SPAWN_EGG, 4, -3),
                    at(Items.SKELETON_SPAWN_EGG, 4, -3), at(Items.ZOMBIE_SPAWN_EGG, 2, 1), at(Items.IRON_GOLEM_SPAWN_EGG, 1, -3),
                    at(Items.LEAD, 8, 0), at(Items.WHEAT, 64, 0)};
        };
    }

    private static ItemStack[] eastKit(int i) {
        return switch (i) {
            case 0 -> new ItemStack[]{at(Items.OAK_PLANKS, 64, -3), at(Items.STONE, 64, -3), at(Items.COBBLESTONE, 64, -3), at(Items.GLASS, 64, -3),
                    at(Items.DIRT, 64, -3), at(Items.STONE_BRICKS, 64, -3), at(Items.OAK_LOG, 64, -3), at(Items.OAK_DOOR, 8, -3), at(Items.OAK_STAIRS, 64, -3),
                    at(Items.OAK_SLAB, 64, -3), at(Items.OAK_FENCE, 64, -3), at(Items.TORCH, 64, -3), at(Items.LANTERN, 16, -3), at(Items.BED.pick(DyeColor.RED), 2, -3),
                    at(Items.CHEST, 8, -3), at(Items.CRAFTING_TABLE, 4, -3), at(Items.FURNACE, 4, -3), at(Items.LADDER, 64, -3),
                    at(Items.OAK_PLANKS, 64, -2), at(Items.STONE, 64, -2), at(Items.GLASS, 64, -2), at(Items.OAK_DOOR, 4, -2),
                    at(Items.OAK_PLANKS, 64, -1), at(Items.STONE, 64, -1), at(Items.GLASS, 64, -1), at(Items.OAK_DOOR, 4, -1), at(Items.TORCH, 64, -1)};
            case 1 -> new ItemStack[]{at(Items.OAK_PLANKS, 64, 1), at(Items.STONE, 64, 1), at(Items.GLASS, 32, 1), at(Items.OAK_LOG, 32, 1), at(Items.OAK_DOOR, 2, 1),
                    at(Items.BED.pick(DyeColor.BLUE), 1, 1), at(Items.CHEST, 2, 1), at(Items.CRAFTING_TABLE, 1, 1), at(Items.OAK_STAIRS, 32, 1),
                    at(Items.OAK_SLAB, 32, 1), at(Items.OAK_FENCE, 16, 1), at(Items.LANTERN, 8, 1), at(Items.TORCH, 32, 1),
                    at(Items.OAK_PLANKS, 64, 2), at(Items.STONE, 64, 2), at(Items.OAK_STAIRS, 16, 2), at(Items.OAK_SLAB, 16, 2), at(Items.OAK_FENCE, 8, 2),
                    at(Items.OAK_PRESSURE_PLATE, 4, 2), at(Items.OAK_DOOR, 1, 2), at(Items.OAK_PLANKS, 32, 3), at(Items.STONE, 32, 3), at(Items.OAK_LOG, 16, 3)};
            case 2 -> new ItemStack[]{at(Items.REDSTONE, 64, -3), at(Items.LEVER, 16, -3), at(Items.STONE_BUTTON, 16, -3), at(Items.STONE_PRESSURE_PLATE, 16, -3),
                    at(Items.REDSTONE_LAMP, 16, -3), at(Items.REPEATER, 16, -3), at(Items.COMPARATOR, 8, -3), at(Items.PISTON, 8, -3), at(Items.STICKY_PISTON, 8, -3),
                    at(Items.OBSERVER, 8, -3), at(Items.REDSTONE_TORCH, 16, -3), at(Items.IRON_DOOR, 4, -3),
                    new ItemStack(Items.REDSTONE, 64), new ItemStack(Items.LEVER, 16), new ItemStack(Items.STONE_BUTTON, 16), new ItemStack(Items.STONE_PRESSURE_PLATE, 16),
                    new ItemStack(Items.REDSTONE_LAMP, 16), new ItemStack(Items.REPEATER, 16), new ItemStack(Items.COMPARATOR, 8), new ItemStack(Items.PISTON, 8),
                    new ItemStack(Items.STICKY_PISTON, 8), new ItemStack(Items.OBSERVER, 8), new ItemStack(Items.REDSTONE_TORCH, 16),
                    at(Items.REDSTONE, 64, -1), at(Items.LEVER, 8, -1), at(Items.REDSTONE, 32, 1), at(Items.LEVER, 4, 1)};
            case 3 -> new ItemStack[]{at(Items.WHEAT_SEEDS, 64, -3), at(Items.CARROT, 32, -3), at(Items.POTATO, 32, -3), at(Items.BEETROOT_SEEDS, 32, -3),
                    at(Items.BONE_MEAL, 64, -3), at(Items.IRON_HOE, 1, -3), at(Items.OAK_SAPLING, 8, -3), at(Items.WATER_BUCKET, 1, -3), at(Items.WATER_BUCKET, 1, -3),
                    at(Items.LAVA_BUCKET, 1, -3), at(Items.BUCKET, 4, -3), at(Items.WATER_BUCKET, 1, -2), at(Items.WATER_BUCKET, 1, -1),
                    new ItemStack(Items.WATER_BUCKET), new ItemStack(Items.WATER_BUCKET), at(Items.WATER_BUCKET, 1, 1), at(Items.WATER_BUCKET, 1, 2),
                    new ItemStack(Items.WHEAT_SEEDS, 64), new ItemStack(Items.BONE_MEAL, 64), new ItemStack(Items.IRON_HOE), new ItemStack(Items.CARROT, 32),
                    new ItemStack(Items.WHEAT, 64), at(Items.WHEAT, 64, -3), at(Items.SUGAR_CANE, 16, -3), at(Items.LILY_PAD, 16, -3)};
            default -> new ItemStack[]{new ItemStack(Items.DIAMOND, 16), new ItemStack(Items.IRON_INGOT, 64), new ItemStack(Items.GOLD_INGOT, 32),
                    new ItemStack(Items.EMERALD, 16), new ItemStack(Items.COBBLESTONE, 64), new ItemStack(Items.OAK_LOG, 64), new ItemStack(Items.COAL, 64),
                    new ItemStack(Items.BREAD, 32), new ItemStack(Items.APPLE, 32), new ItemStack(Items.ARROW, 64), new ItemStack(Items.TORCH, 64),
                    at(Items.DIAMOND, 64, -3), at(Items.IRON_INGOT, 64, -3), at(Items.COAL, 64, -3), at(Items.OAK_LOG, 64, -1), at(Items.COBBLESTONE, 64, -1)};
        };
    }

    // ------------------------------------------------------------------ the 1/8 village, north of the plaza

    private static void village(ServerLevel world, LatticeWorld w) {
        int vx = PX, vz = PZ - 16, y = G + 1;
        // two rows of houses around a square (the south row mirrored to face it), a well, a lamp, a farm
        Object[][] houses = {{-3, -4, OAK, DyeColor.RED, false, false}, {0, -4, SPRUCE, DyeColor.BLUE, false, false}, {3, -4, BIRCH, DyeColor.YELLOW, false, false},
                {-3, 0, BIRCH, DyeColor.GREEN, true, true}, {3, 0, OAK, DyeColor.PURPLE, false, true}};
        for (Object[] h : houses) {
            T t = new T(w, -3, vx + (int) h[0], y, vz + (int) h[1], (boolean) h[5], 7);
            house(t, (Wood) h[2], (DyeColor) h[3], (boolean) h[4]);
        }
        BlockState path = st(Blocks.DIRT_PATH), cobble = st(Blocks.COBBLESTONE);
        // paths: the square (blocks bz -3..-1), the doors' paths, the lane to the farm
        T sq = new T(w, -3, vx - 4, y, vz - 3);
        for (int x = 0; x < 72; x++)
            for (int z = 3; z <= 4; z++) sq.set(x, -1, z, path);
        for (int x = 0; x < 72; x++)
            for (int z = 19; z <= 20; z++) sq.set(x, -1, z, path);
        for (int bx : new int[]{-3, 0, 3}) {
            int cx = (bx + 4) * 8 + 3;
            sq.set(cx, -1, 0, path);
            sq.set(cx + 1, -1, 0, path);
            sq.set(cx, -1, 1, path);
            sq.set(cx + 1, -1, 1, path);
            sq.set(cx, -1, 2, path);
            sq.set(cx + 1, -1, 2, path);
        }
        for (int bx : new int[]{-3, 3}) {
            int cx = (bx + 4) * 8 + 3;
            for (int z = 21; z <= 23; z++) {
                sq.set(cx, -1, z, path);
                sq.set(cx + 1, -1, z, path);
            }
        }
        for (int z = 5; z <= 39; z++) {
            sq.set(35, -1, z, path);
            sq.set(36, -1, z, path);
        }
        // the well in the square: a cobblestone ring, water, fence posts and a slab roof
        T well = new T(w, -3, vx - 1, y, vz - 2);
        for (int x = 1; x <= 6; x++)
            for (int z = 1; z <= 6; z++) {
                boolean ring = x == 1 || x == 6 || z == 1 || z == 6;
                well.set(x, -1, z, ring ? cobble : st(Blocks.WATER));
                if (ring) well.set(x, 0, z, cobble);
            }
        for (int[] p : new int[][]{{1, 1}, {6, 1}, {1, 6}, {6, 6}}) {
            well.set(p[0], 1, p[1], st(Blocks.OAK_FENCE));
            well.set(p[0], 2, p[1], st(Blocks.OAK_FENCE));
        }
        well.fill(1, 3, 1, 6, 3, 6, st(Blocks.SPRUCE_SLAB));
        well.fixShapes();
        // a lamp on a post switched by a lever on the post, and lantern posts along the square
        T lamp = new T(w, -3, vx + 1, y, vz - 2);
        lamp.set(3, 0, 3, st(Blocks.STONE_BRICKS));
        lamp.set(3, 1, 3, st(Blocks.STONE_BRICKS));
        lamp.set(3, 2, 3, st(Blocks.REDSTONE_LAMP));
        lamp.set(3, 1, 4, attached(Blocks.LEVER, AttachFace.WALL, Direction.SOUTH));
        for (int bx = -4; bx <= 4; bx += 2) {
            T post = new T(w, -3, vx + bx, y, vz - 3);
            post.set(6, 0, 1, st(Blocks.OAK_FENCE));
            post.set(6, 1, 1, st(Blocks.OAK_FENCE));
            post.set(6, 2, 1, st(Blocks.LANTERN));
        }
        // the farm south of the houses: 1/8 farmland in rows with water channels, a fence around it with a gate
        T farm = new T(w, -3, vx - 2, y, vz + 2);
        for (int x = 0; x < 40; x++)
            for (int z = 0; z < 14; z++) {
                boolean edge = x == 0 || x == 39 || z == 0 || z == 13;
                if (edge) {
                    farm.set(x, 0, z, x == 20 && z == 0 ? facing(Blocks.OAK_FENCE_GATE, Direction.NORTH) : st(Blocks.OAK_FENCE));
                    continue;
                }
                boolean channel = z == 5 || z == 9;
                farm.set(x, -1, z, channel ? st(Blocks.WATER) : st(Blocks.FARMLAND).setValue(BlockStateProperties.MOISTURE, 7));
                if (!channel) {
                    Block crop = x < 14 ? Blocks.WHEAT : x < 27 ? Blocks.CARROTS : Blocks.POTATOES;
                    farm.set(x, 0, z, age(crop, 7 - (x + z) % 4));
                }
            }
        farm.fixShapes();
        sign(world, PX - 6, G + 1, PZ - 9, 0, "1/8 VILLAGE", "shrink to 1/8 and", "walk in: houses,", "well, farm, lamp");
        sign(world, PX + 6, G + 1, PZ - 9, 0, "the left house", "of the front row", "has a button by", "its door");
        // grass jungle around: normal grass, tall grass and flowers on every free normal block near the village
        Random r = new Random(PX * 31L + PZ);
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        Block[] flowers = {Blocks.POPPY, Blocks.DANDELION, Blocks.OXEYE_DAISY, Blocks.AZURE_BLUET, Blocks.CORNFLOWER, Blocks.ALLIUM};
        for (int x = vx - 9; x <= vx + 9; x++)
            for (int z = vz - 9; z <= vz + 7; z++) {
                if (!world.getBlockState(m.set(x, G, z)).is(Blocks.GRASS_BLOCK) || !world.getBlockState(m.set(x, G + 1, z)).isAir()) continue;
                if (!world.getBlockState(m.set(x, G + 2, z)).isAir()) continue;
                boolean near = Math.abs(x - vx) <= 5 && z >= vz - 5 && z <= vz + 4;
                double v = r.nextDouble();
                if (v < (near ? 0.30D : 0.50D)) world.setBlock(m.set(x, G + 1, z), st(Blocks.SHORT_GRASS), QUIET);
                else if (v < (near ? 0.36D : 0.66D)) {
                    world.setBlock(m.set(x, G + 1, z), st(Blocks.TALL_GRASS).setValue(BlockStateProperties.DOUBLE_BLOCK_HALF, DoubleBlockHalf.LOWER), QUIET);
                    world.setBlock(m.set(x, G + 2, z), st(Blocks.TALL_GRASS).setValue(BlockStateProperties.DOUBLE_BLOCK_HALF, DoubleBlockHalf.UPPER), QUIET);
                } else if (v < 0.74D) world.setBlock(m.set(x, G + 1, z), st(flowers[r.nextInt(flowers.length)]), QUIET);
            }
        reserve(vx - 10, vz - 10, vx + 10, vz + 8);
        shot("village", vx + 0.5D, G + 6.5D, vz + 10.0D, 180, 34, 70);
        shot("village_close", vx + 0.5D, G + 1.7D, vz + 1.2D, 180, 14, 70);
        shot("village_square", vx - 2.0D, G + 1.45D, vz - 1.4D, -60, 10, 70);
    }

    // ------------------------------------------------------------------ east hub: the cross-scale redstone demos

    private static void redstoneHub(ServerLevel world, LatticeWorld w) {
        int y = G + 1, n = PZ - 6;
        // REACH (D427): two 1/8 levers on a normal stone beside a normal door
        int ax = PX + 18;
        pad(world, ax - 2, n - 1, ax + 5, n + 1);
        BlockPos stone = new BlockPos(ax, y, n), door = new BlockPos(ax + 1, y, n);
        world.setBlock(stone, st(Blocks.STONE), Block.UPDATE_ALL);
        world.setBlock(door, door(Blocks.OAK_DOOR, Direction.NORTH, false), Block.UPDATE_ALL);
        world.setBlock(door.above(), door(Blocks.OAK_DOOR, Direction.NORTH, true), Block.UPDATE_ALL);
        T reach = new T(w, -3, ax, y + 1, n);
        reach.set(7, 0, 3, attached(Blocks.LEVER, AttachFace.FLOOR, Direction.NORTH));
        reach.set(0, 0, 3, attached(Blocks.LEVER, AttachFace.FLOOR, Direction.NORTH));
        world.setBlock(new BlockPos(ax + 4, y, n), door(Blocks.OAK_DOOR, Direction.NORTH, false), Block.UPDATE_ALL);
        world.setBlock(new BlockPos(ax + 4, y + 1, n), door(Blocks.OAK_DOOR, Direction.NORTH, true), Block.UPDATE_ALL);
        T floor = new T(w, -3, ax + 3, y, n);
        floor.set(7, 0, 3, attached(Blocks.LEVER, AttachFace.FLOOR, Direction.EAST));
        floor.set(2, 0, 3, attached(Blocks.LEVER, AttachFace.FLOOR, Direction.EAST));
        sign(world, ax + 1, y, n + 3, 0, "REACH", "1/8 lever on the", "stone's edge by", "the door: opens");
        sign(world, ax - 1, y, n + 3, 0, "the one on the", "far edge can't:", "a lever reaches", "at its own size");
        sign(world, ax + 4, y, n + 3, 0, "1/8 lever right", "by the door's", "foot opens it;", "the far one not");
        reserve(ax - 2, n - 2, ax + 6, n + 3);
        shot("reach", ax + 2.0D, y + 1.3D, n + 3.2D, 180, 22, 70);
        // DUST: 1/8 lever, 1/8 dust into normal dust, a normal lamp; and a normal lever, normal dust into 1/8 dust, a 1/8 lamp
        int dx = PX + 30;
        pad(world, dx - 1, n - 4, dx + 3, n + 1);
        // seven 1/8 dust (one block: 15 at the lever, 9 at the seam), so both lamps light (dust loses one a cell)
        T d1 = new T(w, -3, dx, y, n);
        d1.set(0, 0, 3, attached(Blocks.LEVER, AttachFace.FLOOR, Direction.EAST));
        for (int i = 1; i <= 7; i++) d1.set(i, 0, 3, st(Blocks.REDSTONE_WIRE));
        d1.fixShapes();
        world.setBlock(new BlockPos(dx + 1, y, n), st(Blocks.REDSTONE_WIRE), Block.UPDATE_ALL);
        world.setBlock(new BlockPos(dx + 2, y, n), st(Blocks.REDSTONE_LAMP), Block.UPDATE_ALL);
        world.setBlock(new BlockPos(dx, y, n - 3), attached(Blocks.LEVER, AttachFace.FLOOR, Direction.EAST), Block.UPDATE_ALL);
        world.setBlock(new BlockPos(dx + 1, y, n - 3), st(Blocks.REDSTONE_WIRE), Block.UPDATE_ALL);
        T d2 = new T(w, -3, dx + 2, y, n - 3);
        for (int i = 0; i <= 6; i++) d2.set(i, 0, 3, st(Blocks.REDSTONE_WIRE));
        d2.set(7, 0, 3, st(Blocks.REDSTONE_LAMP));
        d2.fixShapes();
        BlockPos wire = new BlockPos(dx + 1, y, n);
        world.setBlock(wire, Block.updateFromNeighbourShapes(world.getBlockState(wire), world, wire), Block.UPDATE_ALL);
        BlockPos wire2 = new BlockPos(dx + 1, y, n - 3);
        world.setBlock(wire2, Block.updateFromNeighbourShapes(world.getBlockState(wire2), world, wire2), Block.UPDATE_ALL);
        sign(world, dx + 1, y, n + 3, 0, "DUST JOINS", "1/8 dust joins", "normal dust", "(both ways)");
        reserve(dx - 2, n - 5, dx + 5, n + 3);
        shot("dust", dx + 2.0D, y + 2.2D, n + 3.5D, 180, 35, 70);
        // COMPARATOR: a 1/8 comparator reads a normal chest, 1/8 dust to a 1/8 lamp
        int cx = PX + 40;
        pad(world, cx - 1, n - 1, cx + 2, n + 1);
        // twelve full stacks: the comparator gives 7, three dust bring 5 to the lamp; take nine stacks out and it goes dark
        ItemStack[] stacks = new ItemStack[12];
        for (int i = 0; i < stacks.length; i++) stacks[i] = new ItemStack(Items.COBBLESTONE, 64);
        chest(world, new BlockPos(cx, y, n), Direction.SOUTH, stacks);
        T cmp = new T(w, -3, cx + 1, y, n);
        cmp.set(0, 0, 3, facing(Blocks.COMPARATOR, Direction.WEST));
        for (int i = 1; i <= 3; i++) cmp.set(i, 0, 3, st(Blocks.REDSTONE_WIRE));
        cmp.set(4, 0, 3, st(Blocks.REDSTONE_LAMP));
        cmp.fixShapes();
        sign(world, cx + 1, y, n + 3, 0, "COMPARATOR", "a 1/8 comparator", "reads a normal", "chest: take items");
        reserve(cx - 2, n - 2, cx + 3, n + 3);
        shot("comparator", cx + 1.0D, y + 1.0D, n + 2.0D, 180, 30, 65);
        // PISTONS: a normal piston pushes a normal block holding a 1/8 tower as one; a 1/8 piston can't move a normal block;
        // a normal lever on a normal block powers a 1/8 piston on its face
        int px = PX + 50;
        pad(world, px - 2, n - 1, px + 12, n + 1);
        world.setBlock(new BlockPos(px, y, n), st(Blocks.PISTON).setValue(BlockStateProperties.FACING, Direction.EAST), Block.UPDATE_ALL);
        world.setBlock(new BlockPos(px - 1, y, n), attached(Blocks.LEVER, AttachFace.FLOOR, Direction.EAST), Block.UPDATE_ALL);
        T tower = new T(w, -3, px + 1, y, n);
        tower.fill(2, 0, 2, 5, 4, 5, st(Blocks.STONE_BRICKS));
        tower.set(3, 5, 3, st(Blocks.LANTERN));
        tower.set(2, 5, 2, st(Blocks.STONE_BRICK_SLAB));
        tower.set(5, 5, 5, st(Blocks.STONE_BRICK_SLAB));
        sign(world, px + 1, y, n + 3, 0, "PISTONS", "a normal piston", "pushes a block", "of 1/8 as one");
        int qx = px + 5;
        world.setBlock(new BlockPos(qx + 1, y, n), st(Blocks.STONE), Block.UPDATE_ALL);
        T small = new T(w, -3, qx, y, n);
        small.set(7, 0, 3, st(Blocks.PISTON).setValue(BlockStateProperties.FACING, Direction.EAST));
        small.set(6, 0, 3, attached(Blocks.LEVER, AttachFace.FLOOR, Direction.EAST));
        sign(world, qx, y, n + 3, 0, "a 1/8 piston", "can't move a", "normal block", "(it's too big)");
        int rx = px + 9;
        world.setBlock(new BlockPos(rx, y, n), st(Blocks.STONE), Block.UPDATE_ALL);
        world.setBlock(new BlockPos(rx, y + 1, n), attached(Blocks.LEVER, AttachFace.FLOOR, Direction.EAST), Block.UPDATE_ALL);
        T onFace = new T(w, -3, rx + 1, y, n);
        onFace.set(0, 0, 3, st(Blocks.PISTON).setValue(BlockStateProperties.FACING, Direction.EAST));
        onFace.set(1, 0, 3, st(Blocks.HAY_BLOCK));
        sign(world, rx + 1, y, n + 3, 0, "a normal lever", "powers its block", "whole: the 1/8", "piston on it goes");
        reserve(px - 2, n - 2, rx + 3, n + 3);
        shot("pistons", px + 5.0D, y + 2.6D, n + 4.5D, 180, 32, 70);
        // the display: 1/8 and 2x villagers and iron golems behind glass
        int gz = PZ + 6;
        display(world, w, PX + 18, gz, 1, 2, EntityTypes.VILLAGER, -3, "1/8 VILLAGER");
        display(world, w, PX + 24, gz, 1, 2, EntityTypes.IRON_GOLEM, -3, "1/8 IRON GOLEM");
        display(world, w, PX + 30, gz, 3, 5, EntityTypes.VILLAGER, 1, "2x VILLAGER");
        display(world, w, PX + 38, gz, 4, 7, EntityTypes.IRON_GOLEM, 1, "2x IRON GOLEM");
        shot("display", PX + 31.0D, G + 5.0D, PZ - 3.0D, 0, 18, 75);
        shot("hub_east", PX + 40.0D, G + 22.0D, PZ + 28.0D, 180, 40, 80);
    }

    /** Smooth stone instead of grass under a demo (1/8 things show on it). */
    private static void pad(ServerLevel world, int x0, int z0, int x1, int z1) {
        for (int x = x0; x <= x1; x++)
            for (int z = z0; z <= z1; z++) {
                BlockPos q = new BlockPos(x, G, z);
                if (world.getBlockState(q).is(Blocks.GRASS_BLOCK)) world.setBlock(q, st(Blocks.SMOOTH_STONE), QUIET);
            }
    }

    /** A glass case with a floor of smooth stone: inner width (x, z) and height in blocks; the mob at scale k. */
    private static void display(ServerLevel world, LatticeWorld w, int x0, int z0, int inner, int height, EntityType<?> type, int k, String label) {
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        for (int x = x0; x <= x0 + inner + 1; x++)
            for (int z = z0; z <= z0 + inner + 1; z++) {
                world.setBlock(m.set(x, G, z), st(Blocks.SMOOTH_STONE), QUIET);
                for (int y = G + 1; y <= G + height + 1; y++) {
                    boolean wall = x == x0 || x == x0 + inner + 1 || z == z0 || z == z0 + inner + 1 || y == G + height + 1;
                    world.setBlock(m.set(x, y, z), wall ? st(Blocks.GLASS) : st(Blocks.AIR), Block.UPDATE_ALL);
                }
            }
        world.setBlock(m.set(x0 + 1, G + height + 2, z0 + 1), st(Blocks.LANTERN), Block.UPDATE_ALL);
        double cx = x0 + 1 + inner / 2.0D, cz = z0 + 1 + inner / 2.0D;
        spawns.add(() -> entity(world, type, cx, G + 1, cz, 180.0F, k));
        sign(world, x0 + (inner + 1) / 2, G + 1, z0 - 1, 8, label, "behind glass", "", "");
        reserve(x0 - 1, z0 - 2, x0 + inner + 2, z0 + inner + 2);
    }

    // ------------------------------------------------------------------ west hub: water across scales and the boat lake

    private static void waterHub(ServerLevel world, LatticeWorld w) {
        int y = G + 1, n = PZ - 10;
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        BlockState water = st(Blocks.WATER), air = st(Blocks.AIR), stone = st(Blocks.STONE);
        // 1. a normal pond with an empty 1/8 channel cut into its bank
        int ax = PX - 30;
        for (int x = ax; x <= ax + 3; x++)
            for (int z = n; z <= n + 2; z++) {
                world.setBlock(m.set(x, G - 1, z), st(Blocks.SAND), QUIET);
                world.setBlock(m.set(x, G, z), water, Block.UPDATE_ALL);
            }
        T ch = new T(w, -3, ax + 4, G, n + 1);
        for (int x = 0; x < 24; x++)
            for (int z = 3; z <= 4; z++) {
                ch.set(x, 7, z, air);
                ch.set(x, 6, z, air);
            }
        sign(world, ax + 4, y, n + 4, 0, "POND + 1/8 CHANNEL", "normal water", "should flow into", "the 1/8 ditch");
        reserve(ax - 1, n - 1, ax + 8, n + 4);
        // 2. a 1/8 waterfall from a normal pillar onto normal grass
        int bx = PX - 40;
        world.setBlock(m.set(bx, y, n + 1), stone, Block.UPDATE_ALL);
        world.setBlock(m.set(bx, y + 1, n + 1), stone, Block.UPDATE_ALL);
        T fall = new T(w, -3, bx, y + 2, n + 1);
        fall.set(6, 0, 3, st(Blocks.STONE));
        fall.set(7, 0, 2, st(Blocks.STONE));
        fall.set(7, 0, 4, st(Blocks.STONE));
        fall.set(7, 0, 3, water);
        sign(world, bx, y, n + 4, 0, "1/8 WATERFALL", "1/8 water falls", "onto normal", "ground");
        reserve(bx - 1, n - 1, bx + 4, n + 4);
        // 3. a normal stream running into an empty 1/2 channel
        int cx = PX - 54;
        world.setBlock(m.set(cx, G, n + 1), water, Block.UPDATE_ALL);
        for (int x = cx + 1; x <= cx + 4; x++) world.setBlock(m.set(x, G, n + 1), air, Block.UPDATE_ALL);
        world.setBlock(m.set(cx - 1, G, n + 1), stone, QUIET);
        T half = new T(w, -1, cx + 5, G, n + 1);
        for (int x = 0; x < 6; x++) half.set(x, 1, 0, air);
        sign(world, cx + 3, y, n + 4, 0, "STREAM -> 1/2", "a normal stream", "should run on in", "the 1/2 channel");
        reserve(cx - 2, n - 1, cx + 9, n + 4);
        // 4. a 2x pool spilling onto normal ground, in a walled yard
        int dx = Math.floorDiv(PX - 76, 2) * 2, dz = Math.floorDiv(n - 14, 2) * 2;
        T pool = new T(w, 1, dx, y, dz);
        for (int x = 0; x <= 2; x++)
            for (int z = 0; z <= 2; z++) {
                boolean ring = x != 1 || z != 1;
                if (x == 1 && z == 2) continue; // the spill
                pool.set(x, 0, z, ring ? st(Blocks.STONE_BRICKS) : water);
            }
        for (int x = dx - 2; x <= dx + 7; x++)
            for (int z = dz + 6; z <= dz + 15; z++) {
                boolean wall = x == dx - 2 || x == dx + 7 || z == dz + 15;
                if (wall) for (int yy = y; yy <= y + 1; yy++) world.setBlock(m.set(x, yy, z), st(Blocks.COBBLESTONE), Block.UPDATE_ALL);
            }
        sign(world, dx + 2, y, dz + 16, 0, "2x POOL", "2x water spills", "onto normal", "ground (walled)");
        reserve(dx - 3, dz - 1, dx + 8, dz + 16);
        // 5. a normal stream beside a 1/8 garden
        int ex = PX - 98;
        world.setBlock(m.set(ex, G, n), water, Block.UPDATE_ALL);
        for (int z = n + 1; z <= n + 5; z++) world.setBlock(m.set(ex, G, z), air, Block.UPDATE_ALL);
        world.setBlock(m.set(ex, G, n + 6), stone, QUIET);
        T garden = new T(w, -3, ex + 1, G + 1, n);
        Block[] flowers = {Blocks.POPPY, Blocks.DANDELION, Blocks.CORNFLOWER, Blocks.ALLIUM, Blocks.OXEYE_DAISY};
        for (int x = 0; x < 16; x++)
            for (int z = 0; z < 40; z++) {
                if (x < 10) {
                    garden.set(x, -1, z, st(Blocks.FARMLAND));
                    garden.set(x, 0, z, age(z % 16 < 8 ? Blocks.WHEAT : Blocks.CARROTS, (x + z) % 8));
                } else if ((x + z) % 3 == 0) garden.set(x, 0, z, st(flowers[(x * 7 + z) % flowers.length]));
            }
        sign(world, ex + 2, y, n + 6, 0, "1/8 GARDEN", "1/8 farmland by", "a normal stream", "(stays wet?)");
        reserve(ex - 2, n - 1, ex + 4, n + 7);
        shot("joins_east", PX - 36.0D, G + 7.0D, n + 12.0D, 180, 30, 80);
        shot("joins_west", PX - 84.0D, G + 9.0D, n + 16.0D, 180, 32, 80);
        shot("channel", ax + 4.5D, G + 2.0D, n + 3.5D, 180, 40, 60);

        // the boat lake: a normal lake two deep with a sand shore; boats 1/8 .. 4x on it; a 1/8 pond with 1/8 boats beside it
        int lx0 = PX - 62, lx1 = PX - 22, lz0 = PZ + 8, lz1 = PZ + 26;
        double lcx = (lx0 + lx1) / 2.0D, lcz = (lz0 + lz1) / 2.0D, rx = (lx1 - lx0) / 2.0D, rz = (lz1 - lz0) / 2.0D;
        for (int x = lx0 - 2; x <= lx1 + 2; x++)
            for (int z = lz0 - 2; z <= lz1 + 2; z++) {
                double e = Math.pow((x - lcx) / rx, 2) + Math.pow((z - lcz) / rz, 2);
                if (e <= 1.0D) {
                    world.setBlock(m.set(x, G - 2, z), st(Blocks.SAND), QUIET);
                    world.setBlock(m.set(x, G - 1, z), water, QUIET);
                    world.setBlock(m.set(x, G, z), water, Block.UPDATE_ALL);
                    for (int yy = G + 1; yy <= G + 3; yy++) world.setBlock(m.set(x, yy, z), air, QUIET);
                } else if (e <= 1.25D) world.setBlock(m.set(x, G, z), st(Blocks.SAND), QUIET);
            }
        reserve(lx0 - 3, lz0 - 3, lx1 + 3, lz1 + 3);
        double[] bxs = {lx0 + 8, lx0 + 12, lx0 + 16, lx0 + 21, lx0 + 27, lx0 + 34};
        for (int i = 0; i < 6; i++) {
            int k = KS[i];
            double bxp = bxs[i];
            spawns.add(() -> entity(world, EntityTypes.OAK_BOAT, bxp, G + 1.0D, lcz, 90.0F, k));
            sign(world, (int) Math.floor(bxp), G + 1, lz0 - 3, 0, "", SIZE[i] + " boat", "", "");
        }
        sign(world, lx1 + 3, G + 1, lz0 - 3, 0, "BOAT LAKE", "you may only ride", "a boat of your", "size or bigger");
        // the 1/8 pond: 1/8 water in the top of normal ground, two 1/8 boats
        int qx = PX - 70, qz = PZ + 12;
        T pond = new T(w, -3, qx, G, qz);
        for (int x = 0; x < 32; x++)
            for (int z = 0; z < 24; z++) {
                boolean rim = x == 0 || x == 31 || z == 0 || z == 23;
                pond.set(x, 7, z, rim ? st(Blocks.SAND) : water);
                if (!rim) pond.set(x, 6, z, water);
            }
        for (int i = 0; i < 2; i++) {
            double bx2 = qx + 1.2D + i * 1.6D;
            spawns.add(() -> entity(world, EntityTypes.OAK_BOAT, bx2, G + 1.0D, qz + 1.5D, 90.0F, -3));
        }
        sign(world, qx + 2, G + 1, qz + 4, 0, "1/8 POND", "1/8 boats for a", "1/8 you", "");
        reserve(qx - 1, qz - 1, qx + 5, qz + 5);
        shot("lake", lcx, G + 14.0D, lz1 + 20.0D, 180, 30, 75);
        shot("pond_1_8", qx + 2.0D, G + 2.4D, qz + 5.2D, 180, 35, 60);
    }

    // ------------------------------------------------------------------ decoration, mobs, the end

    private static void decorate(MinecraftServer server, ServerLevel world) {
        Random r = new Random(PX * 131L + PZ * 17L);
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        Block[] flowers = {Blocks.POPPY, Blocks.DANDELION, Blocks.OXEYE_DAISY, Blocks.AZURE_BLUET, Blocks.CORNFLOWER};
        int x0 = PX + SX0, x1 = PX + SX1, z0 = PZ + SZ0, z1 = PZ + SZ1, trees = 0;
        // trees on a jittered grid where nothing is built (oak and birch, a few big oaks)
        for (int x = x0 + 6; x <= x1 - 6; x += 15)
            for (int z = z0 + 6; z <= z1 - 6; z += 15) {
                int tx = x + r.nextInt(9) - 4, tz = z + r.nextInt(9) - 4;
                if (isReserved(tx, tz, 6) || Math.abs(tx - PX) < 6 || inRowBand(tx, tz)) continue;
                if (!world.getBlockState(m.set(tx, G, tz)).is(Blocks.GRASS_BLOCK)) continue;
                if (r.nextDouble() < 0.35D) continue;
                double v = r.nextDouble();
                String f = v < 0.55D ? "minecraft:oak" : v < 0.85D ? "minecraft:birch" : "minecraft:fancy_oak";
                command(server, String.format(Locale.ROOT, "place feature %s %d %d %d", f, tx, G + 1, tz));
                trees++;
            }
        // grass and flowers on the free ground; little in the rows, none on paths and builds
        int plants = 0;
        for (int x = x0; x <= x1; x++)
            for (int z = z0; z <= z1; z++) {
                if (!world.getBlockState(m.set(x, G, z)).is(Blocks.GRASS_BLOCK) || !world.getBlockState(m.set(x, G + 1, z)).isAir()) continue;
                if (isReserved(x, z, 1)) continue;
                double v = r.nextDouble();
                if (v < 0.22D) world.setBlock(m.set(x, G + 1, z), st(Blocks.SHORT_GRASS), QUIET);
                else if (v < 0.25D && world.getBlockState(m.set(x, G + 2, z)).isAir()) {
                    world.setBlock(m.set(x, G + 1, z), st(Blocks.TALL_GRASS).setValue(BlockStateProperties.DOUBLE_BLOCK_HALF, DoubleBlockHalf.LOWER), QUIET);
                    world.setBlock(m.set(x, G + 2, z), st(Blocks.TALL_GRASS).setValue(BlockStateProperties.DOUBLE_BLOCK_HALF, DoubleBlockHalf.UPPER), QUIET);
                } else if (v < 0.29D) world.setBlock(m.set(x, G + 1, z), st(flowers[r.nextInt(flowers.length)]), QUIET);
                else continue;
                plants++;
            }
        report.add("decoration: " + trees + " trees, " + plants + " plants");
    }

    /** Inside a row's band (its builds, the space behind its small members, its path): no trees, they would hide the row. */
    private static boolean inRowBand(int x, int z) {
        for (Row r : rows)
            if (x >= r.x0() - 4 && x <= r.x1() + 4 && z >= r.back() - 4 && z <= r.front() + 8) return true;
        return false;
    }

    private static void spawnAll() {
        int before = problems.size();
        for (Runnable s : spawns) s.run();
        report.add("entities spawned: " + spawns.size() + " (" + (problems.size() - before) + " problems)");
    }

    private static void finish(MinecraftServer server, ServerLevel world) {
        LatticeWorld w = LatticeWorld.of(world);
        SelfTest.settle(w);
        // what stands where the mobs and boats were put (a count of living things of each kind near the site)
        int living = 0, boats = 0;
        for (Entity e : world.getAllEntities()) {
            if (e.getX() < PX + SX0 - 20 || e.getX() > PX + SX1 + 20 || e.getZ() < PZ + SZ0 - 20 || e.getZ() > PZ + SZ1 + 20) continue;
            if (e instanceof Mob) living++;
            if (e instanceof net.minecraft.world.entity.vehicle.boat.AbstractBoat) boats++;
        }
        report.add("in the site now: " + living + " mobs, " + boats + " boats");
        int items = 0;
        for (Entity e : world.getEntities((Entity) null, new net.minecraft.world.phys.AABB(PX + SX0 - MARGIN - 4, world.getMinY(), PZ + SZ0 - MARGIN - 4,
                PX + SX1 + MARGIN + 5, world.getMaxY(), PZ + SZ1 + MARGIN + 5), e -> e instanceof net.minecraft.world.entity.item.ItemEntity)) {
            e.discard();
            items++;
        }
        report.add("loose items removed at the end: " + items);
        SelfTest.forceArea(world, PX + SX0 - MARGIN - 8, PZ + SZ0 - MARGIN - 8, PX + SX1 + MARGIN + 8, PZ + SZ1 + MARGIN + 8, false);
        try {
            Files.write(server.getWorldPath(LevelResource.ROOT).resolve("showcase-shots.txt"), shots, StandardCharsets.UTF_8);
            List<String> info = new ArrayList<>(report);
            info.add(0, String.format(Locale.ROOT, "plaza %d %d %d (spawn, facing north), ground y %d", PX, G + 1, PZ, G));
            info.addAll(problems.stream().map(p -> "problem: " + p).toList());
            Files.write(server.getWorldPath(LevelResource.ROOT).resolve("showcase-world.txt"), info, StandardCharsets.UTF_8);
        } catch (java.io.IOException e) {
            problem("notes not written: " + e);
        }
        GulliverBlocks.LOGGER.info("showcase world: plaza at {} {} {}, ground y {}", PX, G + 1, PZ, G);
        for (String l : report) GulliverBlocks.LOGGER.info("showcase world: {}", l);
        for (String p : problems) GulliverBlocks.LOGGER.info("showcase world problem: {}", p);
        GulliverBlocks.LOGGER.info("LILLIPUT UNBOUND SHOWWORLD DONE ({} problems)", problems.size());
        done = true;
        server.halt(false);
    }
}
//#endif
